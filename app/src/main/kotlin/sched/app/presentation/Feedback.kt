package sched.app.presentation

import sched.core.Outcome

/** What the one message pill can offer as its single button. */
sealed interface FeedbackAction {
    data class Undo(val applied: Outcome.Applied) : FeedbackAction
    data class Fix(val fix: SetupFix) : FeedbackAction
    /** A form that was closed with changes in it: this puts the same form back, with the same changes. */
    data class Restore(val panel: Panel, val draft: EventDraft) : FeedbackAction
}

/**
 * The short message the app and the capture bar both show: a line of text and at most one button. Nothing to
 * dismiss by hand; it goes away on its own, longer when it carries a button because that is the part to read and use.
 */
data class Feedback(val text: String, val action: FeedbackAction? = null) {
    val actionLabel: String? get() = when (action) { is FeedbackAction.Undo -> Texts.UNDO; is FeedbackAction.Fix -> Texts.SET_UP; is FeedbackAction.Restore -> Texts.RESTORE; null -> null }
    val lastsMs: Long get() = if (action != null) WITH_ACTION_MS else PLAIN_MS

    companion object {
        const val PLAIN_MS = 6000L
        const val WITH_ACTION_MS = 10000L
        fun undoable(applied: Outcome.Applied) = Feedback(Texts.say(applied.summary), FeedbackAction.Undo(applied))
        fun discarded(panel: Panel, draft: EventDraft) = Feedback(Texts.DISCARDED, FeedbackAction.Restore(panel, draft))
        fun fix(text: String, fix: SetupFix?) = Feedback(text, fix?.let { FeedbackAction.Fix(it) })
    }
}
