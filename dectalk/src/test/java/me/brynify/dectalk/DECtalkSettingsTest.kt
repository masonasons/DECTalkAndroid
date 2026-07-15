package me.brynify.dectalk

import me.brynify.dectalk.DECtalkSynthesizer.Speaker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DECtalkSettingsTest {

    @Test
    fun defaultCommandPrefix() {
        assertEquals(
            "[:rate 200][:vo set 72][:spf 100][:pp 0 :cp 0]",
            DECtalkSettings().commandPrefix(Speaker.PAUL),
        )
    }

    @Test
    fun rateOverrideReplacesStoredRate() {
        val prefix = DECtalkSettings(rate = 200).commandPrefix(Speaker.PAUL, rateOverride = 350)
        assertEquals("[:rate 350][:vo set 72][:spf 100][:pp 0 :cp 0]", prefix)
    }

    @Test
    fun voiceOverridesEmitInCatalogOrder() {
        val settings = DECtalkSettings()
            .withOverride("hs", 120, Speaker.BETTY)
            .withOverride("ap", 180, Speaker.BETTY)
        // "ap" precedes "hs" in the catalog regardless of insertion order.
        assertEquals(
            "[:rate 200][:vo set 72][:spf 100][:pp 0 :cp 0][:dv ap 180 hs 120]",
            settings.commandPrefix(Speaker.BETTY),
        )
        // Other speakers are unaffected.
        assertEquals(
            "[:rate 200][:vo set 72][:spf 100][:pp 0 :cp 0]",
            settings.commandPrefix(Speaker.PAUL),
        )
    }

    @Test
    fun pitchPercentScalesVoiceDefaultPitch() {
        // Paul's built-in ap is 122 Hz; 150% -> 183 Hz.
        assertEquals(
            "[:rate 200][:vo set 72][:spf 100][:pp 0 :cp 0][:dv ap 183]",
            DECtalkSettings().commandPrefix(Speaker.PAUL, pitchPercent = 150),
        )
        // 100% emits no [:dv] at all.
        assertEquals(
            "[:rate 200][:vo set 72][:spf 100][:pp 0 :cp 0]",
            DECtalkSettings().commandPrefix(Speaker.PAUL, pitchPercent = 100),
        )
    }

    @Test
    fun pitchPercentScalesUserApOverrideWhenSet() {
        val settings = DECtalkSettings().withOverride("ap", 300, Speaker.PAUL)
        // 50% of the user's 300 Hz, not of Paul's built-in 122 Hz.
        assertEquals(
            "[:rate 200][:vo set 72][:spf 100][:pp 0 :cp 0][:dv ap 150]",
            settings.commandPrefix(Speaker.PAUL, pitchPercent = 50),
        )
        // The stored settings are untouched.
        assertEquals(300, settings.override("ap", Speaker.PAUL))
    }

    @Test
    fun pitchPercentClampsToCatalogRange() {
        // Kit's 285 Hz at 250% would be 712 -> clamped to 400.
        assertEquals(
            "[:rate 200][:vo set 72][:spf 100][:pp 0 :cp 0][:dv ap 400]",
            DECtalkSettings().commandPrefix(Speaker.KIT, pitchPercent = 250),
        )
        // Harry's 90 Hz at 25% would be 22 -> clamped to 50.
        assertEquals(
            "[:rate 200][:vo set 72][:spf 100][:pp 0 :cp 0][:dv ap 50]",
            DECtalkSettings().commandPrefix(Speaker.HARRY, pitchPercent = 25),
        )
    }

    @Test
    fun clearingOverrides() {
        var settings = DECtalkSettings()
            .withOverride("ap", 90, Speaker.HARRY)
            .withOverride("pr", 50, Speaker.HARRY)
        settings = settings.withoutOverride("ap", Speaker.HARRY)
        assertNull(settings.override("ap", Speaker.HARRY))
        assertEquals(50, settings.override("pr", Speaker.HARRY))
        settings = settings.withoutOverrides(Speaker.HARRY)
        assertEquals(DECtalkSettings(), settings)
    }

    @Test
    fun jsonRoundTrip() {
        val settings = DECtalkSettings(
            rate = 300, volume = 50, spf = 90, sentencePause = 120, commaPause = 40,
        )
            .withOverride("ap", 200, Speaker.WENDY)
            .withOverride("br", 40, Speaker.WENDY)
            .withOverride("sx", 0, Speaker.PAUL)
        assertEquals(settings, DECtalkSettings.fromJson(settings.toJson()))
    }

    @Test
    fun decodingIsForgiving() {
        assertEquals(DECtalkSettings(), DECtalkSettings.fromJson(null))
        assertEquals(DECtalkSettings(), DECtalkSettings.fromJson("not json"))
        assertEquals(DECtalkSettings(rate = 250), DECtalkSettings.fromJson("""{"rate":250}"""))
    }
}
