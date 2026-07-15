package me.brynify.dectalk

import java.text.Normalizer

/**
 * Text preprocessing for the DECtalk engine. Pure functions with no native
 * dependency, so they are unit-testable on the host JVM (DECtalkSynthesizer's
 * class init loads the native library).
 *
 * Non-ASCII characters are written as \u escapes on purpose: several are
 * invisible, and tooling silently normalizes them as literals.
 */
object DECtalkText {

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
                '“', '”', '„', '‟',                    // curly double quotes
                '«', '»' -> sb.append('"')                       // guillemets
                '–', '―', '−' -> sb.append('-')             // en dash, horizontal bar, minus
                '—' -> sb.append(" - ")                               // em dash
                '•' -> sb.append('-')                                 // bullet
                '·' -> sb.append('.')                                 // middle dot
                '…' -> sb.append("...")                               // ellipsis
                '\u00A0', '\u2007', '\u2009', '\u202F' -> sb.append(' ')  // no-break/thin spaces
                '\uFEFF' -> {}                                // BOM / zero-width no-break
                else -> sb.append(ch)
            }
        }
        // Fold accents (cafe with accent -> cafe), then replace any
        // remaining non-ASCII with a space.
        val folded = Normalizer.normalize(sb, Normalizer.Form.NFKD)
            .filterNot { it in '\u0300'..'\u036F' } // combining diacritics
        return buildString(folded.length) {
            for (ch in folded) append(if (ch.code < 128) ch else ' ')
        }
    }

    /**
     * Splits mixed-case words so DECtalk pronounces the parts instead of
     * guessing at the whole: "iOS" -> "i OS", "DECTalk" -> "DEC Talk",
     * "FastSMRW" -> "Fast SMRW", "MewWheel" -> "Mew Wheel".
     *
     * A space is inserted at a lower->UPPER boundary, and inside an uppercase
     * run before the letter that starts a lowercased word. Text inside square
     * brackets (inline DECtalk commands, phonemic input) is left untouched.
     */
    fun splitMultiCase(text: String): String {
        val sb = StringBuilder(text.length + 16)
        var bracketDepth = 0
        for (i in text.indices) {
            val c = text[i]
            when (c) {
                '[' -> bracketDepth++
                ']' -> if (bracketDepth > 0) bracketDepth--
            }
            if (i > 0 && bracketDepth == 0) {
                val prev = text[i - 1]
                val boundary =
                    (prev.isLowerCase() && c.isUpperCase()) ||
                        (prev.isUpperCase() && c.isUpperCase() &&
                            i + 1 < text.length && text[i + 1].isLowerCase())
                if (boundary) sb.append(' ')
            }
            sb.append(c)
        }
        return sb.toString()
    }
}
