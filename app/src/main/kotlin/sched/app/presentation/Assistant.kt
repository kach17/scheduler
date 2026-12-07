package sched.app.presentation

import sched.app.logic.VoiceWords
import sched.core.*

/** What the timeline needs: the coming days' items and how many tasks are waiting. */
data class Snapshot(val entries: List<Occurrence>, val waiting: Int)

/**
 * The conversation with the core: typed or spoken text in, a [Presentation] out. It remembers only what a
 * follow-up needs (the item being moved, the last command, how to widen a search). No threads, no Android:
 * the ViewModel runs it off the main thread and applies the result.
 */
class Assistant(
    private val service: ScheduleService,
    private val parser: Parser,
    private val clock: Clock,
    private val horizonDays: Int = HORIZON_DAYS,
) {
    private var editTarget: Item? = null
    private var lastCommand: Command? = null
    private var retryExtended: (() -> Outcome)? = null

    fun snapshot(): Snapshot {
        val now = clock.now()
        val range = TimeRange(now.minusHours(1), now.toLocalDate().plusDays(horizonDays.toLong()).atStartOfDay())
        val agenda = service.handle(Command.Query(QueryScope.SCHEDULE, range)) as? Outcome.Agenda
        val entries = agenda?.entries.orEmpty().filter { !it.done && it.item.status == Status.PENDING }
        return Snapshot(entries, service.missedTasks().size)
    }

    /** `context` is what the sheet shows right now: a waiting proposal takes "yes" and "no", a question takes its answer. */
    fun submit(text: String, context: Panel): Presentation? {
        if (text.isBlank()) return null
        if (context is Panel.Propose) when (VoiceWords.answer(text)) {
            VoiceWords.Answer.YES -> return confirm(context.proposal)
            VoiceWords.Answer.NO -> { forget(); return Presentation(Panel.None) }
            VoiceWords.Answer.OTHER -> {}
        }
        val now = clock.now()
        val cmd = if (context is Panel.Ask) parser.answer(context.pending.command, context.pending.slot, text, now)
                  else { editTarget = null; retryExtended = null; parser.parse(text, now) }
        lastCommand = cmd
        return OutcomePresenter.present(service.handle(cmd, chosen = if (context is Panel.Ask) editTarget else null))
    }

    fun confirm(p: Proposal): Presentation = OutcomePresenter.present(service.commit(p))

    fun pick(a: Outcome.Ambiguous, item: Item): Presentation = OutcomePresenter.present(service.handle(a.command, chosen = item))

    fun extendSearch(): Presentation {
        val retry = retryExtended
        val cmd = lastCommand
        return OutcomePresenter.present(when {
            retry != null -> retry()
            cmd != null -> service.handle(cmd, extended = true)
            else -> Outcome.Invalid(Texts.NOTHING_TO_EXTEND)
        })
    }

    fun markDone(item: Item) = OutcomePresenter.present(service.handle(Command.Complete(item.title), chosen = item))
    fun delete(item: Item) = OutcomePresenter.present(service.handle(Command.Cancel(item.title), chosen = item))
    fun move(item: Item): Presentation { editTarget = item; return OutcomePresenter.present(service.handle(Command.Reschedule(item.title, When()), chosen = item)) }

    fun saveDetails(item: Item, repeat: RepeatChoice, remind: RemindChoice): Presentation =
        Presentation(Panel.None, undo = service.updateDetails(item, repeat.recurrence(item.start), remind.minutes))

    fun missedPanel(): Panel = service.missedTasks().let { if (it.isEmpty()) Panel.None else Panel.Missed(it) }

    fun resolveMissed(item: Item, action: MissedAction): Presentation {
        retryExtended = { service.resolveMissed(item, action, extended = true) }
        return OutcomePresenter.present(service.resolveMissed(item, action))
    }

    fun undo(applied: Outcome.Applied) = service.undo(applied)

    /** The sheet was closed: drop what a follow-up would have needed. */
    fun forget() { editTarget = null }

    companion object { const val HORIZON_DAYS = 7 }
}
