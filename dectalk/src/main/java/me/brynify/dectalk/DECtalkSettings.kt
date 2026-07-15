package me.brynify.dectalk

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONObject

/**
 * All DECtalk tunables. Global parameters (rate, volume, SPF, pauses) apply to
 * every voice; the `[:dv]` voice parameters are stored per speaker so each
 * voice can be customized independently.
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
     * Per-voice `[:dv]` overrides: speaker ordinal → (parameter code → value).
     * Only present codes are emitted; absent codes keep the speaker's own value.
     */
    val voiceOverrides: Map<Int, Map<String, Int>> = emptyMap(),
) {
    fun override(code: String, speaker: DECtalkSynthesizer.Speaker): Int? =
        voiceOverrides[speaker.ordinal]?.get(code)

    fun withOverride(code: String, value: Int, speaker: DECtalkSynthesizer.Speaker): DECtalkSettings {
        val forVoice = (voiceOverrides[speaker.ordinal] ?: emptyMap()) + (code to value)
        return copy(voiceOverrides = voiceOverrides + (speaker.ordinal to forVoice))
    }

    fun withoutOverride(code: String, speaker: DECtalkSynthesizer.Speaker): DECtalkSettings {
        val forVoice = (voiceOverrides[speaker.ordinal] ?: return this) - code
        return copy(
            voiceOverrides =
                if (forVoice.isEmpty()) voiceOverrides - speaker.ordinal
                else voiceOverrides + (speaker.ordinal to forVoice),
        )
    }

    fun withoutOverrides(speaker: DECtalkSynthesizer.Speaker): DECtalkSettings =
        copy(voiceOverrides = voiceOverrides - speaker.ordinal)

    /**
     * The inline DECtalk command prefix for [speaker], e.g.
     * `[:rate 200][:vo set 72][:spf 100][:pp 0 :cp 0][:dv ap 180 hs 120]`.
     * [rateOverride] replaces the stored rate (used when a TTS client asks for
     * its own speech rate). [pitchPercent] scales average pitch (`ap`), 100 =
     * unchanged; the scale applies to the stored `ap` override when one is
     * set, otherwise to the voice's built-in pitch.
     */
    fun commandPrefix(
        speaker: DECtalkSynthesizer.Speaker,
        rateOverride: Int? = null,
        pitchPercent: Int? = null,
    ): String {
        val sb = StringBuilder()
        sb.append("[:rate ").append(rateOverride ?: rate).append(']')
        sb.append("[:vo set ").append(volume).append(']')
        sb.append("[:spf ").append(spf).append(']')
        sb.append("[:pp ").append(sentencePause).append(" :cp ").append(commaPause).append(']')

        val overrides = voiceOverrides[speaker.ordinal].orEmpty().toMutableMap()
        if (pitchPercent != null && pitchPercent != 100) {
            val base = overrides["ap"] ?: speaker.defaultAveragePitch
            val apRange = DECtalkParameter.voiceParameter("ap")!!.range
            overrides["ap"] = (base * pitchPercent / 100)
                .coerceIn(apRange.first, apRange.last)
        }
        if (overrides.isNotEmpty()) {
            // Emit in catalog order for stable, readable output.
            val dv = DECtalkParameter.voiceParameters
                .mapNotNull { p -> overrides[p.code]?.let { "${p.code} $it" } }
                .joinToString(" ")
            if (dv.isNotEmpty()) sb.append("[:dv ").append(dv).append(']')
        }
        return sb.toString()
    }

    // Forgiving JSON round-trip: missing keys fall back to defaults, so adding
    // new settings never invalidates previously-saved data.
    fun toJson(): String {
        val overrides = JSONObject()
        for ((speaker, params) in voiceOverrides) {
            overrides.put(speaker.toString(), JSONObject(params.toMap()))
        }
        return JSONObject()
            .put("rate", rate)
            .put("volume", volume)
            .put("spf", spf)
            .put("sentencePause", sentencePause)
            .put("commaPause", commaPause)
            .put("splitMultiCase", splitMultiCase)
            .put("voiceOverrides", overrides)
            .toString()
    }

    companion object {
        fun fromJson(json: String?): DECtalkSettings {
            val defaults = DECtalkSettings()
            val o = runCatching { JSONObject(json ?: return defaults) }.getOrNull() ?: return defaults
            val overrides = mutableMapOf<Int, Map<String, Int>>()
            o.optJSONObject("voiceOverrides")?.let { vo ->
                for (speakerKey in vo.keys()) {
                    val speaker = speakerKey.toIntOrNull() ?: continue
                    val params = vo.optJSONObject(speakerKey) ?: continue
                    val map = mutableMapOf<String, Int>()
                    for (code in params.keys()) map[code] = params.optInt(code)
                    if (map.isNotEmpty()) overrides[speaker] = map
                }
            }
            return DECtalkSettings(
                rate = o.optInt("rate", defaults.rate),
                volume = o.optInt("volume", defaults.volume),
                spf = o.optInt("spf", defaults.spf),
                sentencePause = o.optInt("sentencePause", defaults.sentencePause),
                commaPause = o.optInt("commaPause", defaults.commaPause),
                splitMultiCase = o.optBoolean("splitMultiCase", defaults.splitMultiCase),
                voiceOverrides = overrides,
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
