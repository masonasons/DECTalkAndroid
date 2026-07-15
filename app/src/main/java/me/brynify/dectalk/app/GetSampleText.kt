package me.brynify.dectalk.app

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.speech.tts.TextToSpeech

/** Sample text spoken by the system TTS settings' "play" button. */
class GetSampleText : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val result = Intent().putExtra(
            TextToSpeech.Engine.EXTRA_SAMPLE_TEXT,
            getString(R.string.sample_text),
        )
        setResult(TextToSpeech.LANG_COUNTRY_AVAILABLE, result)
        finish()
    }
}
