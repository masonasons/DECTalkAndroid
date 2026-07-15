package me.brynify.dectalk.app

import android.app.Activity
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Bundle
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.SeekBar
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import me.brynify.dectalk.DECtalkSynthesizer
import me.brynify.dectalk.DECtalkSynthesizer.Speaker
import kotlin.concurrent.thread

class MainActivity : Activity() {

    private lateinit var textInput: EditText
    private lateinit var voiceSpinner: Spinner
    private lateinit var rateSeek: SeekBar
    private lateinit var rateLabel: TextView

    @Volatile
    private var playing: AudioTrack? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        textInput = findViewById(R.id.text_input)
        voiceSpinner = findViewById(R.id.voice_spinner)
        rateSeek = findViewById(R.id.rate_seek)
        rateLabel = findViewById(R.id.rate_label)

        voiceSpinner.adapter = ArrayAdapter(
            this,
            android.R.layout.simple_spinner_dropdown_item,
            Speaker.entries.map { it.displayName },
        )

        val prefs = getSharedPreferences("dectalk", MODE_PRIVATE)
        voiceSpinner.setSelection(prefs.getInt("speaker", 0).coerceIn(0, Speaker.entries.size - 1))

        rateSeek.max = DECtalkSynthesizer.MAX_RATE - DECtalkSynthesizer.MIN_RATE
        rateSeek.progress =
            prefs.getInt("rate", DECtalkSynthesizer.DEFAULT_RATE) - DECtalkSynthesizer.MIN_RATE
        rateSeek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(bar: SeekBar?, progress: Int, fromUser: Boolean) {
                updateRateLabel()
            }
            override fun onStartTrackingTouch(bar: SeekBar?) {}
            override fun onStopTrackingTouch(bar: SeekBar?) {}
        })
        updateRateLabel()

        findViewById<Button>(R.id.speak_button).setOnClickListener { speak() }
        findViewById<Button>(R.id.stop_button).setOnClickListener { stopPlayback() }
        findViewById<Button>(R.id.tts_settings_button).setOnClickListener {
            runCatching { startActivity(Intent("com.android.settings.TTS_SETTINGS")) }
                .onFailure {
                    Toast.makeText(this, R.string.tts_settings_missing, Toast.LENGTH_SHORT).show()
                }
        }
    }

    private val selectedRate: Int
        get() = rateSeek.progress + DECtalkSynthesizer.MIN_RATE

    private val selectedSpeaker: Speaker
        get() = Speaker.entries[voiceSpinner.selectedItemPosition]

    private fun updateRateLabel() {
        rateLabel.text = getString(R.string.rate_label, selectedRate)
    }

    private fun speak() {
        val text = textInput.text.toString().ifBlank { getString(R.string.sample_text) }
        val speaker = selectedSpeaker
        val rate = selectedRate

        getSharedPreferences("dectalk", MODE_PRIVATE).edit()
            .putInt("speaker", speaker.ordinal)
            .putInt("rate", rate)
            .apply()

        stopPlayback()
        thread(name = "dectalk-speak") {
            val synth = EngineHolder.get(this)
            if (synth == null) {
                runOnUiThread {
                    Toast.makeText(this, R.string.engine_failed, Toast.LENGTH_LONG).show()
                }
                return@thread
            }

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

            playing = track
            track.play()
            synth.render(text, speaker, rate) { samples ->
                if (playing === track) {
                    track.write(samples, 0, samples.size)
                }
            }
            if (playing === track) {
                track.stop()
                playing = null
            }
            track.release()
        }
    }

    private fun stopPlayback() {
        val track = playing ?: return
        playing = null
        runCatching {
            track.pause()
            track.flush()
        }
    }

    override fun onDestroy() {
        stopPlayback()
        super.onDestroy()
    }
}
