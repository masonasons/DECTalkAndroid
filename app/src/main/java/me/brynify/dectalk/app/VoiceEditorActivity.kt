package me.brynify.dectalk.app

import android.app.Activity
import android.os.Build
import android.os.Bundle
import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import me.brynify.dectalk.DECtalkCustomVoice
import me.brynify.dectalk.DECtalkParameter
import me.brynify.dectalk.DECtalkSettingsStore
import me.brynify.dectalk.DECtalkSynthesizer.Speaker
import me.brynify.dectalk.builtInParams

/**
 * Design one custom voice: name, base voice, and a slider per `[:dv]`
 * parameter, grouped by category, with a Test button. Launched from the Voice
 * Manager (no [EXTRA_VOICE_NAME] = new voice).
 */
class VoiceEditorActivity : Activity() {

    private lateinit var store: DECtalkSettingsStore
    private lateinit var nameInput: EditText
    private lateinit var baseSpinner: Spinner
    private lateinit var paramSection: LinearLayout

    private var originalName: String? = null
    private var base: Speaker = Speaker.PAUL
    private val params = mutableMapOf<String, Int>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = DECtalkSettingsStore.shared(this)

        originalName = intent.getStringExtra(EXTRA_VOICE_NAME)
        val existing = originalName?.let { store.settings.customVoices[it] }
        title = getString(if (existing == null) R.string.new_voice_title else R.string.edit_voice_title)

        base = existing?.base ?: Speaker.PAUL
        params.putAll(existing?.params ?: base.builtInParams)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val pad = dp(16)
            setPadding(pad, pad, pad, pad)
        }

        root.addView(TextView(this).apply { text = getString(R.string.voice_name_label) })
        nameInput = EditText(this).apply {
            setText(existing?.name ?: store.uniqueName(getString(R.string.default_voice_name)))
            contentDescription = getString(R.string.voice_name_label)
        }
        root.addView(nameInput)

        root.addView(TextView(this).apply {
            text = getString(R.string.based_on)
            setPadding(0, dp(12), 0, 0)
        })
        baseSpinner = Spinner(this).apply {
            adapter = ArrayAdapter(
                this@VoiceEditorActivity,
                android.R.layout.simple_spinner_dropdown_item,
                Speaker.entries.map { it.displayName },
            )
            contentDescription = getString(R.string.based_on)
            setSelection(base.ordinal)
            onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                override fun onItemSelected(p: AdapterView<*>?, v: View?, pos: Int, id: Long) {
                    val newBase = Speaker.entries[pos]
                    if (newBase == base) return
                    // Picking a base is a clean starting point: reset every
                    // parameter to that voice's built-in defaults (matches the
                    // add-on's editor).
                    base = newBase
                    params.clear()
                    params.putAll(newBase.builtInParams)
                    rebuildParams()
                }
                override fun onNothingSelected(p: AdapterView<*>?) {}
            }
        }
        root.addView(baseSpinner)

        paramSection = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(paramSection)
        rebuildParams()

        root.addView(Button(this).apply {
            text = getString(R.string.test_voice)
            setOnClickListener {
                if (!Playback.preview(this@VoiceEditorActivity, currentVoice(), getString(R.string.sample_text))) {
                    Toast.makeText(context, R.string.engine_failed, Toast.LENGTH_LONG).show()
                }
            }
        })
        root.addView(Button(this).apply {
            text = getString(R.string.save_voice)
            setOnClickListener { save() }
        })

        setContentView(ScrollView(this).apply { addView(root) })
    }

    private fun currentVoice(): DECtalkCustomVoice =
        DECtalkCustomVoice(nameInput.text.toString().trim(), base, params.toMap(), clean = true)

    private fun save() {
        val voice = currentVoice()
        if (voice.name.isEmpty()) {
            Toast.makeText(this, R.string.voice_name_required, Toast.LENGTH_SHORT).show()
            return
        }
        val original = originalName
        if (original == null) store.saveVoice(voice) else store.renameVoice(original, voice)
        finish()
    }

    private fun rebuildParams() {
        paramSection.removeAllViews()
        for (category in DECtalkParameter.Category.entries) {
            paramSection.addView(header(category.displayName))
            for (param in DECtalkParameter.voiceParameters(category)) {
                addParamRow(param)
            }
        }
    }

    /** One row: label with live value + slider over the parameter's range. */
    private fun addParamRow(param: DECtalkParameter) {
        val label = TextView(this)
        val seek = SeekBar(this).apply {
            max = param.range.last - param.range.first
            contentDescription = param.name
        }

        fun show(value: Int) {
            val base = if (param.unit.isEmpty()) param.name else "${param.name} (${param.unit})"
            label.text = "$base: $value"
            if (Build.VERSION.SDK_INT >= 30) {
                seek.stateDescription = "$value ${param.unit}".trim()
            }
        }

        val current = param.clamp(params[param.code] ?: param.neutral)
        seek.progress = current - param.range.first
        show(current)
        seek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(bar: SeekBar?, progress: Int, fromUser: Boolean) {
                if (!fromUser) return
                val value = progress + param.range.first
                params[param.code] = value
                show(value)
            }
            override fun onStartTrackingTouch(bar: SeekBar?) {}
            override fun onStopTrackingTouch(bar: SeekBar?) {}
        })

        label.setPadding(0, dp(8), 0, 0)
        paramSection.addView(label)
        paramSection.addView(seek)
    }

    override fun onDestroy() {
        Playback.stop()
        super.onDestroy()
    }

    private fun header(text: String): TextView =
        TextView(this).apply {
            this.text = text
            textSize = 16f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            setPadding(0, dp(16), 0, dp(4))
            if (Build.VERSION.SDK_INT >= 28) isAccessibilityHeading = true
        }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    companion object {
        const val EXTRA_VOICE_NAME = "voice_name"
    }
}
