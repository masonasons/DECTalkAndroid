package me.brynify.dectalk.app

import android.content.Context
import me.brynify.dectalk.DECtalkSynthesizer

/**
 * Process-wide DECtalk engine. The demo activity and the TTS service run in
 * the same process and share one engine handle; DECtalkSynthesizer serializes
 * concurrent renders internally.
 */
object EngineHolder {
    @Volatile
    private var synth: DECtalkSynthesizer? = null

    fun get(context: Context): DECtalkSynthesizer? =
        synth ?: synchronized(this) {
            synth ?: DECtalkSynthesizer.create(context.applicationContext)
                .also { synth = it }
        }
}
