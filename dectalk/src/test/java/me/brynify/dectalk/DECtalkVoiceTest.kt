package me.brynify.dectalk

import me.brynify.dectalk.DECtalkSynthesizer.Speaker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class DECtalkVoiceTest {

    @Test
    fun builtInParamsCoverEveryCatalogCodeWithinRange() {
        for (speaker in Speaker.entries) {
            val params = speaker.builtInParams
            for (p in DECtalkParameter.voiceParameters) {
                val value = params[p.code]
                assertTrue("${speaker.name} missing ${p.code}", value != null)
                assertTrue(
                    "${speaker.name} ${p.code}=$value outside ${p.range}",
                    value in p.range,
                )
            }
            assertEquals(DECtalkParameter.voiceParameters.size, params.size)
        }
    }

    @Test
    fun newVoiceSnapshotsBaseDefaults() {
        val voice = DECtalkCustomVoice("Mine", Speaker.HARRY)
        assertEquals(Speaker.HARRY.builtInParams, voice.params)
    }

    @Test
    fun cleanedClampsAndFillsMissing() {
        val cleaned = DECtalkCustomVoice.cleaned(
            mapOf("ap" to 9999, "hs" to 1),
            Speaker.PAUL,
        )
        assertEquals(350, cleaned["ap"])  // clamped to ceiling
        assertEquals(65, cleaned["hs"])   // clamped to floor
        assertEquals(100, cleaned["pr"])  // filled from Paul's defaults
        assertEquals(DECtalkParameter.voiceParameters.size, cleaned.size)
    }

    @Test
    fun dtvRoundTrip() {
        val voice = DECtalkCustomVoice("My Robot", Speaker.URSULA)
            .let { it.copy(params = it.params + ("ap" to 111) + ("sm" to 90)) }
        val restored = DECtalkCustomVoice.fromDtv(voice.toDtv())
        assertEquals(voice, restored)
    }

    @Test
    fun dtvDocumentShapeMatchesTheAddOn() {
        val dtv = DECtalkCustomVoice("V", Speaker.PAUL).toDtv()
        assertTrue(dtv.contains("\"format\": \"dectalk-voice\""))
        assertTrue(dtv.contains("\"version\": 1"))
        assertTrue(dtv.contains("\"base\": \"paul\""))
        assertTrue(dtv.contains("\"name\": \"V\""))
    }

    @Test
    fun dtvRejectsWrongFormatAndNewerVersion() {
        assertThrows(DECtalkCustomVoice.DtvFormatException::class.java) {
            DECtalkCustomVoice.fromDtv("""{"format":"something-else"}""")
        }
        assertThrows(DECtalkCustomVoice.DtvFormatException::class.java) {
            DECtalkCustomVoice.fromDtv("""{"format":"dectalk-voice","version":99}""")
        }
        assertThrows(DECtalkCustomVoice.DtvFormatException::class.java) {
            DECtalkCustomVoice.fromDtv("not json at all")
        }
    }

    @Test
    fun dtvImportToleratesMissingNameAndParams() {
        val voice = DECtalkCustomVoice.fromDtv("""{"format":"dectalk-voice","base":"betty"}""")
        assertEquals("Imported voice", voice.name)
        assertEquals(Speaker.BETTY, voice.base)
        assertEquals(Speaker.BETTY.builtInParams, voice.params)
    }

    @Test
    fun speakerLettersMatchTheAddOn() {
        assertEquals(
            listOf("p", "b", "h", "f", "d", "k", "u", "r", "w"),
            Speaker.entries.map { it.letter },
        )
    }
}
