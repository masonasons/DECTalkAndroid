package me.brynify.dectalk.app

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.AdapterView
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
import me.brynify.dectalk.DECtalkVoiceSelection

class MainActivity : Activity() {

    private lateinit var store: DECtalkSettingsStore
    private lateinit var textInput: EditText
    private lateinit var voiceSpinner: Spinner
    private lateinit var rateSeek: SeekBar
    private lateinit var rateLabel: TextView

    /** The picker's entries: nine built-ins, then custom voices by name. */
    private var selections: List<DECtalkVoiceSelection> = emptyList()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        store = DECtalkSettingsStore.shared(this)

        textInput = findViewById(R.id.text_input)
        voiceSpinner = findViewById(R.id.voice_spinner)
        rateSeek = findViewById(R.id.rate_seek)
        rateLabel = findViewById(R.id.rate_label)

        // The rate slider edits the global rate shared with the TTS service.
        rateSeek.max = DECtalkSynthesizer.MAX_RATE - DECtalkSynthesizer.MIN_RATE
        rateSeek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(bar: SeekBar?, progress: Int, fromUser: Boolean) {
                updateRateLabel()
                if (fromUser) store.update { it.copy(rate = selectedRate) }
            }
            override fun onStartTrackingTouch(bar: SeekBar?) {}
            override fun onStopTrackingTouch(bar: SeekBar?) {}
        })

        // The voice picked here is also the system voice (TalkBack and other
        // apps), so save it as soon as it is chosen, not only on Speak.
        voiceSpinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                saveVoice(selectedVoice)
            }
            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }

        findViewById<Button>(R.id.speak_button).setOnClickListener { speak() }
        findViewById<Button>(R.id.stop_button).setOnClickListener { Playback.stop() }
        findViewById<Button>(R.id.voice_settings_button).setOnClickListener {
            startActivity(Intent(this, SettingsActivity::class.java))
        }
        findViewById<Button>(R.id.voice_manager_button).setOnClickListener {
            startActivity(Intent(this, VoiceManagerActivity::class.java))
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
        // Pick up rate changes and new/renamed custom voices.
        rateSeek.progress = store.settings.rate - DECtalkSynthesizer.MIN_RATE
        updateRateLabel()
        rebuildVoicePicker()
    }

    private fun rebuildVoicePicker() {
        val customs = store.settings.sortedCustomVoices
        selections = Speaker.entries.map { DECtalkVoiceSelection.BuiltIn(it) } +
            customs.map { DECtalkVoiceSelection.Custom(it.name) }
        val labels = Speaker.entries.map { it.displayName } + customs.map { it.name }
        voiceSpinner.adapter = ArrayAdapter(
            this,
            android.R.layout.simple_spinner_dropdown_item,
            labels,
        )

        val saved = getSharedPreferences(DECtalkTtsService.PREFS, MODE_PRIVATE)
            .getString(DECtalkTtsService.PREF_VOICE, null)
        val index = selections.indexOfFirst { keyFor(it) == saved }
        voiceSpinner.setSelection(if (index >= 0) index else 0)
    }

    private val selectedRate: Int
        get() = rateSeek.progress + DECtalkSynthesizer.MIN_RATE

    private val selectedVoice: DECtalkVoiceSelection
        get() = selections.getOrElse(voiceSpinner.selectedItemPosition) {
            DECtalkVoiceSelection.BuiltIn(Speaker.PAUL)
        }

    private fun keyFor(selection: DECtalkVoiceSelection): String =
        DECtalkTtsService.prefKey(selection)

    private fun saveVoice(selection: DECtalkVoiceSelection) {
        getSharedPreferences(DECtalkTtsService.PREFS, MODE_PRIVATE).edit()
            .putString(DECtalkTtsService.PREF_VOICE, keyFor(selection))
            .apply()
    }

    private fun updateRateLabel() {
        rateLabel.text = getString(R.string.rate_label, selectedRate)
    }

    private fun speak() {
        val text = textInput.text.toString().ifBlank { getString(R.string.sample_text) }
        val voice = selectedVoice

        saveVoice(voice)

        if (!Playback.speak(this, text, voice)) {
            Toast.makeText(this, R.string.engine_failed, Toast.LENGTH_LONG).show()
        }
    }

    override fun onDestroy() {
        Playback.stop()
        super.onDestroy()
    }
}
