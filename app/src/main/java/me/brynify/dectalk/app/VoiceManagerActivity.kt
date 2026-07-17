package me.brynify.dectalk.app

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import me.brynify.dectalk.DECtalkCustomVoice
import me.brynify.dectalk.DECtalkSettingsStore

/**
 * Design custom DECtalk voices and exchange them as `.dtv` files — the
 * Android equivalent of the DECtalk NVDA add-on's Voice Manager (and the
 * Apple app's). A custom voice is a base built-in plus a value for every one
 * of the 28 `[:dv]` parameters; saved voices appear in the app's voice picker
 * and as system TTS voices next to the built-ins.
 */
class VoiceManagerActivity : Activity() {

    private lateinit var store: DECtalkSettingsStore
    private lateinit var listSection: LinearLayout
    private var pendingExportName: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        title = getString(R.string.voice_manager_title)
        store = DECtalkSettingsStore.shared(this)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val pad = dp(16)
            setPadding(pad, pad, pad, pad)
        }

        root.addView(Button(this).apply {
            text = getString(R.string.new_voice)
            setOnClickListener {
                startActivity(Intent(this@VoiceManagerActivity, VoiceEditorActivity::class.java))
            }
        })
        root.addView(Button(this).apply {
            text = getString(R.string.import_dtv)
            setOnClickListener { pickImport() }
        })

        root.addView(header(getString(R.string.my_voices)))
        listSection = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(listSection)

        setContentView(ScrollView(this).apply { addView(root) })
    }

    override fun onResume() {
        super.onResume()
        rebuildList()
    }

    private fun rebuildList() {
        listSection.removeAllViews()
        val voices = store.settings.sortedCustomVoices
        if (voices.isEmpty()) {
            listSection.addView(TextView(this).apply {
                text = getString(R.string.no_custom_voices)
                setPadding(0, dp(8), 0, dp(8))
            })
            return
        }
        for (voice in voices) {
            listSection.addView(row(voice))
        }
    }

    /** One voice: an edit button carrying the name, plus Export and Delete. */
    private fun row(voice: DECtalkCustomVoice): LinearLayout =
        LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(
                Button(context).apply {
                    text = voice.name
                    contentDescription = getString(R.string.edit_voice_desc, voice.name)
                    setOnClickListener {
                        startActivity(
                            Intent(context, VoiceEditorActivity::class.java)
                                .putExtra(VoiceEditorActivity.EXTRA_VOICE_NAME, voice.name),
                        )
                    }
                },
                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f),
            )
            addView(Button(context).apply {
                text = getString(R.string.export_voice)
                contentDescription = getString(R.string.export_voice_desc, voice.name)
                setOnClickListener { pickExport(voice.name) }
            })
            addView(Button(context).apply {
                text = getString(R.string.delete_voice)
                contentDescription = getString(R.string.delete_voice_desc, voice.name)
                setOnClickListener { confirmDelete(voice.name) }
            })
        }

    private fun confirmDelete(name: String) {
        AlertDialog.Builder(this)
            .setMessage(getString(R.string.delete_voice_confirm, name))
            .setPositiveButton(android.R.string.ok) { _, _ ->
                store.deleteVoice(name)
                rebuildList()
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    // MARK: - .dtv import / export (Storage Access Framework)

    private fun pickImport() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
            putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
        }
        startActivityForResult(intent, REQUEST_IMPORT)
    }

    private fun pickExport(name: String) {
        pendingExportName = name
        val intent = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "application/octet-stream"
            putExtra(Intent.EXTRA_TITLE, "$name.${DECtalkCustomVoice.DTV_EXTENSION}")
        }
        startActivityForResult(intent, REQUEST_EXPORT)
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (resultCode != RESULT_OK || data == null) return
        when (requestCode) {
            REQUEST_IMPORT -> handleImport(data)
            REQUEST_EXPORT -> handleExport(data)
        }
    }

    private fun handleImport(data: Intent) {
        val uris = buildList {
            data.clipData?.let { clip -> for (i in 0 until clip.itemCount) add(clip.getItemAt(i).uri) }
            data.data?.let { add(it) }
        }.distinct()
        var imported = 0
        for (uri in uris) {
            runCatching {
                val text = contentResolver.openInputStream(uri)!!
                    .use { it.readBytes().toString(Charsets.UTF_8) }
                store.importVoice(text)
                imported++
            }.onFailure { e ->
                Toast.makeText(
                    this,
                    getString(R.string.import_failed, e.message ?: e.javaClass.simpleName),
                    Toast.LENGTH_LONG,
                ).show()
            }
        }
        if (imported > 0) {
            Toast.makeText(
                this,
                resources.getQuantityString(R.plurals.imported_voices, imported, imported),
                Toast.LENGTH_SHORT,
            ).show()
            rebuildList()
        }
    }

    private fun handleExport(data: Intent) {
        val name = pendingExportName ?: return
        pendingExportName = null
        val voice = store.settings.customVoices[name] ?: return
        runCatching {
            contentResolver.openOutputStream(data.data!!)!!
                .use { it.write(voice.toDtv().toByteArray(Charsets.UTF_8)) }
        }.onFailure { e ->
            Toast.makeText(
                this,
                getString(R.string.export_failed, e.message ?: e.javaClass.simpleName),
                Toast.LENGTH_LONG,
            ).show()
        }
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

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    companion object {
        private const val REQUEST_IMPORT = 1
        private const val REQUEST_EXPORT = 2
    }
}
