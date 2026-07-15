package me.brynify.dectalk

import org.junit.Assert.assertEquals
import org.junit.Test

class EngineAsciiTest {

    @Test
    fun smartPunctuationBecomesAscii() {
        val curlyQuote = 0x201C.toChar()   // left double quote
        val curlyQuote2 = 0x201D.toChar()  // right double quote
        val apostrophe = 0x2019.toChar()
        val enDash = 0x2013.toChar()
        val ellipsis = 0x2026.toChar()
        assertEquals(
            "\"Hello\" - it's fine...",
            DECtalkText.engineAscii("${curlyQuote}Hello$curlyQuote2 $enDash it${apostrophe}s fine$ellipsis"),
        )
    }

    @Test
    fun invisibleSpacesBecomePlainSpaces() {
        val nbsp = 0x00A0.toChar()
        val thinSpace = 0x2009.toChar()
        val bom = 0xFEFF.toChar()
        assertEquals("a b c", DECtalkText.engineAscii("a${nbsp}b${thinSpace}c$bom"))
    }

    @Test
    fun accentsFoldToAscii() {
        val eAcute = 0x00E9.toChar()
        assertEquals("cafe", DECtalkText.engineAscii("caf$eAcute"))
    }

    @Test
    fun remainingNonAsciiBecomesSpace() {
        val cjk = 0x4E2D.toChar()
        assertEquals("a b", DECtalkText.engineAscii("a${cjk}b"))
    }
}
