package me.brynify.dectalk

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.math.abs

/** On-device engine tests: renders real, non-silent audio (as the Apple
 *  project's `swift test` does). */
@RunWith(AndroidJUnit4::class)
class DECtalkSynthesizerTest {

    private fun createSynth(): DECtalkSynthesizer {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val synth = DECtalkSynthesizer.create(context)
        assertNotNull("engine failed to start (dictionary missing?)", synth)
        return synth!!
    }

    @Test
    fun rendersNonSilentAudio() {
        createSynth().use { synth ->
            assertEquals(11025, synth.sampleRate)
            val samples = synth.render("Hello, this is a test of the DECtalk speech synthesizer.")
            assertTrue("no samples produced", samples.size > 1000)
            val peak = samples.maxOf { abs(it.toInt()) }
            assertTrue("audio is silent (peak=$peak)", peak > 1000)
        }
    }

    @Test
    fun speakersProduceDifferentAudio() {
        createSynth().use { synth ->
            synth.speaker = DECtalkSynthesizer.Speaker.PAUL
            val paul = synth.render("Hello there.")
            synth.speaker = DECtalkSynthesizer.Speaker.BETTY
            val betty = synth.render("Hello there.")
            assertTrue(paul.isNotEmpty() && betty.isNotEmpty())
            assertTrue("voices produced identical audio", !paul.contentEquals(betty))
        }
    }

    @Test
    fun fasterRateProducesFewerSamples() {
        createSynth().use { synth ->
            synth.rate = 120
            val slow = synth.render("The quick brown fox jumps over the lazy dog.")
            synth.rate = 400
            val fast = synth.render("The quick brown fox jumps over the lazy dog.")
            assertTrue("rate had no effect (${slow.size} vs ${fast.size})", fast.size < slow.size)
        }
    }

    @Test
    fun engineAsciiSanitizesSmartPunctuation() {
        assertEquals("\"Hello\" - it's fine...", DECtalkSynthesizer.engineAscii("“Hello” – it’s fine…"))
        assertEquals("cafe", DECtalkSynthesizer.engineAscii("café"))
    }
}
