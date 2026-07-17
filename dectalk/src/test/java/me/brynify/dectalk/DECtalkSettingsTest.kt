package me.brynify.dectalk

import me.brynify.dectalk.DECtalkSynthesizer.Speaker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DECtalkSettingsTest {

    private val globals = "[:rate 200][:vo set 72][:spf 100][:pp 0 :cp 0]"

    @Test
    fun builtInPrefixIsGlobalsOnly() {
        // Built-in voices get no [:dv] — the engine's speaker selection
        // provides the voice.
        assertEquals(globals, DECtalkSettings().commandPrefix(Speaker.PAUL))
        assertEquals(globals, DECtalkSettings().commandPrefix(Speaker.BETTY))
    }

    @Test
    fun rateOverrideReplacesStoredRate() {
        assertEquals(
            "[:rate 350][:vo set 72][:spf 100][:pp 0 :cp 0]",
            DECtalkSettings(rate = 200).commandPrefix(Speaker.PAUL, rateOverride = 350),
        )
    }

    @Test
    fun customVoicePrefixEmitsEveryParameterInCatalogOrder() {
        val voice = DECtalkCustomVoice("Test", Speaker.PAUL)
        val prefix = DECtalkSettings().commandPrefix(voice)
        assertTrue(prefix.startsWith(globals + "[:dv "))
        // All 28 parameters present, in catalog order.
        val dv = prefix.substringAfter("[:dv ").substringBefore("]")
        val codes = dv.split(" ").filterIndexed { i, _ -> i % 2 == 0 }
        assertEquals(DECtalkParameter.voiceParameters.map { it.code }, codes)
        // Values are Paul's built-ins.
        assertTrue(dv.contains("ap 122"))
        assertTrue(dv.contains("hs 100"))
    }

    @Test
    fun pitchPercentScalesBuiltInVoicePitch() {
        // Paul's built-in ap is 122 Hz; 150% -> 183 Hz, emitted as an [:dv ap].
        assertEquals(
            "$globals[:dv ap 183]",
            DECtalkSettings().commandPrefix(Speaker.PAUL, pitchPercent = 150),
        )
        // 100% emits no [:dv] at all.
        assertEquals(globals, DECtalkSettings().commandPrefix(Speaker.PAUL, pitchPercent = 100))
        // Kit's 306 Hz at 200% clamps to the catalog's 350 Hz ceiling.
        assertEquals(
            "$globals[:dv ap 350]",
            DECtalkSettings().commandPrefix(Speaker.KIT, pitchPercent = 200),
        )
    }

    @Test
    fun pitchPercentScalesCustomVoicePitch() {
        val voice = DECtalkCustomVoice("High Paul", Speaker.PAUL)
            .let { it.copy(params = it.params + ("ap" to 300)) }
        val prefix = DECtalkSettings(customVoices = mapOf("High Paul" to voice))
            .commandPrefix(voice, pitchPercent = 50)
        // 50% of the voice's own 300 Hz, not of Paul's built-in 122 Hz.
        assertTrue(prefix.contains("ap 150"))
    }

    @Test
    fun resolveFallsBackToPaulForDeletedCustomVoice() {
        val (prefix, base) = DECtalkSettings()
            .resolve(DECtalkVoiceSelection.Custom("Gone"))
        assertEquals(globals, prefix)
        assertEquals(Speaker.PAUL, base)
    }

    @Test
    fun resolveCustomVoiceUsesItsBase() {
        val voice = DECtalkCustomVoice("Kid", Speaker.KIT)
        val settings = DECtalkSettings(customVoices = mapOf("Kid" to voice))
        val (prefix, base) = settings.resolve(DECtalkVoiceSelection.Custom("Kid"))
        assertEquals(Speaker.KIT, base)
        assertTrue(prefix.contains("[:dv "))
    }

    @Test
    fun jsonRoundTrip() {
        val settings = DECtalkSettings(
            rate = 300, volume = 50, spf = 90, sentencePause = 120, commaPause = 40,
            splitMultiCase = false,
            customVoices = mapOf(
                "Deep Harry" to DECtalkCustomVoice("Deep Harry", Speaker.HARRY),
                "Fast Kid" to DECtalkCustomVoice("Fast Kid", Speaker.KIT),
            ),
        )
        assertEquals(settings, DECtalkSettings.fromJson(settings.toJson()))
    }

    @Test
    fun decodingIsForgiving() {
        assertEquals(DECtalkSettings(), DECtalkSettings.fromJson(null))
        assertEquals(DECtalkSettings(), DECtalkSettings.fromJson("not json"))
        assertEquals(DECtalkSettings(rate = 250), DECtalkSettings.fromJson("""{"rate":250}"""))
    }
}
