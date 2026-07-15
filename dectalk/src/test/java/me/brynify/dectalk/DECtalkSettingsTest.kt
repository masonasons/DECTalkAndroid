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
