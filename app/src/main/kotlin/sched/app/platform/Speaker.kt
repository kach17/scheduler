package sched.app.platform

import android.content.Context
import android.speech.tts.TextToSpeech
import sched.app.presentation.SpeechOutput
import java.util.Locale

/** Spoken replies. Only used after a spoken command, and only with an offline voice; otherwise stays silent. */
class Speaker(context: Context) : SpeechOutput {
    private var tts: TextToSpeech? = null
    private var ready = false

    init {
        tts = TextToSpeech(context.applicationContext) { status ->
            val t = tts ?: return@TextToSpeech
            if (status != TextToSpeech.SUCCESS) return@TextToSpeech
            t.language = Locale.getDefault()
            // Prefer a voice that works without internet. If none exists, the app stays silent.
            val offline = t.voices?.firstOrNull { !it.isNetworkConnectionRequired && it.locale.language == Locale.getDefault().language }
            if (offline != null) t.voice = offline
            ready = offline != null || t.voice?.isNetworkConnectionRequired == false
        }
    }

    override fun speak(text: String): Boolean {
        val t = tts
        if (!ready || t == null) return false
        t.speak(text, TextToSpeech.QUEUE_FLUSH, null, "u")
        return true
    }

    override fun stop() { tts?.stop() }
    override fun shutdown() { tts?.shutdown(); tts = null }
}
