package me.brynify.dectalk

import me.brynify.dectalk.DECtalkSynthesizer.Speaker
import org.json.JSONObject

// Custom DECtalk voices — the same model the DECtalk NVDA add-on uses.
//
// A custom voice is a complete voice definition: a base voice (one of the nine
// built-ins, which gives the engine its starting point via the C speaker
// selection) plus a value for every one of the 28 `[:dv]` parameters. Custom
// voices never modify the built-ins; you create one by snapshotting a base
// voice's parameters and tweaking them in the Voice Manager. They are exchanged
// as `.dtv` files whose JSON format is identical to the add-on's, so a voice
// designed in either place loads in the other.

/** The engine's speaker letter (`[:nX]`), matching the add-on's `VOICES`. */
val Speaker.letter: String
    get() = when (this) {
        Speaker.PAUL -> "p"
        Speaker.BETTY -> "b"
        Speaker.HARRY -> "h"
        Speaker.FRANK -> "f"
        Speaker.DENNIS -> "d"
        Speaker.KIT -> "k"
        Speaker.URSULA -> "u"
        Speaker.RITA -> "r"
        Speaker.WENDY -> "w"
    }

/** Stable lowercase id used in `.dtv` files and voice identifiers. */
val Speaker.id: String
    get() = name.lowercase()

fun speakerFromId(id: String?): Speaker? =
    Speaker.entries.firstOrNull { it.id == id }

/**
 * This voice's built-in value for every `[:dv]` parameter, read back from the
 * engine (identical to the add-on's `VOICE_DEFAULTS`). New custom voices start
 * from these.
 */
val Speaker.builtInParams: Map<String, Int>
    get() = VOICE_DEFAULTS.getValue(this)

/** Built-in `[:dv]` values for all nine voices. */
private val VOICE_DEFAULTS: Map<Speaker, Map<String, Int>> = mapOf(
    Speaker.PAUL to mapOf(
        "sx" to 1, "sm" to 3, "as" to 100, "ap" to 122, "pr" to 100, "br" to 0, "ri" to 70,
        "nf" to 0, "la" to 0, "hs" to 100, "f4" to 3300, "b4" to 260, "f5" to 3650, "b5" to 330,
        "gf" to 70, "gh" to 70, "gv" to 65, "gn" to 74, "g1" to 68, "g2" to 60, "g3" to 48, "g4" to 64,
        "ft" to 75, "bf" to 18, "lx" to 0, "qu" to 40, "hr" to 18, "sr" to 32,
    ),
    Speaker.BETTY to mapOf(
        "sx" to 0, "sm" to 4, "as" to 35, "ap" to 208, "pr" to 240, "br" to 0, "ri" to 40,
        "nf" to 0, "la" to 0, "hs" to 100, "f4" to 4450, "b4" to 260, "f5" to 6000, "b5" to 6000,
        "gf" to 72, "gh" to 70, "gv" to 65, "gn" to 72, "g1" to 69, "g2" to 65, "g3" to 50, "g4" to 56,
        "ft" to 75, "bf" to 0, "lx" to 80, "qu" to 55, "hr" to 14, "sr" to 20,
    ),
    Speaker.HARRY to mapOf(
        "sx" to 1, "sm" to 12, "as" to 100, "ap" to 89, "pr" to 80, "br" to 0, "ri" to 86,
        "nf" to 10, "la" to 0, "hs" to 115, "f4" to 3300, "b4" to 200, "f5" to 3850, "b5" to 240,
        "gf" to 70, "gh" to 70, "gv" to 65, "gn" to 73, "g1" to 71, "g2" to 60, "g3" to 52, "g4" to 62,
        "ft" to 60, "bf" to 9, "lx" to 0, "qu" to 10, "hr" to 20, "sr" to 30,
    ),
    Speaker.FRANK to mapOf(
        "sx" to 1, "sm" to 46, "as" to 65, "ap" to 155, "pr" to 90, "br" to 50, "ri" to 40,
        "nf" to 0, "la" to 5, "hs" to 90, "f4" to 3650, "b4" to 280, "f5" to 4200, "b5" to 300,
        "gf" to 68, "gh" to 68, "gv" to 63, "gn" to 75, "g1" to 63, "g2" to 58, "g3" to 56, "g4" to 66,
        "ft" to 100, "bf" to 9, "lx" to 50, "qu" to 0, "hr" to 20, "sr" to 22,
    ),
    Speaker.DENNIS to mapOf(
        "sx" to 1, "sm" to 100, "as" to 100, "ap" to 110, "pr" to 135, "br" to 38, "ri" to 0,
        "nf" to 10, "la" to 0, "hs" to 105, "f4" to 3200, "b4" to 240, "f5" to 3600, "b5" to 280,
        "gf" to 68, "gh" to 68, "gv" to 63, "gn" to 76, "g1" to 75, "g2" to 60, "g3" to 52, "g4" to 61,
        "ft" to 100, "bf" to 9, "lx" to 70, "qu" to 50, "hr" to 20, "sr" to 22,
    ),
    Speaker.KIT to mapOf(
        "sx" to 0, "sm" to 5, "as" to 65, "ap" to 306, "pr" to 210, "br" to 47, "ri" to 40,
        "nf" to 0, "la" to 0, "hs" to 80, "f4" to 6000, "b4" to 6000, "f5" to 6000, "b5" to 6000,
        "gf" to 72, "gh" to 70, "gv" to 65, "gn" to 71, "g1" to 69, "g2" to 69, "g3" to 52, "g4" to 50,
        "ft" to 75, "bf" to 0, "lx" to 75, "qu" to 50, "hr" to 20, "sr" to 22,
    ),
    Speaker.URSULA to mapOf(
        "sx" to 0, "sm" to 60, "as" to 100, "ap" to 240, "pr" to 135, "br" to 0, "ri" to 100,
        "nf" to 10, "la" to 0, "hs" to 95, "f4" to 4450, "b4" to 260, "f5" to 6000, "b5" to 6000,
        "gf" to 70, "gh" to 70, "gv" to 65, "gn" to 74, "g1" to 67, "g2" to 65, "g3" to 51, "g4" to 58,
        "ft" to 100, "bf" to 8, "lx" to 50, "qu" to 30, "hr" to 20, "sr" to 32,
    ),
    Speaker.RITA to mapOf(
        "sx" to 0, "sm" to 24, "as" to 65, "ap" to 106, "pr" to 80, "br" to 46, "ri" to 20,
        "nf" to 0, "la" to 4, "hs" to 95, "f4" to 4000, "b4" to 250, "f5" to 6000, "b5" to 6000,
        "gf" to 72, "gh" to 70, "gv" to 65, "gn" to 73, "g1" to 69, "g2" to 72, "g3" to 48, "g4" to 54,
        "ft" to 0, "bf" to 0, "lx" to 0, "qu" to 30, "hr" to 20, "sr" to 32,
    ),
    Speaker.WENDY to mapOf(
        "sx" to 0, "sm" to 100, "as" to 50, "ap" to 200, "pr" to 175, "br" to 55, "ri" to 0,
        "nf" to 10, "la" to 0, "hs" to 100, "f4" to 4500, "b4" to 400, "f5" to 6000, "b5" to 6000,
        "gf" to 70, "gh" to 68, "gv" to 51, "gn" to 75, "g1" to 69, "g2" to 62, "g3" to 53, "g4" to 55,
        "ft" to 100, "bf" to 0, "lx" to 80, "qu" to 10, "hr" to 20, "sr" to 22,
    ),
)

