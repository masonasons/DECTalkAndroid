package me.brynify.dectalk.app

import android.content.Context
import android.media.AudioFormat
import android.speech.tts.SynthesisCallback
import android.speech.tts.SynthesisRequest
import android.speech.tts.TextToSpeech
import android.speech.tts.TextToSpeechService
import android.speech.tts.Voice
import me.brynify.dectalk.DECtalkSettingsStore
import me.brynify.dectalk.DECtalkSynthesizer
import me.brynify.dectalk.DECtalkSynthesizer.Speaker
import me.brynify.dectalk.DECtalkText
import me.brynify.dectalk.DECtalkVoiceSelection
import java.util.Locale

/**
 * Registers DECtalk as a system text-to-speech engine: the nine built-in
 * voices (Perfect Paul, Beautiful Betty, Huge Harry, ...) plus every custom
 * voice designed in the Voice Manager. Android's counterpart of the Apple
 * project's AVSpeechSynthesisProvider extension.
 */
class DECtalkTtsService : TextToSpeechService() {

    @Volatile
    private var stopped = false

    private var currentVoice: String? = null

    override fun onIsLanguageAvailable(lang: String?, country: String?, variant: String?): Int =
        when {
            lang != "eng" -> TextToSpeech.LANG_NOT_SUPPORTED
            country == "USA" -> TextToSpeech.LANG_COUNTRY_AVAILABLE
            else -> TextToSpeech.LANG_AVAILABLE
        }

    override fun onGetLanguage(): Array<String> = arrayOf("eng", "USA", "")

    override fun onLoadLanguage(lang: String?, country: String?, variant: String?): Int =
        onIsLanguageAvailable(lang, country, variant)

    override fun onGetVoices(): List<Voice> {
        val builtIns = Speaker.entries.map { speaker -> voice(voiceName(speaker)) }
        // The user's custom voices (from the shared settings the app writes)
        // appear as system voices too, next to the built-ins.
        val customs = DECtalkSettingsStore.shared(this).settings.sortedCustomVoices
            .map { voice(customVoiceName(it.name)) }
        return builtIns + customs
    }

    private fun voice(name: String): Voice = Voice(
        name,
        Locale.US,
        Voice.QUALITY_NORMAL,
        Voice.LATENCY_NORMAL,
        /* requiresNetworkConnection = */ false,
        emptySet(),
    )

    override fun onIsValidVoiceName(name: String?): Int =
        if (selectionForVoice(name) != null) TextToSpeech.SUCCESS else TextToSpeech.ERROR

    override fun onLoadVoice(name: String?): Int {
        if (selectionForVoice(name) == null) return TextToSpeech.ERROR
        currentVoice = name!!
        return TextToSpeech.SUCCESS
    }

    override fun onGetDefaultVoiceNameFor(
        lang: String?, country: String?, variant: String?,
    ): String = defaultVoiceName(this)

    override fun onSynthesizeText(request: SynthesisRequest, callback: SynthesisCallback) {
        val synth = EngineHolder.get(this)
        if (synth == null) {
            callback.error(TextToSpeech.ERROR_SYNTHESIS)
            return
        }

        val settings = DECtalkSettingsStore.shared(this).settings
        // Screen readers such as TalkBack never pick a voice themselves, so a
        // request without one (or a stale one) uses the voice chosen in the
        // DECtalk app (issue #1).
        val selection = selectionForVoice(request.voiceName?.takeIf { it.isNotEmpty() })
            ?: selectionForVoice(currentVoice)
            ?: selectionForVoice(defaultVoiceName(this))
            ?: DECtalkVoiceSelection.BuiltIn(Speaker.PAUL)
        // speechRate is a percentage where 100 is the engine's normal rate;
        // scale the user's configured base rate by it. pitch (also 100 =
        // normal) scales the voice's average pitch.
        val wpm = (settings.rate * request.speechRate / 100)
            .coerceIn(DECtalkSynthesizer.MIN_RATE, DECtalkSynthesizer.MAX_RATE)
        val (prefix, base) = settings.resolve(
            selection,
            rateOverride = wpm,
            pitchPercent = request.pitch,
        )

        stopped = false
        callback.start(synth.sampleRate, AudioFormat.ENCODING_PCM_16BIT, 1)

        val maxBytes = callback.maxBufferSize
        val text = request.charSequenceText?.toString().orEmpty()
            .let { if (settings.splitMultiCase) DECtalkText.splitMultiCase(it) else it }
        val ok = synth.render("$prefix $text", base, wpm) { samples ->
            if (stopped) return@render
            // ShortArray -> little-endian bytes, chunked to the callback's limit.
            var offset = 0
            while (offset < samples.size && !stopped) {
                val n = minOf(samples.size - offset, maxBytes / 2)
                val bytes = ByteArray(n * 2)
                for (i in 0 until n) {
                    val s = samples[offset + i].toInt()
                    bytes[i * 2] = (s and 0xFF).toByte()
                    bytes[i * 2 + 1] = ((s shr 8) and 0xFF).toByte()
                }
                callback.audioAvailable(bytes, 0, bytes.size)
                offset += n
            }
        }

        if (ok) callback.done() else callback.error(TextToSpeech.ERROR_SYNTHESIS)
    }

    override fun onStop() {
        stopped = true
    }

    companion object {
        private const val VOICE_PREFIX = "dectalk-"
        private const val CUSTOM_PREFIX = "dectalk-custom:"

        fun voiceName(speaker: Speaker): String = VOICE_PREFIX + speaker.name.lowercase()

        /** Preferences file and key where the app keeps the chosen voice. */
        const val PREFS = "dectalk"
        const val PREF_VOICE = "voice"

        /** Preference value for [selection] ("builtin:PAUL", "custom:<name>"). */
        fun prefKey(selection: DECtalkVoiceSelection): String = when (selection) {
            is DECtalkVoiceSelection.BuiltIn -> "builtin:${selection.speaker.name}"
            is DECtalkVoiceSelection.Custom -> "custom:${selection.name}"
        }

        /**
         * The system voice name of the voice chosen in the app, which is the
         * engine's default voice for TalkBack and every other app. Perfect
         * Paul until one is chosen.
         */
        fun defaultVoiceName(context: Context): String {
            val key = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getString(PREF_VOICE, null)
            return when {
                key == null -> voiceName(Speaker.PAUL)
                key.startsWith("custom:") -> customVoiceName(key.removePrefix("custom:"))
                key.startsWith("builtin:") ->
                    Speaker.entries
                        .firstOrNull { it.name == key.removePrefix("builtin:") }
                        ?.let { voiceName(it) }
                        ?: voiceName(Speaker.PAUL)
                else -> voiceName(Speaker.PAUL)
            }
        }

        /** System voice name for a custom voice (its user-given name after the marker). */
        fun customVoiceName(name: String): String = CUSTOM_PREFIX + name

        /**
         * Resolve a system voice name to a selection, or null if unknown.
         * Custom names resolve even when the voice was deleted underfoot —
         * settings.resolve() falls back to Paul in that case.
         */
        fun selectionForVoice(name: String?): DECtalkVoiceSelection? = when {
            name == null -> null
            name.startsWith(CUSTOM_PREFIX) ->
                DECtalkVoiceSelection.Custom(name.removePrefix(CUSTOM_PREFIX))
            name.startsWith(VOICE_PREFIX) ->
                Speaker.entries
                    .firstOrNull { it.name.equals(name.removePrefix(VOICE_PREFIX), ignoreCase = true) }
                    ?.let { DECtalkVoiceSelection.BuiltIn(it) }
            else -> null
        }
    }
}
