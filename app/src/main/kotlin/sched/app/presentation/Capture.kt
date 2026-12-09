package sched.app.presentation

import sched.core.Clock
import sched.core.Outcome

/** What the capture bar shows. One bar, these few states, nothing else. */
sealed interface CaptureState {
    /** The mic is open. `prompt` is a question being answered ("What time?"); empty `heard` means nothing yet. */
    data class Listening(val heard: String = "", val prompt: String? = null) : CaptureState
    /** Saved by itself. Undo is one tap; the bar goes away on its own. */
    data class Saved(val line: String, val undo: Outcome.Applied?) : CaptureState
    /** A plain answer ("Dentist at 15:00") or notice. Goes away on its own. */
    data class Said(val text: String) : CaptureState
    /** The keyboard instead of the voice. `note` says why when voice was not possible. */
    data class Typing(val note: String? = null) : CaptureState
    data object Closed : CaptureState
}

/** Runs a job off the main thread and delivers its result back on it (the database must not be touched on the main thread). */
interface Worker { fun <T> run(job: () -> T, done: (T) -> Unit) }

/** One-shot timer so the session can be checked without waiting. Returns a function that cancels it. */
fun interface Timer { fun after(ms: Long, block: () -> Unit): () -> Unit }

/**
 * Capture from the widget: listen for one sentence (hands-free, the only place the app does that), save it
 * when the recognizer hears the pause, show what was saved, close. No Android here; the overlay screen
 * only draws [CaptureState] and forwards taps.
 *
 * Questions are asked only when something is truly missing or clashes (the core decides). The answer is
 * listened for once more in the same bar, at most [MAX_QUESTIONS] times, so it can never loop.
 */
class CaptureSession(
    private val speech: SpeechInput,
    private val assistant: Assistant,
    private val clock: Clock,
    private val timer: Timer,
    private val worker: Worker,
    private val speak: (String) -> Unit,
    private val onState: (CaptureState) -> Unit,
) {
    private var context: Panel = Panel.None
    private var questions = 0
    private var cancelTimer: (() -> Unit)? = null
    private var closed = false
    var state: CaptureState = CaptureState.Listening()
        private set

    fun start() = listen(null)

    /** The keyboard button. */
    fun openKeyboard() { speech.stop(); emit(CaptureState.Typing()) }

    /** Typed text goes through exactly the same path as spoken text. */
    fun submitTyped(text: String) { speech.stop(); submit(text) }

    fun undo() {
        val u = (state as? CaptureState.Saved)?.undo ?: return close()
        worker.run({ assistant.undo(u) }) { close() }
    }

    /** Tap outside the bar. Nothing is saved that was not already saved. */
    fun cancel() { speech.stop(); close() }

    private fun listen(prompt: String?) {
        emit(CaptureState.Listening("", prompt))
        if (!speech.available()) { emit(CaptureState.Typing(Texts.VOICE_UNAVAILABLE)); return }
        speech.start { e ->
            when (e) {
                SpeechEvent.Started -> {}
                is SpeechEvent.Partial -> emit(CaptureState.Listening(e.text, prompt))
                is SpeechEvent.Final -> submit(e.text)
                // Silence is not an error. Only if a question was left unanswered do we say that nothing was saved.
                SpeechEvent.NoSpeech -> if (questions > 0) say(Texts.CAPTURE_DROPPED) else close()
                SpeechEvent.Failed -> emit(CaptureState.Typing(Texts.VOICE_FAILED))
            }
        }
    }

    private fun submit(text: String) {
        if (closed) return
        val ctx = context
        worker.run({ assistant.submit(text, ctx) }) { p -> if (p == null) close() else if (!closed) show(p) }
    }

    private fun show(p: Presentation) {
        when {
            p.undo != null -> {
                context = Panel.None
                emit(CaptureState.Saved(SavedLine.of(p.undo, clock.now()), p.undo)); after(SAVED_MS)
            }
            p.panel is Panel.Ask || p.panel is Panel.Propose ->
                if (++questions > MAX_QUESTIONS) say(Texts.CAPTURE_DROPPED)
                else { context = p.panel; listen(p.say) }
            p.feedback != null -> say(p.feedback.text, aloud = p.say != null)
            p.panel is Panel.None -> close()
            else -> say(p.say ?: Texts.CAPTURE_DROPPED, aloud = p.say != null)
        }
    }

    private fun say(text: String, aloud: Boolean = false) {
        context = Panel.None
        emit(CaptureState.Said(text)); if (aloud) speak(text); after(SAID_MS)
    }

    private fun after(ms: Long) { cancelTimer?.invoke(); cancelTimer = timer.after(ms) { close() } }

    private fun close() { cancelTimer?.invoke(); if (!closed) assistant.forget(); emit(CaptureState.Closed) }

    private fun emit(s: CaptureState) {
        if (closed) return
        if (s is CaptureState.Closed) closed = true
        state = s; onState(s)
    }

    companion object {
        const val MAX_QUESTIONS = 2
        const val SAVED_MS = 4_000L
        const val SAID_MS = 6_000L
    }
}
