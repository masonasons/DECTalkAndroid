package me.brynify.dectalk.app

import android.app.Activity
import android.app.AlertDialog
import android.os.Build
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.CheckBox
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import me.brynify.dectalk.DECtalkGlobalParameter
import me.brynify.dectalk.DECtalkParameter
import me.brynify.dectalk.DECtalkSettingsStore
import me.brynify.dectalk.DECtalkSynthesizer.Speaker

/**
 * Full DECtalk parameter control: the global settings ([:rate], [:vo set],
 * [:spf], [:pp]/[:cp]) plus the 28 per-voice [:dv] parameters, each
 * individually overridable per speaker. The Android counterpart of the Apple
 * app's SettingsView; also opened by the gear icon next to the DECtalk engine
 * in the system text-to-speech settings.
 *
 * The whole screen is generated from the DECtalkParameter catalog.
 */
class SettingsActivity : Activity() {

    private lateinit var store: DECtalkSettingsStore
    private lateinit var voiceSpinner: Spinner
    private lateinit var voiceSection: LinearLayout

    private val selectedSpeaker: Speaker
        get() = Speaker.entries[voiceSpinner.selectedItemPosition]

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        title = getString(R.string.settings_title)
        store = DECtalkSettingsStore.shared(this)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val pad = dp(16)
            setPadding(pad, pad, pad, pad)
        }

        buildGlobalSection(root)
        buildVoiceHeader(root)
        voiceSection = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(voiceSection)
        rebuildVoiceSection()
        buildFooter(root)

        setContentView(ScrollView(this).apply { addView(root) })
    }

    // MARK: global parameters -------------------------------------------------

    private fun buildGlobalSection(root: LinearLayout) {
        root.addView(header(getString(R.string.global_header)))
        for (param in DECtalkGlobalParameter.all) {
            val label = TextView(this)
            val seek = SeekBar(this).apply {
                max = param.range.last - param.range.first
                contentDescription = param.name
            }

            fun current(): Int = when (param.key) {
                "rate" -> store.settings.rate
                "volume" -> store.settings.volume
                "spf" -> store.settings.spf
                "sentencePause" -> store.settings.sentencePause
                else -> store.settings.commaPause
            }

            fun show(value: Int) {
                label.text = listOf(param.name, value.toString(), param.unit)
                    .filter { it.isNotEmpty() }.joinToString(" ")
                if (Build.VERSION.SDK_INT >= 30) {
                    seek.stateDescription = "$value ${param.unit}".trim()
                }
            }

            seek.progress = current() - param.range.first
            show(current())
            seek.setOnSeekBarChangeListener(onSeek { progress ->
                val value = progress + param.range.first
                show(value)
                store.update {
                    when (param.key) {
                        "rate" -> it.copy(rate = value)
                        "volume" -> it.copy(volume = value)
                        "spf" -> it.copy(spf = value)
                        "sentencePause" -> it.copy(sentencePause = value)
                        else -> it.copy(commaPause = value)
                    }
                }
            })

            root.addView(label, topMargin(8))
            root.addView(seek)
        }

        val splitCheck = CheckBox(this).apply {
            text = getString(R.string.split_multicase)
            isChecked = store.settings.splitMultiCase
            setOnCheckedChangeListener { _, checked ->
                store.update { it.copy(splitMultiCase = checked) }
            }
        }
        root.addView(splitCheck, topMargin(8))
    }

    // MARK: per-voice parameters ----------------------------------------------

    private fun buildVoiceHeader(root: LinearLayout) {
        root.addView(header(getString(R.string.voice_params_header)))
        voiceSpinner = Spinner(this).apply {
            adapter = ArrayAdapter(
                this@SettingsActivity,
                android.R.layout.simple_spinner_dropdown_item,
                Speaker.entries.map { it.displayName },
            )
            contentDescription = getString(R.string.voice_label)
            onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                override fun onItemSelected(p: AdapterView<*>?, v: View?, pos: Int, id: Long) =
                    rebuildVoiceSection()
                override fun onNothingSelected(p: AdapterView<*>?) {}
            }
        }
        root.addView(voiceSpinner, topMargin(8))
    }

    private fun rebuildVoiceSection() {
        voiceSection.removeAllViews()
        val speaker = selectedSpeaker

        for (category in DECtalkParameter.Category.entries) {
            voiceSection.addView(header(category.displayName, small = true))
            for (param in DECtalkParameter.voiceParameters(category)) {
                voiceSection.addView(parameterRow(param, speaker))
            }
        }
    }

    /** One row: checkbox (override on/off) + slider + live value in the label. */
    private fun parameterRow(param: DECtalkParameter, speaker: Speaker): View {
        val row = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val check = CheckBox(this)
        val seek = SeekBar(this).apply {
            max = param.range.last - param.range.first
            contentDescription = param.name
        }

        fun labelFor(value: Int?): String {
            val base = if (param.unit.isEmpty()) param.name else "${param.name} (${param.unit})"
            return if (value == null) getString(R.string.param_auto, base)
            else "$base: $value"
        }

        fun refresh() {
            val value = store.settings.override(param.code, speaker)
            check.text = labelFor(value)
            check.isChecked = value != null
            seek.isEnabled = value != null
            seek.progress = (value ?: param.neutral) - param.range.first
            if (Build.VERSION.SDK_INT >= 30) {
                seek.stateDescription =
                    if (value == null) getString(R.string.param_auto_state)
                    else "$value ${param.unit}".trim()
            }
        }

        check.setOnCheckedChangeListener { _, checked ->
            store.update {
                if (checked) it.withOverride(
                    param.code,
                    it.override(param.code, speaker) ?: param.neutral,
                    speaker,
                )
                else it.withoutOverride(param.code, speaker)
            }
            refresh()
        }
        seek.setOnSeekBarChangeListener(onSeek { progress ->
            if (!seek.isEnabled) return@onSeek
            val value = progress + param.range.first
            store.update { it.withOverride(param.code, value, speaker) }
            check.text = labelFor(value)
            if (Build.VERSION.SDK_INT >= 30) {
                seek.stateDescription = "$value ${param.unit}".trim()
            }
        })

        refresh()
        row.addView(check, topMargin(4))
        row.addView(seek)
        return row
    }

    // MARK: footer --------------------------------------------------------------

    private fun buildFooter(root: LinearLayout) {
        val preview = Button(this).apply {
            text = getString(R.string.preview_voice)
            setOnClickListener {
                val speaker = selectedSpeaker
                if (!Playback.speak(
                        this@SettingsActivity,
                        getString(R.string.preview_text, speaker.displayName),
                        speaker,
                    )
                ) {
                    Toast.makeText(context, R.string.engine_failed, Toast.LENGTH_LONG).show()
                }
            }
        }
        val resetVoice = Button(this).apply {
            text = getString(R.string.reset_voice)
            setOnClickListener {
                store.update { it.withoutOverrides(selectedSpeaker) }
                rebuildVoiceSection()
            }
        }
        val resetAll = Button(this).apply {
            text = getString(R.string.reset_all)
            setOnClickListener {
                AlertDialog.Builder(this@SettingsActivity)
                    .setMessage(R.string.reset_all_confirm)
                    .setPositiveButton(android.R.string.ok) { _, _ -> recreateWithDefaults() }
                    .setNegativeButton(android.R.string.cancel, null)
                    .show()
            }
        }
        root.addView(preview, topMargin(16))
        root.addView(resetVoice, topMargin(4))
        root.addView(resetAll, topMargin(4))
    }

    private fun recreateWithDefaults() {
        store.resetToDefaults()
        recreate()
    }

    override fun onDestroy() {
        Playback.stop()
        super.onDestroy()
    }

    // MARK: helpers ---------------------------------------------------------------

    private fun header(text: String, small: Boolean = false): TextView =
        TextView(this).apply {
            this.text = text
            textSize = if (small) 16f else 20f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            setPadding(0, dp(if (small) 12 else 20), 0, dp(4))
            if (Build.VERSION.SDK_INT >= 28) isAccessibilityHeading = true
        }

    private fun topMargin(dps: Int): LinearLayout.LayoutParams =
        LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT,
        ).apply { topMargin = dp(dps) }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    private fun onSeek(onChange: (Int) -> Unit) = object : SeekBar.OnSeekBarChangeListener {
        override fun onProgressChanged(bar: SeekBar?, progress: Int, fromUser: Boolean) {
            if (fromUser) onChange(progress)
        }
        override fun onStartTrackingTouch(bar: SeekBar?) {}
        override fun onStopTrackingTouch(bar: SeekBar?) {}
    }
}
