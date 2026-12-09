package sched.core

import java.time.Duration
import java.time.LocalDateTime

/** One stored-item change. create = (null, new), update = (old, new), delete = (old, null). */
data class Change(val before: Item?, val after: Item?)

/**
 * What would happen. Nothing is applied until [ScheduleService.commit].
 * Confirmation, voice yes/no and undo all work off this one structure.
 */
data class Proposal(
    val summary: String,
    val changes: List<Change>,
    val needsConfirmation: Boolean,
    val warnings: List<String> = emptyList(),
    val notes: List<String> = emptyList(),
)

sealed interface Outcome {
    /** A question to show/speak. Answer it with [ScheduleService.reply]. */
    data class NeedInfo(val command: Command, val slot: Slot, val question: String) : Outcome
    /** Waiting for explicit confirmation: call [ScheduleService.commit] or drop it. */
    data class Proposed(val proposal: Proposal) : Outcome
    /** Done. `changes` can be passed to [ScheduleService.undo]. */
    data class Applied(val summary: String, val changes: List<Change>) : Outcome
    data class Agenda(val range: TimeRange, val entries: List<Occurrence>) : Outcome
    data class Pending(val tasks: List<Item>) : Outcome
    /** Answer to "what's next?": today's open occurrences and the moment they were read. The caller picks the one that matters. */
    data class Next(val now: LocalDateTime, val entries: List<Occurrence>) : Outcome
    /** Several items match; show the list, then call handle(command, chosen = pick). */
    data class Ambiguous(val command: Command, val candidates: List<Item>) : Outcome
    data class NotFound(val target: String) : Outcome
    /** If `canExtend`, ask permission and call handle(command, extended = true). */
    data class NoSlot(val reason: String, val canExtend: Boolean) : Outcome
    data class Invalid(val message: String) : Outcome
    data class Unrecognized(val text: String) : Outcome
}

enum class MissedAction { RESCHEDULE, SKIP, LEAVE_PENDING }

/**
 * The only way to change the schedule. Voice, typed text, buttons and notification
 * actions all go through here, so rules (no overlaps, nothing in the past, no silent
 * moves, never split) live in one place.
 */
