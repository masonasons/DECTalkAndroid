package me.brynify.dectalk

import android.content.Context
import java.io.Closeable
import java.io.File
import java.text.Normalizer

/**
 * A thin, safe Kotlin wrapper around the DECtalk formant synthesizer.
 *
 * Synthesis is synchronous and CPU-bound: call [render] off the main thread.
 * Each instance owns one engine handle; the underlying C layer serializes
 * concurrent synthesis internally. Callers must not mutate [rate] / [speaker]
 * concurrently with an in-flight [render].
 */
class DECtalkSynthesizer private constructor(private val handle: Long) : Closeable {

    /** The nine predefined DECtalk voices. */
    enum class Speaker(val displayName: String) {
        PAUL("Perfect Paul"),
        BETTY("Beautiful Betty"),
        HARRY("Huge Harry"),
        FRANK("Frail Frank"),
        DENNIS("Doctor Dennis"),
        KIT("Kit the Kid"),
        URSULA("Uppity Ursula"),
        RITA("Rough Rita"),
        WENDY("Whispering Wendy"),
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
        return nativeSpeak(handle, engineAscii(text), sink) == 0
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

        /**
         * The DECtalk engine is ASCII/Latin-1 era: raw multi-byte UTF-8 (curly
         * quotes, em-dashes, accented letters, ...) is spoken byte-by-byte as
         * symbol names ("circumflex"). Map common smart punctuation to ASCII,
         * strip diacritics, and drop anything else non-ASCII.
         */
        fun engineAscii(text: String): String {
            val sb = StringBuilder(text.length)
            for (ch in text) {
                when (ch) {
                    '‘', '’', '‚', '‛' -> sb.append('\'')  // curly single quotes
                    '“', '”', '„', '‟',
                    '«', '»' -> sb.append('"')                       // curly double quotes, guillemets
                    '–', '―', '−' -> sb.append('-')             // en dash, horizontal bar, minus
                    '—' -> sb.append(" - ")                               // em dash
                    '•' -> sb.append('-')                                 // bullet
                    '·' -> sb.append('.')                                 // middle dot
                    '…' -> sb.append("...")                               // ellipsis
                    ' ', ' ', ' ', ' ' -> sb.append(' ')   // no-break/thin spaces
                    '﻿' -> {}                                             // BOM / zero-width no-break
                    else -> sb.append(ch)
                }
            }
            // Fold accents (cafe with accent -> cafe), then replace any
            // remaining non-ASCII with a space.
            val folded = Normalizer.normalize(sb, Normalizer.Form.NFKD)
                .filterNot { it in '̀'..'ͯ' } // combining diacritics
            return buildString(folded.length) {
                for (ch in folded) append(if (ch.code < 128) ch else ' ')
            }
        }

        @JvmStatic private external fun nativeCreate(dicDir: String): Long
        @JvmStatic private external fun nativeDestroy(handle: Long)
        @JvmStatic private external fun nativeSampleRate(handle: Long): Int
        @JvmStatic private external fun nativeSetRate(handle: Long, wpm: Int)
        @JvmStatic private external fun nativeSetSpeaker(handle: Long, speaker: Int)
        @JvmStatic private external fun nativeSpeak(handle: Long, text: String, sink: SampleSink): Int
    }
}
