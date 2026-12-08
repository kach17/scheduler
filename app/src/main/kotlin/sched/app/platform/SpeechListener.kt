package sched.app.platform

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import sched.app.presentation.SpeechEvent
import sched.app.presentation.SpeechInput
import java.util.Locale

/**
 * On-device speech recognition only. There is no network or cloud fallback: if the phone has no
 * on-device recognizer, [available] is false and the UI says so. Must be used on the main thread.
 * `pauseMs` (capture from the widget only) asks the recognizer to treat that much silence as the end of the sentence.
 * It is a hint the recognizer may ignore; the check is on a real phone.
 */
class SpeechListener(private val context: Context, private val pauseMs: Long? = null) : SpeechInput {
    private var recognizer: SpeechRecognizer? = null

    override fun available(): Boolean = SpeechRecognizer.isOnDeviceRecognitionAvailable(context)

    override fun start(emit: (SpeechEvent) -> Unit) {
        stop()
        if (!available()) { emit(SpeechEvent.Failed); return }
        val r = SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
        recognizer = r
        r.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) = emit(SpeechEvent.Started)
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {}
            override fun onEvent(eventType: Int, params: Bundle?) {}
            override fun onPartialResults(partialResults: Bundle?) {
                partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.let { emit(SpeechEvent.Partial(it)) }
            }
            override fun onResults(results: Bundle?) {
                val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                emit(if (text.isNullOrBlank()) SpeechEvent.NoSpeech else SpeechEvent.Final(text))
            }
            override fun onError(error: Int) {
                emit(when (error) {
                    SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> SpeechEvent.NoSpeech
                    else -> SpeechEvent.Failed
                })
            }
        })
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault().toLanguageTag())
            pauseMs?.let {
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, it)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, it)
            }
        }
        r.startListening(intent)
    }

    override fun finish() { recognizer?.stopListening() }

    override fun stop() {
        recognizer?.let { it.cancel(); it.destroy() }
        recognizer = null
    }
}