class ScheduleService(
    private val repo: ItemRepository,
    private val busySource: BusyTimeSource,
    private val clock: Clock,
    private val settingsProvider: () -> Settings = { Settings() },
    private val listener: ChangeListener = ChangeListener { },
) {
    private val parser = Parser()
    private val settings get() = settingsProvider()

    // ------------------------------------------------------------ entry points

    fun say(text: String): Outcome = handle(parser.parse(text, clock.now()))

    fun reply(pending: Outcome.NeedInfo, text: String): Outcome =
        handle(parser.answer(pending.command, pending.slot, text, clock.now()))

    fun handle(cmd: Command, chosen: Item? = null, extended: Boolean = false): Outcome {
        val (learned, notes) = withLearnedDefaults(cmd)
        val c = withDefaultLength(learned)
        c.missing().firstOrNull()?.let { return Outcome.NeedInfo(c, it, question(it)) }
        return when (c) {
            is Command.CreateAppointment -> createAppointment(c)
            is Command.CreateTask -> createTask(c, extended, notes)
            is Command.AddReminder -> addReminder(c)
            is Command.Reschedule -> reschedule(c, chosen)
            is Command.Cancel -> cancel(c, chosen)
            is Command.Skip -> skip(c, chosen)
            is Command.Shift -> shift(c, chosen)
            is Command.Complete -> complete(c, chosen)
            is Command.Query -> query(c)
            is Command.Unknown -> Outcome.Unrecognized(c.text)
        }
    }

    fun commit(p: Proposal): Outcome.Applied {
        val applied = p.changes.map { ch ->
            if (ch.after == null) { repo.delete(ch.before!!.id); ch } else Change(ch.before, repo.save(ch.after))
        }
        listener.onChanged(applied)
        return Outcome.Applied(p.summary, applied)
    }

    fun undo(applied: Outcome.Applied) {
        val inverse = applied.changes.reversed().map { ch ->
            when {
                ch.before == null -> { repo.delete(ch.after!!.id); Change(ch.after, null) }
                else -> { repo.save(ch.before); Change(ch.after, ch.before) }
            }
        }
        listener.onChanged(inverse)
    }

    /** Repeat and reminder lead time from the edit sheet. Undoable like everything else. `remindMinutes` null = no reminder. */
    /** What a new appointment lasts when nobody says. */
    val defaultLength: Duration get() = settings.defaultAppointment

    /** A hand edit: the title and time exactly as typed. A reminder stays a point in time. */
    fun updateBasics(item: Item, title: String, start: LocalDateTime, end: LocalDateTime?): Outcome.Applied {
        val after = item.copy(
            title = title.trim().ifBlank { item.title }, start = start,
            end = if (item.kind == Kind.REMINDER) (if (item.end != null) start else null) else end ?: start,
            modified = clock.now(),
        )
        return commit(Proposal("Updated ${after.title}", listOf(Change(item, after)), false))
    }

    fun updateDetails(item: Item, recurrence: Recurrence?, remindMinutes: Int?): Outcome.Applied {
        val after = item.copy(
            recurrence = recurrence,
            reminders = if (remindMinutes == null) emptyList() else listOf(ReminderRule(remindMinutes)),
            modified = clock.now(),
        )
        return commit(Proposal("Updated ${item.title}", listOf(Change(item, after)), false))
    }

    /** Adds a batch of ready-made items (calendar file import) as one undoable change. */
    fun addAll(items: List<Item>, summary: String): Outcome.Applied =
        commit(Proposal(summary, items.map { Change(null, it) }, false))

    // ------------------------------------------------------------ missed tasks

    /** Scheduled, one-off tasks whose end has passed without being done, skipped or acknowledged. */
    fun missedTasks(): List<Item> {
        val now = clock.now()
        return repo.all().filter {
            it.kind == Kind.TASK && it.status == Status.PENDING && it.recurrence == null &&
                it.end?.isBefore(now) == true && !it.missedAcknowledged
        }.sortedBy { it.end }
    }

    /** Nothing happens automatically; each missed task needs the user's choice. */
    fun resolveMissed(item: Item, action: MissedAction, extended: Boolean = false): Outcome = when (action) {
        MissedAction.SKIP -> commit(Proposal("Skipped: ${item.title}", listOf(Change(item, item.copy(status = Status.SKIPPED, modified = clock.now()))), false))
        MissedAction.LEAVE_PENDING -> commit(Proposal("Left pending: ${item.title}", listOf(Change(item, item.copy(missedAcknowledged = true, modified = clock.now()))), false))
        MissedAction.RESCHEDULE -> {
            val dur = item.estimate ?: item.range?.duration ?: settings.defaultAppointment
            when (val p = place(dur, item.deadline, item.earliestStart, extended, item.id)) {
                is Placement.Failed -> p.outcome
                is Placement.At -> Outcome.Proposed(Proposal(
                    "Reschedule: ${Fmt.describe(item.copy(start = p.range.start, end = p.range.end))}",
                    listOf(Change(item, item.copy(start = p.range.start, end = p.range.end, missedAcknowledged = false, modified = clock.now()))),
                    needsConfirmation = true,
                ))
            }
        }
    }

    // ------------------------------------------------------------ commands

    private fun createAppointment(c: Command.CreateAppointment): Outcome {
        val now = clock.now()
        val start = c.at.toDateTime(now)!!
        if (start.isBefore(now)) return Outcome.Invalid(PASSED)
        val dur = c.duration ?: settings.defaultAppointment
        val range = TimeRange(start, start.plus(dur))
        val warnings = conflicts(range, null)
        val item = newItem(Kind.APPOINTMENT, c.title, start, start.plus(dur), recurrence = c.recurrence)
        return conclude(c, Proposal("Add: ${Fmt.describe(item)}", listOf(Change(null, item)), warnings.isNotEmpty(), warnings))
    }

    private fun createTask(c: Command.CreateTask, extended: Boolean, notes: List<String>): Outcome {
        val now = clock.now()
        val dur = c.duration!!
        val rec = c.recurrence
        val deadline = c.deadline?.toDeadline(now)
        if (deadline != null && deadline.isBefore(now)) return Outcome.Invalid("That deadline has already passed.")

        val fixedStart: LocalDateTime? = when {
            rec != null -> firstAnchor(rec, c.at, now)
            else -> c.at.toDateTime(now)
        }
        if (fixedStart != null) {
            if (fixedStart.isBefore(now)) return Outcome.Invalid(PASSED)
            val warnings = conflicts(TimeRange(fixedStart, fixedStart.plus(dur)), null)
            val item = newItem(Kind.TASK, c.title, fixedStart, fixedStart.plus(dur), estimate = dur, deadline = deadline, recurrence = rec)
            return conclude(c, Proposal("Add: ${Fmt.describe(item)}", listOf(Change(null, item)), warnings.isNotEmpty(), warnings, notes))
        }

        // A date ("tomorrow") and/or a daypart ("morning") narrows where the task may land; it is never dropped.
        val day = c.at.date ?: c.part?.let { if (now.toLocalTime().isBefore(it.to.minusMinutes(settings.minLeadMinutes.toLong()))) now.toLocalDate() else now.toLocalDate().plusDays(1) }
        val placed = if (day == null) place(dur, deadline, null, extended, null) else {
            val whole = TimeRange(day.atStartOfDay(), day.plusDays(1).atStartOfDay())
            val inPart = c.part?.let { place(dur, deadline, day.atTime(it.from), extended, null, day.atTime(it.to)) }
            if (inPart is Placement.At) inPart else place(dur, deadline, whole.start, extended, null, whole.end)
        }
        return when (val p = placed) {
            is Placement.Failed -> p.outcome
            is Placement.At -> {
                val item = newItem(Kind.TASK, c.title, p.range.start, p.range.end, estimate = dur, deadline = deadline)
                // Saved straight away; the line shown afterwards says when it landed, and Undo is one tap.
                conclude(c, Proposal("Schedule: ${Fmt.describe(item)}", listOf(Change(null, item)), false, emptyList(), notes))
            }
        }
    }

    private fun addReminder(c: Command.AddReminder): Outcome {
        val now = clock.now()
        val at = c.at.toDateTime(now)!!
        if (c.recurrence == null && at.isBefore(now)) return Outcome.Invalid(PASSED)
        val start = if (c.recurrence != null) firstAnchor(c.recurrence, c.at, now) else at
        val item = newItem(Kind.REMINDER, c.title, start, start, recurrence = c.recurrence, reminders = listOf(ReminderRule(0)))
        return conclude(c, Proposal("Remind: ${c.title.ifBlank { "Reminder" }} at ${Fmt.day(start.toLocalDate())} ${Fmt.time(start.toLocalTime())}", listOf(Change(null, item)), false))
    }

    private fun reschedule(c: Command.Reschedule, chosen: Item?): Outcome = withItem(c, c.target, chosen) { item ->
        val now = clock.now()
        val old = item.start
        val time = c.at.time ?: old?.toLocalTime()
            ?: return@withItem Outcome.NeedInfo(c, Slot.TIME, question(Slot.TIME))
        val date = c.at.date ?: old?.toLocalDate() ?: nextDateOf(time, now)
        val newStart = date.atTime(time)
        if (newStart.isBefore(now)) return@withItem Outcome.Invalid(PASSED)

        val len = item.range?.duration ?: item.estimate ?: settings.defaultAppointment
        val moved = item.copy(start = newStart, end = newStart.plus(len), modified = now)
        proposeMove(c, item, moved, len)
    }

    /** Moving an existing commitment is never silent: always a proposal, with conflicts and a note when a whole series moves. */
    private fun proposeMove(c: Command, item: Item, moved: Item, len: Duration): Outcome {
        val start = moved.start!!
        val warnings = conflicts(TimeRange(start, start.plus(len)), item.id)
        val notes = if (item.recurrence != null) listOf("This moves the whole series.") else emptyList()
        return conclude(c, Proposal("Move: ${Fmt.describe(moved)}", listOf(Change(item, moved)), true, warnings, notes))
    }

    /** Skipping is low-risk and reversible, like completing: applied at once, with undo. */
    private fun skip(c: Command.Skip, chosen: Item?): Outcome = withItem(c, c.target, chosen) { item ->
        val now = clock.now()
        if (item.recurrence == null)
            return@withItem applyNow(c, "Skipped: ${item.title}", Change(item, item.copy(status = Status.SKIPPED, modified = now)))
        val upcoming = (if (c.date == null) item.nextOccurrence(now)
            else item.occurrencesBetween(c.date.atStartOfDay(), c.date.plusDays(1).atStartOfDay()).firstOrNull { !it.done })
            ?: return@withItem Outcome.Invalid(c.date?.let { "No ${item.title} on ${Fmt.day(it)}." } ?: "No upcoming ${item.title} to skip.")
        val updated = item.copy(skippedDates = item.skippedDates + upcoming.date, modified = now)
        applyNow(c, "Skipped: ${item.title} · ${Fmt.day(upcoming.date)}", Change(item, updated))
    }

    private fun shift(c: Command.Shift, chosen: Item?): Outcome = withItem(c, c.target, chosen) { item ->
        val now = clock.now()
        val old = item.start ?: return@withItem Outcome.Invalid("${item.title} has no time to move.")
        val delta = Duration.ofMinutes(c.minutes.toLong())
        val newStart = old.plus(delta)
        if (newStart.toLocalDate() != old.toLocalDate()) return@withItem Outcome.Invalid("That would move it to another day. Say the day instead.")
        if (item.recurrence == null && newStart.isBefore(now)) return@withItem Outcome.Invalid(PASSED)
        val moved = item.copy(start = newStart, end = item.end?.plus(delta), modified = now)
        val len = item.range?.duration ?: Duration.ZERO
        proposeMove(c, item, moved, len)
    }

    private fun cancel(c: Command.Cancel, chosen: Item?): Outcome = withItem(c, c.target, chosen) { item ->
        val verb = if (item.kind == Kind.TASK) "Delete task" else "Cancel"
        conclude(c, Proposal("$verb: ${Fmt.describe(item)}", listOf(Change(item, null)), true))
    }

    private fun complete(c: Command.Complete, chosen: Item?): Outcome = withItem(c, c.target, chosen) { item ->
        val now = clock.now()
        val updated = if (item.recurrence != null)
            item.copy(doneDates = item.doneDates + occurrenceToComplete(item, now), modified = now)
        else item.copy(status = Status.DONE, modified = now)
        // Completing is low-risk and reversible: applied at once, with undo.
        applyNow(c, "Done: ${item.title}", Change(item, updated))
    }

    private fun query(c: Command.Query): Outcome = when (c.scope) {
        QueryScope.SCHEDULE -> Outcome.Agenda(
            c.range,
            occurrences(c.range).sortedBy { it.range.start },
        )
        QueryScope.NEXT -> Outcome.Next(
            clock.now(),
            occurrences(c.range).filter { !it.done }.sortedBy { it.range.start },
        )
        QueryScope.PENDING_TASKS -> Outcome.Pending(
            repo.all().filter { it.kind == Kind.TASK && it.status == Status.PENDING }
                .sortedBy { it.start ?: LocalDateTime.MAX },
        )
    }

    /** Everything on the schedule inside a range, skipped items left out. */
    private fun occurrences(range: TimeRange) =
        repo.all().filter { it.status != Status.SKIPPED }.flatMap { it.occurrencesBetween(range.start, range.end) }

    /** What can collide with something new: pending, non-reminder items, not counting [ignoreId]. */
    private fun blocking(range: TimeRange, ignoreId: Long?) =
        repo.all().filter { it.id != ignoreId && it.kind != Kind.REMINDER && it.status == Status.PENDING }
            .flatMap { it.occurrencesBetween(range.start, range.end) }
            .filter { !it.done }

    // ------------------------------------------------------------ placement

    private sealed interface Placement {
        data class At(val range: TimeRange) : Placement
        data class Failed(val outcome: Outcome) : Placement
    }

    /**
     * Earliest slot for a flexible task. Default search: next 24 h; `extended`: next 7 days.
     * With a deadline the search runs up to the deadline (capped by maxDeadlineSearch).
     */
    private fun place(dur: Duration, deadline: LocalDateTime?, earliest: LocalDateTime?, extended: Boolean, ignoreId: Long?, until: LocalDateTime? = null): Placement {
        val s = settings
        val now = clock.now()
        val notBefore = maxDt(now.plusMinutes(s.minLeadMinutes.toLong()), earliest ?: now)
        val limit = when {
            until != null -> if (deadline != null) minDt(deadline, until) else until
            deadline != null -> minDt(deadline, now.plus(s.maxDeadlineSearch))
            extended -> now.plus(s.extendedHorizon)
            else -> now.plus(s.defaultHorizon)
        }
        val window = TimeRange(notBefore.minusDays(1), limit.plusDays(1))
        val result = SlotFinder(s).find(dur, notBefore, limit, commitments(window, ignoreId), blockedRanges(window))
        if (result is SlotResult.Found) return Placement.At(result.range)

        val len = Fmt.dur(dur)
        val reason = when {
            until != null -> "No free $len slot on ${Fmt.day(until.minusMinutes(1).toLocalDate())}."
            deadline != null && !deadline.isAfter(notBefore) -> "The deadline is too close: the earliest possible start is already at or after it."
            deadline != null -> "No free $len slot before the deadline (${Fmt.day(deadline.toLocalDate())} ${Fmt.time(deadline.toLocalTime())})."
            extended -> "No free $len slot in the next ${s.extendedHorizon.toDays()} days."
            else -> "No free $len slot in the next ${s.defaultHorizon.toHours()} hours."
        }
        return Placement.Failed(Outcome.NoSlot(reason, canExtend = deadline == null && until == null && !extended))
    }

    private fun commitments(window: TimeRange, ignoreId: Long?): List<TimeRange> =
        blocking(window, ignoreId).map { it.range } + busySource.busy(window)

    private fun blockedRanges(window: TimeRange): List<TimeRange> =
        settings.blocked.flatMap { it.rangesIn(window) }

    /** Human-readable overlaps for a fixed-time item. Empty = no conflict. */
    private fun conflicts(range: TimeRange, ignoreId: Long?): List<String> {
        val out = ArrayList<String>()
        blocking(range, ignoreId).filter { it.range.overlaps(range) }
            .forEach { out += "Overlaps with ${it.item.title} (${Fmt.time(it.range.start.toLocalTime())}-${Fmt.time(it.range.end.toLocalTime())})" }
        busySource.busy(range).filter { it.overlaps(range) }
            .forEach { out += "Overlaps with a calendar event (${Fmt.time(it.start.toLocalTime())}-${Fmt.time(it.end.toLocalTime())})" }
        return out
    }

    // ------------------------------------------------------------ helpers

    /** The one place where a command's declared [Effect] becomes behaviour. */
    private fun conclude(c: Command, p: Proposal): Outcome = when (effectOf(c)) {
        Effect.APPLY -> if (p.needsConfirmation) Outcome.Proposed(p) else commit(p)
        Effect.CONFIRM -> Outcome.Proposed(p.copy(needsConfirmation = true))
        Effect.READ -> error("a read-only command has nothing to conclude: $c")
    }

    private fun applyNow(c: Command, summary: String, change: Change): Outcome = conclude(c, Proposal(summary, listOf(change), false))

    private fun newItem(
        kind: Kind, title: String, start: LocalDateTime, end: LocalDateTime,
        estimate: Duration? = null, deadline: LocalDateTime? = null,
        recurrence: Recurrence? = null, reminders: List<ReminderRule> = emptyList(),
    ): Item {
        val now = clock.now()
        return Item(kind = kind, title = title, start = start, end = end, estimate = estimate, deadline = deadline,
            recurrence = recurrence, reminders = reminders, created = now, modified = now)
    }

    /** Usual duration for a task title, once seen at least twice (rounded to 5 min). */
    private fun withLearnedDefaults(cmd: Command): Pair<Command, List<String>> {
        if (cmd !is Command.CreateTask || cmd.duration != null || cmd.title.isBlank()) return cmd to emptyList()
        val key = cmd.title.trim().lowercase()
        val past = repo.all().filter { it.kind == Kind.TASK && it.estimate != null && it.title.trim().lowercase() == key }
        if (past.size < 2) return cmd to emptyList()
        val avg = past.map { it.estimate!!.toMinutes() }.average()
        val minutes = (Math.round(avg / 5.0) * 5).coerceAtLeast(5)
        val usual = Duration.ofMinutes(minutes)
        return cmd.copy(duration = usual) to if (usual == settings.defaultTask) emptyList() else listOf("Using your usual duration: ${Fmt.dur(usual)}.")
    }

    /** A task whose length was not said gets the fixed default. It is never asked about. */
    private fun withDefaultLength(cmd: Command): Command =
        if (cmd is Command.CreateTask && cmd.duration == null) cmd.copy(duration = settings.defaultTask) else cmd

    private fun question(slot: Slot) = when (slot) {
        Slot.WHEN -> "When?"
        Slot.TIME -> "At what time?"
        Slot.TITLE -> "What is it called?"
        Slot.TARGET -> "Which one?"
    }

    // ------------------------------------------------------------ target matching

    private sealed interface Resolved {
        data class One(val item: Item) : Resolved
        data object None : Resolved
        data class Many(val items: List<Item>) : Resolved
    }

    private fun tokens(s: String): Set<String> =
        normalize(s).split(' ').filter { it.isNotBlank() && it !in Vocab.TARGET_STOP }.map { it.removeSuffix("s") }.toSet()

    private fun resolve(target: String): Resolved {
        val want = tokens(target)
        if (want.isEmpty()) return nextOfKind(target)
        val scored = repo.all().filter { it.status == Status.PENDING }
            .map { it to tokens(it.title).intersect(want).size.toDouble() / want.size }
            .filter { it.second >= 0.5 }
            .sortedWith(compareByDescending<Pair<Item, Double>> { it.second }.thenBy { it.first.start ?: LocalDateTime.MAX })
        if (scored.isEmpty()) return Resolved.None
        val top = scored.first().second
        val best = scored.filter { it.second == top }
        return if (best.size == 1) Resolved.One(best[0].first) else Resolved.Many(best.take(3).map { it.first })
    }

    /** The item a command is about: the one the person picked, else the one the words name; or the reply that says why not. */
    private inline fun withItem(c: Command, target: String, chosen: Item?, act: (Item) -> Outcome): Outcome {
        val item = chosen ?: when (val r = resolve(target)) {
            is Resolved.One -> r.item
            is Resolved.None -> return Outcome.NotFound(target)
            is Resolved.Many -> return Outcome.Ambiguous(c, r.items)
        }
        return act(item)
    }

    /** "the meeting" names no particular one: it means the next one coming up. */
    private fun nextOfKind(target: String): Resolved {
        val words = normalize(target).split(' ')
        val kind = words.firstNotNullOfOrNull { Vocab.kindOf(it) } ?: return Resolved.None
        val now = clock.now()
        val next = repo.all().filter { it.kind == kind && it.status == Status.PENDING }
            .mapNotNull { item -> item.nextOccurrence(now)?.let { item to it.range.start } }
            .minByOrNull { it.second }
        return next?.let { Resolved.One(it.first) } ?: Resolved.None
    }

    private companion object { const val PASSED = "That time has already passed." }
}
