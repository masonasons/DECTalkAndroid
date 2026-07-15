package me.brynify.dectalk.app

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
import java.util.Locale

/**
 * Registers DECtalk as a system text-to-speech engine with nine voices
 * (Perfect Paul, Beautiful Betty, Huge Harry, ...). Android's counterpart of
 * the Apple project's AVSpeechSynthesisProvider extension.
 */
class DECtalkTtsService : TextToSpeechService() {

    @Volatile
    private var stopped = false

    private var currentVoice: String = VOICE_PREFIX + Speaker.PAUL.name.lowercase()

    override fun onIsLanguageAvailable(lang: String?, country: String?, variant: String?): Int =
        when {
            lang != "eng" -> TextToSpeech.LANG_NOT_SUPPORTED
            country == "USA" -> TextToSpeech.LANG_COUNTRY_AVAILABLE
            else -> TextToSpeech.LANG_AVAILABLE
        }

    override fun onGetLanguage(): Array<String> = arrayOf("eng", "USA", "")

    override fun onLoadLanguage(lang: String?, country: String?, variant: String?): Int =
        onIsLanguageAvailable(lang, country, variant)

    override fun onGetVoices(): List<Voice> = Speaker.entries.map { speaker ->
        Voice(
            voiceName(speaker),
            Locale.US,
            Voice.QUALITY_NORMAL,
            Voice.LATENCY_NORMAL,
            /* requiresNetworkConnection = */ false,
            emptySet(),
        )
    }

    override fun onIsValidVoiceName(name: String?): Int =
        if (speakerForVoice(name) != null) TextToSpeech.SUCCESS else TextToSpeech.ERROR

    override fun onLoadVoice(name: String?): Int {
        val speaker = speakerForVoice(name) ?: return TextToSpeech.ERROR
        currentVoice = voiceName(speaker)
        return TextToSpeech.SUCCESS
    }

    override fun onGetDefaultVoiceNameFor(
        lang: String?, country: String?, variant: String?,
    ): String = voiceName(Speaker.PAUL)

    override fun onSynthesizeText(request: SynthesisRequest, callback: SynthesisCallback) {
        val synth = EngineHolder.get(this)
        if (synth == null) {
            callback.error(TextToSpeech.ERROR_SYNTHESIS)
            return
        }

        val speaker = speakerForVoice(request.voiceName)
            ?: speakerForVoice(currentVoice)
            ?: Speaker.PAUL
        // speechRate is a percentage where 100 is the engine's normal rate;
        // scale the user's configured base rate by it.
        val settings = DECtalkSettingsStore.shared(this).settings
        val wpm = (settings.rate * request.speechRate / 100)
            .coerceIn(DECtalkSynthesizer.MIN_RATE, DECtalkSynthesizer.MAX_RATE)
        // pitch is a percentage where 100 is the voice's normal pitch.
        val prefix = settings.commandPrefix(
            speaker,
            rateOverride = wpm,
            pitchPercent = request.pitch,
        )

        stopped = false
        callback.start(synth.sampleRate, AudioFormat.ENCODING_PCM_16BIT, 1)

        val maxBytes = callback.maxBufferSize
        val text = request.charSequenceText?.toString().orEmpty()
            .let { if (settings.splitMultiCase) DECtalkText.splitMultiCase(it) else it }
        val ok = synth.render("$prefix $text", speaker, wpm) { samples ->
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

        fun voiceName(speaker: Speaker): String = VOICE_PREFIX + speaker.name.lowercase()

        fun speakerForVoice(name: String?): Speaker? {
            if (name == null || !name.startsWith(VOICE_PREFIX)) return null
            return Speaker.entries.firstOrNull {
                it.name.equals(name.removePrefix(VOICE_PREFIX), ignoreCase = true)
            }
        }
    }
}
