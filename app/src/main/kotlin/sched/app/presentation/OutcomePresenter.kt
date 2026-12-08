package sched.app.presentation

import sched.app.logic.StatusLine
import sched.core.*

/** Turns what the core decided into what the screen shows and says. One place, no Android, unit-checked. */
object OutcomePresenter {
    fun present(out: Outcome): Presentation = when (out) {
        is Outcome.NeedInfo -> Presentation(Panel.Ask(out), say = out.question)
        is Outcome.Proposed -> Presentation(
            Panel.Propose(out.proposal),
            say = (listOf(out.proposal.summary) + out.proposal.warnings + Texts.YES_NO_HINT).joinToString(". "),
        )
        is Outcome.Applied -> Presentation(Panel.None, say = out.summary, undo = out)
        is Outcome.Agenda -> {
            val rows = out.entries.filter { !it.done }.map { InfoRow(Fmt.time(it.range.start), it.item.title) }
            if (rows.isEmpty()) Presentation(Panel.Notice(Texts.NOTHING_PLANNED), say = Texts.NOTHING_PLANNED)
            else Presentation(Panel.Info(Texts.SCHEDULE, rows), say = rows.take(4).joinToString(". ") { "${it.time} ${it.text}" })
        }
        is Outcome.Pending ->
            if (out.tasks.isEmpty()) Presentation(Panel.Notice(Texts.NO_TASKS), say = Texts.NO_TASKS)
            else Presentation(Panel.Info(Texts.TASKS, out.tasks.map { InfoRow(null, it.title) }), say = out.tasks.take(4).joinToString(". ") { it.title })
        is Outcome.Next -> {
            val line = Texts.spokenNext(StatusLine.of(out.now, out.entries), out.now)
            Presentation(Panel.Notice(line), say = line)
        }
        is Outcome.Ambiguous -> Presentation(Panel.Choose(out), say = Texts.WHICH_ONE)
        is Outcome.NotFound -> Presentation(Panel.Notice(Texts.notFound(out.target)), say = Texts.notFound(out.target))
        is Outcome.NoSlot -> Presentation(Panel.NoSlot(out.reason, out.canExtend), say = out.reason)
        is Outcome.Invalid -> Presentation(Panel.Notice(out.message), say = out.message)
        is Outcome.Unrecognized -> Presentation(Panel.Notice(Texts.NOT_UNDERSTOOD), say = Texts.NOT_UNDERSTOOD_SPOKEN)
    }
}

/** The line the capture overlay shows after it saved something. */
object SavedLine {
    fun of(out: Outcome.Applied, now: java.time.LocalDateTime): String {
        val created = out.changes.firstOrNull { it.before == null }?.after ?: return out.summary
        return Texts.saved(created.title, created.start?.let { Texts.at(it, now) })
    }
}
