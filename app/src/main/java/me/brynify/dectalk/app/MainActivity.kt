package me.brynify.dectalk.app

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.SeekBar
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import me.brynify.dectalk.DECtalkSettingsStore
import me.brynify.dectalk.DECtalkSynthesizer
import me.brynify.dectalk.DECtalkSynthesizer.Speaker

class MainActivity : Activity() {

    private lateinit var store: DECtalkSettingsStore
    private lateinit var textInput: EditText
    private lateinit var voiceSpinner: Spinner
    private lateinit var rateSeek: SeekBar
    private lateinit var rateLabel: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        store = DECtalkSettingsStore.shared(this)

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

        // The rate slider edits the global rate shared with the TTS service.
        rateSeek.max = DECtalkSynthesizer.MAX_RATE - DECtalkSynthesizer.MIN_RATE
        rateSeek.progress = store.settings.rate - DECtalkSynthesizer.MIN_RATE
        rateSeek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(bar: SeekBar?, progress: Int, fromUser: Boolean) {
                updateRateLabel()
                if (fromUser) store.update { it.copy(rate = selectedRate) }
            }
            override fun onStartTrackingTouch(bar: SeekBar?) {}
            override fun onStopTrackingTouch(bar: SeekBar?) {}
        })
        updateRateLabel()

        findViewById<Button>(R.id.speak_button).setOnClickListener { speak() }
        findViewById<Button>(R.id.stop_button).setOnClickListener { Playback.stop() }
        findViewById<Button>(R.id.voice_settings_button).setOnClickListener {
            startActivity(Intent(this, SettingsActivity::class.java))
        }
        findViewById<Button>(R.id.tts_settings_button).setOnClickListener {
            runCatching { startActivity(Intent("com.android.settings.TTS_SETTINGS")) }
                .onFailure {
                    Toast.makeText(this, R.string.tts_settings_missing, Toast.LENGTH_SHORT).show()
                }
        }
    }

    override fun onResume() {
        super.onResume()
        // Pick up rate changes made in SettingsActivity.
        rateSeek.progress = store.settings.rate - DECtalkSynthesizer.MIN_RATE
        updateRateLabel()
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

        getSharedPreferences("dectalk", MODE_PRIVATE).edit()
            .putInt("speaker", speaker.ordinal)
            .apply()

        if (!Playback.speak(this, text, speaker)) {
            Toast.makeText(this, R.string.engine_failed, Toast.LENGTH_LONG).show()
        }
    }

    override fun onDestroy() {
        Playback.stop()
        super.onDestroy()
    }
}
