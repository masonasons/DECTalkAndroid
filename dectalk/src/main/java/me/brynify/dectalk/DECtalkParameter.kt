package me.brynify.dectalk

/**
 * Metadata for one adjustable DECtalk parameter, used to drive UI (sliders)
 * and to build the inline command string the engine understands.
 *
 * Ranges are generous; DECtalk clamps out-of-range values to the nearest legal
 * value, so these bounds only need to be reasonable, not exact.
 */
data class DECtalkParameter(
    val code: String,   // DECtalk [:dv] code, e.g. "ap"
    val name: String,
    val unit: String,
    val range: IntRange,
    val neutral: Int,   // slider start when an override is enabled
    val category: Category,
) {
    enum class Category(val displayName: String) {
        PITCH("Pitch & Intonation"),
        QUALITY("Voice Quality"),
        FORMANTS("Formants"),
        GAINS("Source Gains"),
    }

    /** Clamp [value] to this parameter's accepted range. */
    fun clamp(value: Int): Int = value.coerceIn(range.first, range.last)

    companion object {
        /**
         * Every per-voice `[:dv]` parameter, all verified to be accepted by
         * the engine (unlike `lo`, which the engine speaks rather than
         * consumes). Ranges match the DECtalk NVDA add-on's `VOICE_LIMITS`
         * exactly, so a `.dtv` voice file is interchangeable between this app
         * and the add-on, and every built-in voice's real value is
         * representable.
         */
        val voiceParameters: List<DECtalkParameter> = listOf(
            // Pitch & intonation
            DECtalkParameter("ap", "Average Pitch", "Hz", 50..350, 122, Category.PITCH),
            DECtalkParameter("pr", "Pitch Range", "%", 0..250, 100, Category.PITCH),
            DECtalkParameter("as", "Assertiveness", "%", 0..200, 100, Category.PITCH),
            DECtalkParameter("bf", "Baseline Fall", "Hz", 0..90, 18, Category.PITCH),
            DECtalkParameter("hr", "Hat Rise", "Hz", 2..100, 18, Category.PITCH),
            DECtalkParameter("sr", "Stress Rise", "Hz", 1..100, 32, Category.PITCH),
            // Voice quality
            DECtalkParameter("hs", "Head Size", "%", 65..145, 100, Category.QUALITY),
            DECtalkParameter("sm", "Smoothness", "%", 0..100, 3, Category.QUALITY),
            DECtalkParameter("ri", "Richness", "%", 0..100, 70, Category.QUALITY),
            DECtalkParameter("br", "Breathiness", "dB", 0..72, 0, Category.QUALITY),
            DECtalkParameter("la", "Laryngealization", "%", 0..100, 0, Category.QUALITY),
            DECtalkParameter("lx", "Lax Breathiness", "%", 0..100, 0, Category.QUALITY),
            DECtalkParameter("qu", "Quickness", "%", 0..100, 40, Category.QUALITY),
            DECtalkParameter("nf", "Fixed OG Samples", "", 0..100, 0, Category.QUALITY),
            DECtalkParameter("ft", "Spectral Tilt", "%", 0..100, 75, Category.QUALITY),
            DECtalkParameter("sx", "Sex (0=F, 1=M)", "", 0..1, 1, Category.QUALITY),
            // Formants
            DECtalkParameter("f4", "Formant 4 Freq", "Hz", 2000..6000, 3300, Category.FORMANTS),
            DECtalkParameter("b4", "Formant 4 BW", "Hz", 100..6000, 260, Category.FORMANTS),
            DECtalkParameter("f5", "Formant 5 Freq", "Hz", 2500..6000, 3650, Category.FORMANTS),
            DECtalkParameter("b5", "Formant 5 BW", "Hz", 100..6000, 330, Category.FORMANTS),
            // Source gains
            DECtalkParameter("gv", "Gain: Voicing", "dB", 0..87, 65, Category.GAINS),
            DECtalkParameter("gh", "Gain: Aspiration", "dB", 0..87, 70, Category.GAINS),
            DECtalkParameter("gf", "Gain: Frication", "dB", 0..87, 70, Category.GAINS),
            DECtalkParameter("gn", "Gain: Nasalization", "dB", 0..87, 74, Category.GAINS),
            DECtalkParameter("g1", "Gain: Cascade F1", "dB", 0..87, 68, Category.GAINS),
            DECtalkParameter("g2", "Gain: Cascade F2", "dB", 0..87, 60, Category.GAINS),
            DECtalkParameter("g3", "Gain: Cascade F3", "dB", 0..87, 48, Category.GAINS),
            DECtalkParameter("g4", "Gain: Cascade F4", "dB", 0..87, 64, Category.GAINS),
        )

        fun voiceParameters(category: Category): List<DECtalkParameter> =
            voiceParameters.filter { it.category == category }

        fun voiceParameter(code: String): DECtalkParameter? =
            voiceParameters.firstOrNull { it.code == code }
    }
}

/** Metadata for the global (voice-independent) parameters. */
data class DECtalkGlobalParameter(
    val key: String,
    val name: String,
    val unit: String,
    val range: IntRange,
) {
    companion object {
        val rate = DECtalkGlobalParameter("rate", "Rate", "wpm", 75..600)
        val volume = DECtalkGlobalParameter("volume", "Volume", "", 0..99)
        val spf = DECtalkGlobalParameter("spf", "SPF", "", 0..100)
        val sentencePause = DECtalkGlobalParameter("sentencePause", "Sentence Pause", "ms", -380..2000)
        val commaPause = DECtalkGlobalParameter("commaPause", "Comma Pause", "ms", -40..2000)

        val all: List<DECtalkGlobalParameter> = listOf(rate, volume, spf, sentencePause, commaPause)
    }
}
