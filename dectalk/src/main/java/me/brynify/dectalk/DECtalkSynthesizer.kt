package me.brynify.dectalk

import android.content.Context
import java.io.Closeable
import java.io.File

/**
 * A thin, safe Kotlin wrapper around the DECtalk formant synthesizer.
 *
 * Synthesis is synchronous and CPU-bound: call [render] off the main thread.
 * Each instance owns one engine handle; the underlying C layer serializes
 * concurrent synthesis internally. Callers must not mutate [rate] / [speaker]
 * concurrently with an in-flight [render].
 */
class DECtalkSynthesizer private constructor(private val handle: Long) : Closeable {

    /**
     * The nine predefined DECtalk voices. [defaultAveragePitch] is each
     * voice's built-in `ap` value in Hz, from the engine's active voice
     * definition tables (upstream ph/p_us_vdf1.c, HLSYN build: DIANE Betty,
     * SBART Ursula) — the baseline a TTS client's pitch setting scales from.
     */
    enum class Speaker(val displayName: String, val defaultAveragePitch: Int) {
        PAUL("Perfect Paul", 122),
        BETTY("Beautiful Betty", 200),
        HARRY("Huge Harry", 90),
        FRANK("Frail Frank", 155),
        DENNIS("Doctor Dennis", 110),
        KIT("Kit the Kid", 285),
        URSULA("Uppity Ursula", 240),
        RITA("Rough Rita", 106),
        WENDY("Whispering Wendy", 200),
    }

    /** Receives blocks of signed 16-bit mono PCM at [sampleRate]. */
    fun interface SampleSink {
        fun onSamples(samples: ShortArray)
    }

    /** Native output sample rate (Hz). */
    val sampleRate: Int = nativeSampleRate(handle)

    /** Words per minute (roughly 75..600). Default 200. */
    var rate: Int = DEFAULT_RATE
        set(value) {
            field = value
            nativeSetRate(handle, value)
        }

    /** Active voice. Default [Speaker.PAUL]. */
    var speaker: Speaker = Speaker.PAUL
        set(value) {
            field = value
            nativeSetSpeaker(handle, value.ordinal)
        }

    @Volatile
    private var closed = false

    /**
     * Synthesizes [text], streaming PCM blocks to [sink] as they are produced.
     * Blocks until synthesis completes. Returns true on success.
     */
    @Synchronized
    fun render(text: String, sink: SampleSink): Boolean {
        check(!closed) { "DECtalkSynthesizer is closed" }
        return nativeSpeak(handle, DECtalkText.engineAscii(text), sink) == 0
    }

    /**
     * Atomically selects [speaker] and [rate], then synthesizes [text] to
     * [sink]. Safe to call from multiple threads sharing one instance.
     */
    @Synchronized
    fun render(text: String, speaker: Speaker, rate: Int, sink: SampleSink): Boolean {
        this.speaker = speaker
        this.rate = rate.coerceIn(MIN_RATE, MAX_RATE)
        return render(text, sink)
    }

    /**
     * Synthesizes [text] and returns the complete signed 16-bit mono PCM.
     * Blocks until synthesis completes.
     */
    fun render(text: String): ShortArray {
        val chunks = ArrayList<ShortArray>()
        var total = 0
        render(text) { samples ->
            chunks.add(samples)
            total += samples.size
        }
        val out = ShortArray(total)
        var pos = 0
        for (c in chunks) {
            c.copyInto(out, pos)
            pos += c.size
        }
        return out
    }

    @Synchronized
    override fun close() {
        if (!closed) {
            closed = true
            nativeDestroy(handle)
        }
    }

    companion object {
        const val DEFAULT_RATE = 200
        const val MIN_RATE = 75
        const val MAX_RATE = 600

        private const val DIC_ASSET_DIR = "dectalk"
        private const val DIC_NAME = "dtalk_us.dic"

        init {
            System.loadLibrary("dectalk")
        }

        /**
         * Creates a synthesizer, installing the bundled dictionary into app
         * storage on first use. Returns null if the engine fails to start.
         */
        fun create(context: Context): DECtalkSynthesizer? {
            val dir = installDictionary(context) ?: return null
            val handle = nativeCreate(dir.absolutePath)
            if (handle == 0L) return null
            return DECtalkSynthesizer(handle).apply {
                rate = DEFAULT_RATE
                speaker = Speaker.PAUL
            }
        }

        /**
         * Copies the bundled dictionary asset into filesDir (the engine reads
         * it from a real directory, not an APK). Skipped when already present
         * with the same size. Returns the directory containing the dictionary.
         */
        fun installDictionary(context: Context): File? = runCatching {
            val dir = File(context.filesDir, DIC_ASSET_DIR).apply { mkdirs() }
            val dst = File(dir, DIC_NAME)
            context.assets.open("$DIC_ASSET_DIR/$DIC_NAME").use { input ->
                val assetSize = input.available().toLong()
                if (!dst.exists() || dst.length() != assetSize) {
                    val tmp = File(dir, "$DIC_NAME.tmp")
                    tmp.outputStream().use { input.copyTo(it) }
                    if (!tmp.renameTo(dst)) {
                        tmp.delete()
                        return@runCatching null
                    }
                }
            }
            dir
        }.getOrNull()

        @JvmStatic private external fun nativeCreate(dicDir: String): Long
        @JvmStatic private external fun nativeDestroy(handle: Long)
        @JvmStatic private external fun nativeSampleRate(handle: Long): Int
        @JvmStatic private external fun nativeSetRate(handle: Long, wpm: Int)
        @JvmStatic private external fun nativeSetSpeaker(handle: Long, speaker: Int)
        @JvmStatic private external fun nativeSpeak(handle: Long, text: String, sink: SampleSink): Int
    }
}
