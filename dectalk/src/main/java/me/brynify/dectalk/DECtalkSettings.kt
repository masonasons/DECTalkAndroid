package me.brynify.dectalk

import android.content.Context
import android.content.SharedPreferences
import me.brynify.dectalk.DECtalkSynthesizer.Speaker
import org.json.JSONObject

/**
 * All DECtalk tunables. Global parameters (rate, volume, SPF, pauses) apply to
 * every voice. The `[:dv]` voice parameters are no longer tweaked per built-in
 * here — voice design happens in the Voice Manager, which stores complete
 * named [DECtalkCustomVoice] definitions in [customVoices].
 */
data class DECtalkSettings(
    // Global (voice-independent)
    val rate: Int = 200,           // [:rate N]
    val volume: Int = 72,          // [:vo set N]
    val spf: Int = 100,            // [:spf N]
    val sentencePause: Int = 0,    // [:pp N] — added to the default period pause
    val commaPause: Int = 0,       // [:cp N] — added to the default comma pause

    /** Split mixed-case words before synthesis: "DECTalk" -> "DEC Talk". */
    val splitMultiCase: Boolean = true,

    /**
     * User-designed voices, keyed by name (see the Voice Manager). The TTS
     * service lists them as system voices next to the nine built-ins.
     */
    val customVoices: Map<String, DECtalkCustomVoice> = emptyMap(),
) {
    /** Custom voices sorted by name (the order the UI and voice list present). */
    val sortedCustomVoices: List<DECtalkCustomVoice>
        get() = customVoices.values.sortedBy { it.name.lowercase() }

    // MARK: - Command string

    /**
     * Global inline command prefix shared by every voice:
     * `[:rate 200][:vo set 72][:spf 100][:pp 0 :cp 0]`.
     */
    private fun globalPrefix(rateOverride: Int?): String =
        "[:rate ${rateOverride ?: rate}][:vo set $volume][:spf $spf]" +
            "[:pp $sentencePause :cp $commaPause]"

    /**
     * Command prefix for a stock built-in voice: globals only — the base voice
     * is selected through the engine's speaker API, so no `[:dv]` is needed.
     * [pitchPercent] (100 = unchanged) scales the voice's built-in average
     * pitch via an `ap` override when a TTS client asks for its own pitch.
     */
    fun commandPrefix(
        speaker: Speaker,
        rateOverride: Int? = null,
        pitchPercent: Int? = null,
    ): String {
        val prefix = globalPrefix(rateOverride)
        val ap = scaledAveragePitch(speaker.builtInParams, pitchPercent) ?: return prefix
        return "$prefix[:dv ap $ap]"
    }

    /**
     * Command prefix for a custom voice: globals plus every `[:dv]` parameter
     * (a custom voice is fully defined by its parameters — the base speaker
     * only gives the engine its starting point).
     */
    fun commandPrefix(
        voice: DECtalkCustomVoice,
        rateOverride: Int? = null,
        pitchPercent: Int? = null,
    ): String {
        val params = voice.params.toMutableMap()
        scaledAveragePitch(voice.params, pitchPercent)?.let { params["ap"] = it }
        // Emit in catalog order for stable, readable output.
        val dv = DECtalkParameter.voiceParameters
            .mapNotNull { p -> params[p.code]?.let { "${p.code} $it" } }
            .joinToString(" ")
        val prefix = globalPrefix(rateOverride)
        return if (dv.isEmpty()) prefix else "$prefix[:dv $dv]"
    }

    /** The `ap` value scaled by [pitchPercent], or null when pitch is unchanged. */
    private fun scaledAveragePitch(params: Map<String, Int>, pitchPercent: Int?): Int? {
        if (pitchPercent == null || pitchPercent == 100) return null
        val ap = DECtalkParameter.voiceParameter("ap")!!
        val base = params["ap"] ?: ap.neutral
        return ap.clamp(base * pitchPercent / 100)
    }

    // MARK: - Voice selection

    /**
     * Resolve a selection to the inline prefix and the base built-in speaker
     * the engine should be switched to before rendering.
     */
    fun resolve(
        selection: DECtalkVoiceSelection,
        rateOverride: Int? = null,
        pitchPercent: Int? = null,
    ): Pair<String, Speaker> = when (selection) {
        is DECtalkVoiceSelection.BuiltIn ->
            commandPrefix(selection.speaker, rateOverride, pitchPercent) to selection.speaker
        is DECtalkVoiceSelection.Custom -> {
            val voice = customVoices[selection.name]
            if (voice != null) {
                commandPrefix(voice, rateOverride, pitchPercent) to voice.base
            } else {
                // Deleted underfoot → fall back to Paul.
                commandPrefix(Speaker.PAUL, rateOverride, pitchPercent) to Speaker.PAUL
            }
        }
    }

    // MARK: - JSON persistence

    // Forgiving round-trip: missing keys fall back to defaults, so adding new
    // settings never invalidates previously-saved data.
    fun toJson(): String {
        val voices = JSONObject()
        for ((name, voice) in customVoices) {
            voices.put(
                name,
                JSONObject()
                    .put("base", voice.base.id)
                    .put("params", JSONObject(voice.params.toMap())),
            )
        }
        return JSONObject()
            .put("rate", rate)
            .put("volume", volume)
            .put("spf", spf)
            .put("sentencePause", sentencePause)
            .put("commaPause", commaPause)
            .put("splitMultiCase", splitMultiCase)
            .put("customVoices", voices)
            .toString()
    }

    companion object {
        fun fromJson(json: String?): DECtalkSettings {
            val defaults = DECtalkSettings()
            val o = runCatching { JSONObject(json ?: return defaults) }.getOrNull() ?: return defaults
            val voices = mutableMapOf<String, DECtalkCustomVoice>()
            o.optJSONObject("customVoices")?.let { cv ->
                for (name in cv.keys()) {
                    val v = cv.optJSONObject(name) ?: continue
                    val base = speakerFromId(v.optString("base", "paul")) ?: Speaker.PAUL
                    val params = mutableMapOf<String, Int>()
                    v.optJSONObject("params")?.let { p ->
                        for (code in p.keys()) params[code] = p.optInt(code)
                    }
                    voices[name] = DECtalkCustomVoice(name, base, params, clean = true)
                }
            }
            return DECtalkSettings(
                rate = o.optInt("rate", defaults.rate),
                volume = o.optInt("volume", defaults.volume),
                spf = o.optInt("spf", defaults.spf),
                sentencePause = o.optInt("sentencePause", defaults.sentencePause),
                commaPause = o.optInt("commaPause", defaults.commaPause),
                splitMultiCase = o.optBoolean("splitMultiCase", defaults.splitMultiCase),
                customVoices = voices,
            )
        }
    }
}

