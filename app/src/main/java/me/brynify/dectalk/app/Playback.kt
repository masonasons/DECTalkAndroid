package me.brynify.dectalk.app

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import me.brynify.dectalk.DECtalkCustomVoice
import me.brynify.dectalk.DECtalkSettingsStore
import me.brynify.dectalk.DECtalkSynthesizer.Speaker
import me.brynify.dectalk.DECtalkText
import me.brynify.dectalk.DECtalkVoiceSelection
import kotlin.concurrent.thread

/** Renders text with the stored settings applied and plays it on an AudioTrack. */
object Playback {

    @Volatile
    private var current: AudioTrack? = null

    /**
     * Synthesizes and plays [text] with a voice [selection] on a background
     * thread. Replaces any playback already in progress. Returns false if the
     * engine is unavailable.
     */
    fun speak(context: Context, text: String, selection: DECtalkVoiceSelection): Boolean =
        play(context) { settings ->
            val (prefix, base) = settings.resolve(selection)
            val body = if (settings.splitMultiCase) DECtalkText.splitMultiCase(text) else text
            Triple(prefix, base, body)
        }

    /**
     * Previews a custom voice's raw parameters directly (the Voice Manager's
     * Test button, so a preview sounds exactly like the saved voice would).
     */
    fun preview(context: Context, voice: DECtalkCustomVoice, text: String): Boolean =
        play(context) { settings ->
            Triple(settings.commandPrefix(voice), voice.base, text)
        }

    private fun play(
        context: Context,
        prepare: (me.brynify.dectalk.DECtalkSettings) -> Triple<String, Speaker, String>,
    ): Boolean {
        val appContext = context.applicationContext
        if (EngineHolder.get(appContext) == null) return false
        thread(name = "dectalk-playback") {
            val synth = EngineHolder.get(appContext) ?: return@thread
            val settings = DECtalkSettingsStore.shared(appContext).settings
            val (prefix, base, body) = prepare(settings)

            stop()
            val track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build(),
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(synth.sampleRate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build(),
                )
                .setBufferSizeInBytes(
                    maxOf(
                        AudioTrack.getMinBufferSize(
                            synth.sampleRate,
                            AudioFormat.CHANNEL_OUT_MONO,
                            AudioFormat.ENCODING_PCM_16BIT,
                        ),
                        32 * 1024,
                    ),
                )
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()

            current = track
            track.play()
            var framesWritten = 0L
            synth.render("$prefix $body", base, settings.rate) { samples ->
                if (current === track) {
                    val n = track.write(samples, 0, samples.size)
                    if (n > 0) framesWritten += n
                }
            }
            // The track still holds up to a buffer's worth of audio here, and
            // release() discards it: that cut the end of each utterance off
            // (issue #2). Wait for the playback head to reach the last frame
            // written, then stop. Playback.stop() from another thread ends the
            // wait; so does a head that stops moving (device gone).
            // A streaming track does not start until its buffer is full, so a
            // short utterance would sit unplayed: push one buffer of silence
            // behind the speech so every written frame of it gets played.
            if (current === track) {
                val pad = ShortArray(track.bufferSizeInFrames.coerceAtLeast(1))
                track.write(pad, 0, pad.size)
            }
            var lastHead = -1L
            var stalledMs = 0
            while (current === track && stalledMs < 1000) {
                val head = track.playbackHeadPosition.toLong() and 0xFFFFFFFFL
                if (head >= framesWritten) break
                if (head == lastHead) stalledMs += 20 else stalledMs = 0
                lastHead = head
                Thread.sleep(20)
            }
            if (current === track) {
                track.stop()
                current = null
            }
            track.release()
        }
        return true
    }

    fun stop() {
        val track = current ?: return
        current = null
        runCatching {
            track.pause()
            track.flush()
        }
    }
}
