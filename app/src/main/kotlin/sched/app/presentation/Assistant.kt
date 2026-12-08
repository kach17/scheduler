package sched.app.presentation

import sched.app.logic.VoiceWords
import sched.core.*
import java.time.LocalDateTime

/** What the timeline needs: the coming days' items and how many tasks are waiting. */
data class Snapshot(val entries: List<Occurrence>, val waiting: Int)

/** Where sentences the app did not understand are kept, on the device only, so real use can grow the parser's corpus. */
fun interface SentenceLog { fun add(text: String) }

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
    private val unrecognised: SentenceLog = SentenceLog { },
) {
    private var editTarget: Item? = null
    private var lastCommand: Command? = null
    private var retryExtended: (() -> Outcome)? = null
    /** The last thing created and applied, while its Undo is still on screen: a spoken correction replaces it. */
    private var lastCreated: Pair<Command, Outcome.Applied>? = null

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
        if (context !is Panel.Ask) correction(text, now)?.let { return it }
        val cmd = if (context is Panel.Ask) parser.answer(context.pending.command, context.pending.slot, text, now)
                  else { editTarget = null; retryExtended = null; parser.parse(text, now) }
        lastCommand = cmd
        val outcome = service.handle(cmd, chosen = if (context is Panel.Ask) editTarget else null)
        if (outcome is Outcome.Unrecognized) unrecognised.add(text)
        lastCreated = if (outcome is Outcome.Applied && cmd.isCreation()) cmd to outcome else null
        return OutcomePresenter.present(outcome)
    }

    /** "No, Thursday": take back what was just created and create it again with the fix. */
    private fun correction(text: String, now: LocalDateTime): Presentation? {
        val (last, applied) = lastCreated ?: return null
        val fixed = Correction.apply(last, text, now) ?: return null
        service.undo(applied)
        lastCreated = null
        val outcome = service.handle(fixed)
        lastCommand = fixed
        lastCreated = if (outcome is Outcome.Applied) fixed to outcome else null
        return OutcomePresenter.present(outcome)
    }

    private fun Command.isCreation() = this is Command.CreateAppointment || this is Command.CreateTask || this is Command.AddReminder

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
    fun forget() { editTarget = null; lastCreated = null }

    companion object { const val HORIZON_DAYS = 7 }
}
