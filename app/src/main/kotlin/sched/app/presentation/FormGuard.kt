package sched.app.presentation

/**
 * Keeps a form's unsaved changes from vanishing without a trace. The form says what it holds as it changes; when the
 * sheet goes away any way except the buttons (back, dragging the handle, tapping another block), the changes are
 * thrown away and the message offers to bring them back. Pure: no Android here.
 */
class FormGuard {
    private var dirty: EventDraft? = null
    private var restored: EventDraft? = null

    /** The form holds this draft now; null when it holds nothing the person changed. */
    fun changed(draft: EventDraft?) { dirty = draft }

    /** The form ended by its own button (saved, cancelled, marked done): nothing to keep. */
    fun settled() { dirty = null }

    /** The panel is about to change. If a form with changes is leaving, returns the message that offers it back. */
    fun leaving(from: Panel, to: Panel): Feedback? {
        restored = null
        val draft = dirty
        if (draft == null || !from.isForm || from == to) return null
        dirty = null
        return Feedback.discarded(from, draft)
    }

    /** "Restore" was pressed: the form comes back holding the draft. */
    fun restore(action: FeedbackAction.Restore): Panel { restored = action.draft; dirty = action.draft; return action.panel }

    /** What the form held when it was last changed, for a form that is drawn again (a rotation) and must not start over. */
    fun held(): EventDraft? = dirty

    /** The reopened form asks once for what it should start with. */
    fun takeRestored(): EventDraft? = restored.also { restored = null }
}