/**
 * Persists [DECtalkSettings] in SharedPreferences. The demo app and the TTS
 * service run in the same process, so both see writes immediately through the
 * shared singleton.
 */
class DECtalkSettingsStore private constructor(private val prefs: SharedPreferences) {

    @Volatile
    var settings: DECtalkSettings = DECtalkSettings.fromJson(prefs.getString(KEY, null))
        private set

    @Synchronized
    fun update(transform: (DECtalkSettings) -> DECtalkSettings) {
        settings = transform(settings)
        prefs.edit().putString(KEY, settings.toJson()).apply()
    }

    fun resetToDefaults() = update { DECtalkSettings() }

    // MARK: - Custom voice management (mirrors the add-on's _voicestore)

    /** Save (or overwrite) a custom voice. Returns the stored name (trimmed). */
    fun saveVoice(voice: DECtalkCustomVoice): String {
        val name = voice.name.trim()
        if (name.isEmpty()) return ""
        update { it.copy(customVoices = it.customVoices + (name to voice.copy(name = name))) }
        return name
    }

    /**
     * Rename [oldName] to the (already-set) name of [voice], dropping the old
     * record. If the name is unchanged this is a plain save.
     */
    fun renameVoice(oldName: String, voice: DECtalkCustomVoice) {
        val newName = saveVoice(voice)
        if (newName.isNotEmpty() && oldName != newName) {
            update { it.copy(customVoices = it.customVoices - oldName) }
        }
    }

    fun deleteVoice(name: String) {
        update { it.copy(customVoices = it.customVoices - name) }
    }

    /** A name not already taken (appends " (2)", " (3)", ... as the add-on does). */
    fun uniqueName(basedOn: String): String {
        val base = basedOn.trim().ifEmpty { "Imported voice" }
        if (settings.customVoices[base] == null) return base
        var n = 2
        while (settings.customVoices["$base ($n)"] != null) n++
        return "$base ($n)"
    }

    /** Import a `.dtv` document, deduplicating its name. Returns the stored name. */
    fun importVoice(dtvText: String): String {
        val voice = DECtalkCustomVoice.fromDtv(dtvText)
        return saveVoice(voice.copy(name = uniqueName(voice.name)))
    }

    companion object {
        private const val PREFS = "dectalk-settings"
        private const val KEY = "settings-json"

        @Volatile
        private var instance: DECtalkSettingsStore? = null

        fun shared(context: Context): DECtalkSettingsStore =
            instance ?: synchronized(this) {
                instance ?: DECtalkSettingsStore(
                    context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE),
                ).also { instance = it }
            }
    }
}
