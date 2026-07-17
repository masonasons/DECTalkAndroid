package me.brynify.dectalk.app

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.ViewGroup
import android.widget.Button
import android.widget.CheckBox
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import me.brynify.dectalk.DECtalkGlobalParameter
import me.brynify.dectalk.DECtalkSettingsStore
import me.brynify.dectalk.DECtalkSynthesizer.Speaker
import me.brynify.dectalk.DECtalkVoiceSelection

/**
 * Global DECtalk settings: [:rate], [:vo set], [:spf], [:pp]/[:cp] and the
 * mixed-case splitting toggle. Voice design lives in the Voice Manager
 * (custom voices with all 28 [:dv] parameters). Also opened by the gear icon
 * next to the DECtalk engine in the system text-to-speech settings.
 */
class SettingsActivity : Activity() {

    private lateinit var store: DECtalkSettingsStore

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
        buildFooter(root)

        setContentView(ScrollView(this).apply { addView(root) })
    }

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

    private fun buildFooter(root: LinearLayout) {
        root.addView(header(getString(R.string.voices_header)))
        root.addView(Button(this).apply {
            text = getString(R.string.voice_manager_title)
            setOnClickListener {
                startActivity(Intent(this@SettingsActivity, VoiceManagerActivity::class.java))
            }
        }, topMargin(4))

        root.addView(Button(this).apply {
            text = getString(R.string.preview_voice)
            setOnClickListener {
                if (!Playback.speak(
                        this@SettingsActivity,
                        getString(R.string.preview_text, Speaker.PAUL.displayName),
                        DECtalkVoiceSelection.BuiltIn(Speaker.PAUL),
                    )
                ) {
                    Toast.makeText(context, R.string.engine_failed, Toast.LENGTH_LONG).show()
                }
            }
        }, topMargin(16))
        root.addView(Button(this).apply {
            text = getString(R.string.reset_all)
            setOnClickListener {
                AlertDialog.Builder(this@SettingsActivity)
                    .setMessage(R.string.reset_all_confirm)
                    .setPositiveButton(android.R.string.ok) { _, _ ->
                        store.resetToDefaults()
                        recreate()
                    }
                    .setNegativeButton(android.R.string.cancel, null)
                    .show()
            }
        }, topMargin(4))
    }

    override fun onDestroy() {
        Playback.stop()
        super.onDestroy()
    }

    private fun header(text: String): TextView =
        TextView(this).apply {
            this.text = text
            textSize = 20f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            setPadding(0, dp(20), 0, dp(4))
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