/**
 * A user-designed DECtalk voice: a name, a base built-in, and a value for
 * every `[:dv]` parameter. Persisted in the shared settings and exchanged as
 * `.dtv`.
 */
data class DECtalkCustomVoice(
    val name: String,
    val base: Speaker,
    /** Every one of the 28 `[:dv]` codes -> value (clamped to the engine's range). */
    val params: Map<String, Int>,
) {
    constructor(name: String, base: Speaker, rawParams: Map<String, Int>, clean: Boolean) :
        this(name, base, if (clean) cleaned(rawParams, base) else rawParams)

    /** A fresh voice snapshotting [base]'s built-in parameters. */
    constructor(name: String, base: Speaker = Speaker.PAUL) :
        this(name, base, base.builtInParams)

    class DtvFormatException(message: String) : Exception(message)

    /** Encode as pretty-printed `.dtv` JSON (format/version/name/base/params). */
    fun toDtv(): String {
        val doc = JSONObject()
            .put("base", base.id)
            .put("format", DTV_FORMAT)
            .put("name", name)
            .put("params", JSONObject(params.toSortedMap().toMap()))
            .put("version", DTV_VERSION)
        return doc.toString(2)
    }

    companion object {
        const val DTV_FORMAT = "dectalk-voice"
        const val DTV_VERSION = 1
        const val DTV_EXTENSION = "dtv"

        /**
         * Validate + clamp a raw parameter map to the full 28-code set,
         * filling any missing code from the base voice's default (matches the
         * add-on's `_cleanParams`, but forgiving of missing keys rather than
         * throwing).
         */
        fun cleaned(params: Map<String, Int>, base: Speaker): Map<String, Int> {
            val defaults = base.builtInParams
            return DECtalkParameter.voiceParameters.associate { p ->
                p.code to p.clamp(params[p.code] ?: defaults[p.code] ?: p.neutral)
            }
        }

        /**
         * Decode a `.dtv` document. The returned voice's `name` is the file's
         * own name; callers dedupe it against existing voices.
         */
        fun fromDtv(text: String): DECtalkCustomVoice {
            val doc = runCatching { JSONObject(text) }.getOrNull()
                ?: throw DtvFormatException("Not a DECtalk voice (.dtv) file.")
            if (doc.optString("format") != DTV_FORMAT) {
                throw DtvFormatException("Not a DECtalk voice (.dtv) file.")
            }
            if (doc.optInt("version", DTV_VERSION) > DTV_VERSION) {
                throw DtvFormatException("This voice file needs a newer version of the app.")
            }
            val base = speakerFromId(doc.optString("base", "paul")) ?: Speaker.PAUL
            val raw = mutableMapOf<String, Int>()
            doc.optJSONObject("params")?.let { p ->
                for (code in p.keys()) raw[code] = p.optInt(code)
            }
            val name = doc.optString("name").trim().ifEmpty { "Imported voice" }
            return DECtalkCustomVoice(name, base, raw, clean = true)
        }
    }
}

/**
 * Which voice the app / TTS service should speak with: a stock built-in, or a
 * user-designed custom voice referenced by name.
 */
sealed interface DECtalkVoiceSelection {
    data class BuiltIn(val speaker: Speaker) : DECtalkVoiceSelection
    data class Custom(val name: String) : DECtalkVoiceSelection
}
