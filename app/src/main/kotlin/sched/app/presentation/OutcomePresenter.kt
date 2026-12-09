package sched.app.presentation

import sched.app.logic.StatusLine
import sched.core.*

/** Turns what the core decided into what the screen shows and says. One place, no Android, unit-checked. */
object OutcomePresenter {
    /** A short answer or problem: shown as the message pill, spoken as it reads. */
    private fun note(text: String) = Presentation(Panel.None, say = text, feedback = Feedback(text))

    fun present(out: Outcome): Presentation = when (out) {
        is Outcome.NeedInfo -> Presentation(Panel.Ask(out), say = Texts.question(out.slot))
        is Outcome.Proposed -> Presentation(
            Panel.Propose(out.proposal),
            say = (listOf(Texts.say(out.proposal.summary)) + out.proposal.warnings.map(Texts::say) + Texts.YES_NO_HINT).joinToString(". "),
        )
        is Outcome.Applied -> Presentation.saved(out, say = Texts.say(out.summary))
        is Outcome.Agenda -> {
            val rows = out.entries.filter { !it.done }.map { InfoRow(Fmt.time(it.range.start), it.item.title) }
            if (rows.isEmpty()) note(Texts.NOTHING_PLANNED)
            else Presentation(Panel.Info(Texts.SCHEDULE, rows), say = rows.take(4).joinToString(". ") { "${it.time} ${it.text}" })
        }
        is Outcome.Pending ->
            if (out.tasks.isEmpty()) note(Texts.NO_TASKS)
            else Presentation(Panel.Info(Texts.TASKS, out.tasks.map { InfoRow(null, it.title) }), say = out.tasks.take(4).joinToString(". ") { it.title })
        is Outcome.Next -> {
            val line = Texts.spokenNext(StatusLine.of(out.now, out.entries), out.now)
            note(line)
        }
        is Outcome.Ambiguous -> Presentation(Panel.Choose(out), say = Texts.WHICH_ONE)
        is Outcome.NotFound -> note(Texts.notFound(out.target))
        is Outcome.NoSlot -> Presentation(Panel.NoSlot(Texts.say(out.reason), out.canExtend), say = Texts.say(out.reason))
        is Outcome.Invalid -> note(Texts.say(out.message))
        is Outcome.Unrecognized -> Presentation(Panel.None, say = Texts.NOT_UNDERSTOOD_SPOKEN, feedback = Feedback(Texts.NOT_UNDERSTOOD))
    }
}

/** The line the capture overlay shows after it saved something. */
object SavedLine {
    fun of(out: Outcome.Applied, now: java.time.LocalDateTime): String {
        val created = out.changes.firstOrNull { it.before == null }?.after ?: return Texts.say(out.summary)
        return Texts.saved(created.title, created.start?.let { Texts.at(it, now) })
    }
}
