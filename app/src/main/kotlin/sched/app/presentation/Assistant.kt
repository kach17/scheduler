package sched.app.presentation

import sched.app.logic.VoiceWords
import sched.core.*
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth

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
    private val setup: SetupCheck? = null,
) {
    /** The silent-reminder warning shows once per session, not on every reminder. */
    private var warnedSilent = false

    private var lastCommand: Command? = null
    private var retryExtended: (() -> Outcome)? = null
    /** The last thing created and applied, while its Undo is still on screen: a spoken correction replaces it. */
    private var lastCreated: Pair<Command, Outcome.Applied>? = null

    /** What is still to do within `range`. One place, so the timeline and the month overlay can never disagree. */
    private fun pending(range: TimeRange): List<Occurrence> =
        (service.handle(Command.Query(QueryScope.SCHEDULE, range)) as? Outcome.Agenda)?.entries.orEmpty()
            .filter { !it.done && it.item.status == Status.PENDING }

    /** The window starting at `anchor`: today starts an hour back, any other day at its first minute. */
    fun snapshot(anchor: LocalDate = clock.now().toLocalDate()): Snapshot {
        val now = clock.now()
        val from = if (anchor == now.toLocalDate()) now.minusHours(1) else anchor.atStartOfDay()
        return Snapshot(pending(TimeRange(from, anchor.plusDays(horizonDays.toLong()).atStartOfDay())), service.missedTasks().size)
    }

    /** The occurrence of item `id` that starts at `start`, as the widget names it. Null if it is gone, done or moved. */
    fun occurrenceAt(id: Long, start: LocalDateTime): Occurrence? =
        pending(TimeRange(start.minusMinutes(1), start.plusMinutes(1))).firstOrNull { it.item.id == id && it.range.start == start }

    /** How many things each day of this month has, for the month overlay. */
    fun monthLoad(month: YearMonth): Map<LocalDate, Int> =
        pending(TimeRange(month.atDay(1).atStartOfDay(), month.plusMonths(1).atDay(1).atStartOfDay()))
            .groupingBy { it.range.start.toLocalDate() }.eachCount()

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
                  else { retryExtended = null; parser.parse(text, now) }
        lastCommand = cmd
        val outcome = service.handle(cmd)
        if (outcome is Outcome.Unrecognized) unrecognised.add(text)
        lastCreated = if (outcome is Outcome.Applied && cmd.isCreation()) cmd to outcome else null
        return present(outcome)
    }

    /** The normal presentation, except that a reminder created while notifications are off says so once, with the fix. */
    private fun present(outcome: Outcome): Presentation {
        val p = OutcomePresenter.present(outcome)
        if (warnedSilent || !outcome.createdReminder()) return p
        val item = setup?.reminders()?.takeIf { !it.ok } ?: return p
        warnedSilent = true
        return p.copy(feedback = Feedback.fix(Texts.REMINDERS_SILENT, item.fix))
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
        return present(outcome)
    }

    private fun Command.isCreation() = this is Command.CreateAppointment || this is Command.CreateTask || this is Command.AddReminder

    fun confirm(p: Proposal): Presentation = present(service.commit(p))

    fun pick(a: Outcome.Ambiguous, item: Item): Presentation = present(service.handle(a.command, chosen = item))

    fun extendSearch(): Presentation {
        val retry = retryExtended
        val cmd = lastCommand
        return present(when {
            retry != null -> retry()
            cmd != null -> service.handle(cmd, extended = true)
            else -> Outcome.Invalid(Texts.NOTHING_TO_EXTEND)
        })
    }

    fun markDone(item: Item) = present(service.handle(Command.Complete(item.title), chosen = item))
    fun delete(item: Item) = present(service.handle(Command.Cancel(item.title), chosen = item))

    /** The form's starting point: an existing occurrence, or an empty slot at `start` with the usual length. */
    fun draftFor(occ: Occurrence) = EventDraft.of(occ)
    fun draftAt(start: LocalDateTime) = EventDraft.blank(start, service.defaultLength)

    /** Save a hand edit. A repeating item keeps its first day: only the title and the time of day change. */
    fun saveEdit(item: Item, draft: EventDraft): Presentation {
        val day = if (item.recurrence != null) item.start!!.toLocalDate() else draft.date
        return Presentation.saved(service.updateBasics(item, draft.title, day.atTime(draft.start), draft.end?.let { day.atTime(it) }))
    }

    /** Add by hand: it goes through the same checks as a spoken one, so a clash still asks first. */
    fun addManual(draft: EventDraft): Presentation =
        present(service.handle(Command.CreateAppointment(draft.title.trim(), When(draft.date, draft.start), draft.length, null)))

    fun saveDetails(item: Item, repeat: RepeatChoice, remind: RemindChoice): Presentation =
        Presentation.saved(service.updateDetails(item, repeat.recurrence(item.start), remind.minutes))

    fun missedPanel(): Panel = service.missedTasks().let { if (it.isEmpty()) Panel.None else Panel.Missed(it) }

    fun resolveMissed(item: Item, action: MissedAction): Presentation {
        retryExtended = { service.resolveMissed(item, action, extended = true) }
        return present(service.resolveMissed(item, action))
    }

    fun undo(applied: Outcome.Applied) = service.undo(applied)

    /** The sheet was closed: drop what a follow-up would have needed. */
    fun forget() { lastCreated = null }

    companion object { const val HORIZON_DAYS = 7 }
}
