package me.brynify.dectalk

import org.junit.Assert.assertEquals
import org.junit.Test

class SplitMultiCaseTest {

    private fun split(s: String) = DECtalkText.splitMultiCase(s)

    @Test
    fun lowerToUpperBoundary() {
        assertEquals("i OS", split("iOS"))
        assertEquals("Mew Wheel", split("MewWheel"))
        assertEquals("Fast SMRW", split("FastSMRW"))
        assertEquals("camel Case Words", split("camelCaseWords"))
    }

    @Test
    fun acronymFollowedByWord() {
        assertEquals("DEC Talk", split("DECTalk"))
        assertEquals("HTML Parser", split("HTMLParser"))
    }

    @Test
    fun plainTextUntouched() {
        assertEquals("Hello there, World.", split("Hello there, World."))
        assertEquals("ALLCAPS stays", split("ALLCAPS stays"))
        assertEquals("lowercase stays", split("lowercase stays"))
        assertEquals("", split(""))
        assertEquals("A", split("A"))
    }

    @Test
    fun insideSentences() {
        assertEquals(
            "Get the i OS build of DEC Talk from Git Hub.",
            split("Get the iOS build of DECTalk from GitHub."),
        )
    }

    @Test
    fun bracketedCommandsUntouched() {
        assertEquals("[:dv ap 90]hello World", split("[:dv ap 90]hello World"))
        assertEquals("[:name Paul] says i OS", split("[:name Paul] says iOS"))
        assertEquals("[hxAEpiy] phonemic", split("[hxAEpiy] phonemic"))
    }
}
