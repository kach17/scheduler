package sched.app.presentation

/** Speech in. Implemented on the phone by the on-device recognizer and by a fake in the checks. */
sealed interface SpeechEvent {
    data object Started : SpeechEvent
    data class Partial(val text: String) : SpeechEvent
    data class Final(val text: String) : SpeechEvent
    /** Nothing was heard, or recognition stopped. Not an error worth showing loudly. */
    data object NoSpeech : SpeechEvent
    data object Failed : SpeechEvent
}

interface SpeechInput {
    fun available(): Boolean
    fun start(emit: (SpeechEvent) -> Unit)
    /** Release of the hold: stop listening and let the final result arrive. */
    fun finish()
    /** Throw the current listening away. */
    fun stop()
}

/** Speech out. Returns false (and does nothing) when no offline voice exists. */
interface SpeechOutput {
    fun speak(text: String): Boolean
    fun stop()
    fun shutdown()
}
