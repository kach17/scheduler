package sched.app.presentation

import sched.core.Item
import sched.core.Occurrence
import sched.core.Outcome
import sched.core.Proposal
import java.time.LocalDate
import java.time.LocalDateTime

/** What the single sheet on the Now screen shows. At most one at a time. Pure data: no Android here. */
sealed interface Panel {
    /** Typing and the forms take the whole bottom, so the mic toolbar steps aside. */
    val hidesToolbar: Boolean get() = this is Typing || this is Edit || this is New
    /** The two panels that hold a form the person can change. */
    val isForm: Boolean get() = this is Edit || this is New

    data object None : Panel
    data object Typing : Panel
    data class Ask(val pending: Outcome.NeedInfo) : Panel
    data class Propose(val proposal: Proposal) : Panel
    data class Choose(val ambiguous: Outcome.Ambiguous) : Panel
    data class Info(val title: String, val rows: List<InfoRow>) : Panel
    data class NoSlot(val reason: String, val canExtend: Boolean) : Panel
    data class Edit(val occ: Occurrence) : Panel
    /** The same form, empty, for a slot the person tapped. */
    data class New(val start: LocalDateTime) : Panel
    data class EditMore(val occ: Occurrence) : Panel
    data class Missed(val items: List<Item>) : Panel
    data class MissedOne(val item: Item) : Panel
}

/**
 * What a screen reader announces when the sheet opens: the sentence the sheet is about, so a blind person lands on what the
 * sheet says and not on the schedule behind it.
 */
val Panel.paneTitle: String get() = when (this) {
    Panel.None -> ""
    Panel.Typing -> Texts.TYPE_IT
    is Panel.Ask -> Texts.question(pending.slot)
    is Panel.Propose -> Texts.say(proposal.summary)
    is Panel.Choose -> Texts.WHICH_ONE
    is Panel.Info -> title
    is Panel.NoSlot -> Texts.NO_SLOT_TITLE
    is Panel.Edit -> Texts.EDIT_EVENT
    is Panel.New -> Texts.NEW_EVENT
    is Panel.EditMore -> Texts.MORE_OPTIONS
    is Panel.Missed -> Texts.MISSED_TITLE
    is Panel.MissedOne -> item.title
}

/** A proposal that removes something: its confirm button is the red one, and says what it does. */
val Proposal.destroys: Boolean get() = changes.any { it.after == null }

/** One line of an information sheet: an optional time and the text. */
data class InfoRow(val time: String?, val text: String)

/** The result of one user action: the sheet to show, what to say aloud (only after a spoken command), and the short message. */
data class Presentation(val panel: Panel, val say: String? = null, val feedback: Feedback? = null, val undo: Outcome.Applied? = null) {
    companion object {
        /** Something was changed: the message offers Undo. */
        fun saved(applied: Outcome.Applied, say: String? = null) = Presentation(Panel.None, say, Feedback.undoable(applied), applied)
    }
}

/** Everything the Now screen draws. */
data class UiState(
    /** What time it is, as the app's clock says. Never read from the system here, so a test can set it. */
    val now: LocalDateTime,
    val entries: List<Occurrence> = emptyList(),
    val waiting: Int = 0,
    /** First day on the timeline. Today unless the person jumped to another day. */
    val anchor: LocalDate,
    val panel: Panel = Panel.None,
    /** Which of the app's screens is showing. */
    val screen: Screen = Screen.Now,
    /** The month laid over the timeline. */
    val monthOpen: Boolean = false,
    /** The message pill above the toolbar, if one is showing. */
    val feedback: Feedback? = null,
    /** True only while the mic is held. */
    val listening: Boolean = false,
    /** Words recognised so far while the mic is held. */
    val heard: String = "",
    /** False until the first read of the schedule is in, so "nothing planned" is not shown while it is still loading. */
    val loaded: Boolean = false,
    /** Whether the mic can be used right now (permission and speech service). The mic looks unavailable when it cannot. */
    val voiceReady: Boolean = true,
    /** Whether anything under Setup needs doing: the Settings button carries a small dot. */
    val needsSetup: Boolean = false,
) {
    companion object {
        /** The state before anything has been read: today, at [now], nothing loaded yet. */
        fun at(now: LocalDateTime) = UiState(now = now, anchor = now.toLocalDate())
    }
}
