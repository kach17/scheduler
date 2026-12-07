package sched.core

import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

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
        MissedAction.SKIP -> applyNow("Skipped: ${item.title}", Change(item, item.copy(status = Status.SKIPPED, modified = clock.now())))
        MissedAction.LEAVE_PENDING -> applyNow("Left pending: ${item.title}", Change(item, item.copy(missedAcknowledged = true, modified = clock.now())))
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
        if (start.isBefore(now)) return Outcome.Invalid("That time has already passed.")
        val dur = c.duration ?: settings.defaultAppointment
        val range = TimeRange(start, start.plus(dur))
        val warnings = conflicts(range, null)
        val item = newItem(Kind.APPOINTMENT, c.title, start, start.plus(dur), recurrence = c.recurrence)
        return propose(Proposal("Add: ${Fmt.describe(item)}", listOf(Change(null, item)), warnings.isNotEmpty(), warnings))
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
            if (fixedStart.isBefore(now)) return Outcome.Invalid("That time has already passed.")
            val warnings = conflicts(TimeRange(fixedStart, fixedStart.plus(dur)), null)
            val item = newItem(Kind.TASK, c.title, fixedStart, fixedStart.plus(dur), estimate = dur, deadline = deadline, recurrence = rec)
            return propose(Proposal("Add: ${Fmt.describe(item)}", listOf(Change(null, item)), warnings.isNotEmpty(), warnings, notes))
        }

        return when (val p = place(dur, deadline, null, extended, null)) {
            is Placement.Failed -> p.outcome
            is Placement.At -> {
                val item = newItem(Kind.TASK, c.title, p.range.start, p.range.end, estimate = dur, deadline = deadline)
                // Saved straight away; the line shown afterwards says when it landed, and Undo is one tap.
                propose(Proposal("Schedule: ${Fmt.describe(item)}", listOf(Change(null, item)), false, emptyList(), notes))
            }
        }
    }

    private fun addReminder(c: Command.AddReminder): Outcome {
        val now = clock.now()
        val at = c.at.toDateTime(now)!!
        if (c.recurrence == null && at.isBefore(now)) return Outcome.Invalid("That time has already passed.")
        val start = if (c.recurrence != null) firstAnchor(c.recurrence, c.at, now) else at
        val item = newItem(Kind.REMINDER, c.title, start, start, recurrence = c.recurrence, reminders = listOf(ReminderRule(0)))
        return propose(Proposal("Remind: ${c.title.ifBlank { "Reminder" }} at ${Fmt.day(start.toLocalDate())} ${Fmt.time(start.toLocalTime())}", listOf(Change(null, item)), false))
    }

    private fun reschedule(c: Command.Reschedule, chosen: Item?): Outcome {
        val item = chosen ?: when (val r = resolve(c.target)) {
            is Resolved.One -> r.item
            is Resolved.None -> return Outcome.NotFound(c.target)
            is Resolved.Many -> return Outcome.Ambiguous(c, r.items)
        }
        val now = clock.now()
        val old = item.start
        val time = c.at.time ?: old?.toLocalTime()
            ?: return Outcome.NeedInfo(c, Slot.TIME, question(Slot.TIME))
        val date = c.at.date ?: old?.toLocalDate() ?: nextDateOf(time, now)
        val newStart = date.atTime(time)
        if (newStart.isBefore(now)) return Outcome.Invalid("That time has already passed.")

        val len = item.range?.duration ?: item.estimate ?: settings.defaultAppointment
        val moved = item.copy(start = newStart, end = newStart.plus(len), modified = now)
        val warnings = conflicts(TimeRange(newStart, newStart.plus(len)), item.id)
        val notes = if (item.recurrence != null) listOf("This moves the whole series.") else emptyList()
        // Moving an existing commitment is never silent.
        return Outcome.Proposed(Proposal("Move: ${Fmt.describe(moved)}", listOf(Change(item, moved)), true, warnings, notes))
    }

    private fun cancel(c: Command.Cancel, chosen: Item?): Outcome {
        val item = chosen ?: when (val r = resolve(c.target)) {
            is Resolved.One -> r.item
            is Resolved.None -> return Outcome.NotFound(c.target)
            is Resolved.Many -> return Outcome.Ambiguous(c, r.items)
        }
        val verb = if (item.kind == Kind.TASK) "Delete task" else "Cancel"
        return Outcome.Proposed(Proposal("$verb: ${Fmt.describe(item)}", listOf(Change(item, null)), true))
    }

    private fun complete(c: Command.Complete, chosen: Item?): Outcome {
        val item = chosen ?: when (val r = resolve(c.target)) {
            is Resolved.One -> r.item
            is Resolved.None -> return Outcome.NotFound(c.target)
            is Resolved.Many -> return Outcome.Ambiguous(c, r.items)
        }
        val now = clock.now()
        val updated = if (item.recurrence != null)
            item.copy(doneDates = item.doneDates + occurrenceToComplete(item, now), modified = now)
        else item.copy(status = Status.DONE, modified = now)
        // Completing is low-risk and reversible: applied at once, with undo.
        return applyNow("Done: ${item.title}", Change(item, updated))
    }

    private fun query(c: Command.Query): Outcome = when (c.scope) {
        QueryScope.SCHEDULE -> Outcome.Agenda(
            c.range,
            repo.all().filter { it.status != Status.SKIPPED }
                .flatMap { it.occurrencesBetween(c.range.start, c.range.end) }
                .sortedBy { it.range.start },
        )
        QueryScope.PENDING_TASKS -> Outcome.Pending(
            repo.all().filter { it.kind == Kind.TASK && it.status == Status.PENDING }
                .sortedBy { it.start ?: LocalDateTime.MAX },
        )
    }

    // ------------------------------------------------------------ placement

    private sealed interface Placement {
        data class At(val range: TimeRange) : Placement
        data class Failed(val outcome: Outcome) : Placement
    }

    /**
     * Earliest slot for a flexible task. Default search: next 24 h; `extended`: next 7 days.
     * With a deadline the search runs up to the deadline (capped by maxDeadlineSearch).
     */
    private fun place(dur: Duration, deadline: LocalDateTime?, earliest: LocalDateTime?, extended: Boolean, ignoreId: Long?): Placement {
        val s = settings
        val now = clock.now()
        val notBefore = maxDt(now.plusMinutes(s.minLeadMinutes.toLong()), earliest ?: now)
        val limit = when {
            deadline != null -> minDt(deadline, now.plus(s.maxDeadlineSearch))
            extended -> now.plus(s.extendedHorizon)
            else -> now.plus(s.defaultHorizon)
        }
        val window = TimeRange(notBefore.minusDays(1), limit.plusDays(1))
        val result = SlotFinder(s).find(dur, notBefore, limit, commitments(window, ignoreId), blockedRanges(window))
        if (result is SlotResult.Found) return Placement.At(result.range)

        val len = Fmt.dur(dur)
        val reason = when {
            deadline != null && !deadline.isAfter(notBefore) -> "The deadline is too close: the earliest possible start is already at or after it."
            deadline != null -> "No free $len slot before the deadline (${Fmt.day(deadline.toLocalDate())} ${Fmt.time(deadline.toLocalTime())})."
            extended -> "No free $len slot in the next ${s.extendedHorizon.toDays()} days."
            else -> "No free $len slot in the next ${s.defaultHorizon.toHours()} hours."
        }
        return Placement.Failed(Outcome.NoSlot(reason, canExtend = deadline == null && !extended))
    }

    private fun commitments(window: TimeRange, ignoreId: Long?): List<TimeRange> =
        repo.all()
            .filter { it.id != ignoreId && it.kind != Kind.REMINDER && it.status == Status.PENDING }
            .flatMap { it.occurrencesBetween(window.start, window.end) }
            .filter { !it.done }
            .map { it.range } + busySource.busy(window)

    private fun blockedRanges(window: TimeRange): List<TimeRange> =
        settings.blocked.flatMap { it.rangesIn(window) }

    /** Human-readable overlaps for a fixed-time item. Empty = no conflict. */
    private fun conflicts(range: TimeRange, ignoreId: Long?): List<String> {
        val out = ArrayList<String>()
        repo.all().filter { it.id != ignoreId && it.kind != Kind.REMINDER && it.status == Status.PENDING }
            .flatMap { it.occurrencesBetween(range.start, range.end) }
            .filter { !it.done && it.range.overlaps(range) }
            .forEach { out += "Overlaps with ${it.item.title} (${Fmt.time(it.range.start.toLocalTime())}-${Fmt.time(it.range.end.toLocalTime())})" }
        busySource.busy(range).filter { it.overlaps(range) }
            .forEach { out += "Overlaps with a calendar event (${Fmt.time(it.start.toLocalTime())}-${Fmt.time(it.end.toLocalTime())})" }
        return out
    }

    // ------------------------------------------------------------ helpers

    private fun propose(p: Proposal): Outcome = if (p.needsConfirmation) Outcome.Proposed(p) else commit(p)

    private fun applyNow(summary: String, change: Change): Outcome =
        commit(Proposal(summary, listOf(change), false))

    private fun newItem(
        kind: Kind, title: String, start: LocalDateTime, end: LocalDateTime,
        estimate: Duration? = null, deadline: LocalDateTime? = null,
        recurrence: Recurrence? = null, reminders: List<ReminderRule> = emptyList(),
    ): Item {
        val now = clock.now()
        return Item(kind = kind, title = title, start = start, end = end, estimate = estimate, deadline = deadline,
            recurrence = recurrence, reminders = reminders, created = now, modified = now)
    }

    /** First occurrence start for a recurring item: first allowed day whose time is still ahead. */
    private fun firstAnchor(rec: Recurrence, at: When, now: LocalDateTime): LocalDateTime {
        val time = at.time!!
        var d = at.date ?: now.toLocalDate()
        repeat(400) {
            val dayOk = rec.weekdays.isEmpty() || d.dayOfWeek in rec.weekdays
            if (dayOk && d.atTime(time).isAfter(now)) return d.atTime(time)
            d = d.plusDays(1)
        }
        error("no occurrence found")
    }

    private fun occurrenceToComplete(item: Item, now: LocalDateTime): LocalDate {
        val today = now.toLocalDate()
        val dates = item.recurrence!!.datesBetween(item.start!!.toLocalDate(), today.minusDays(60), today.plusDays(60))
            .filter { it !in item.doneDates }
        return dates.firstOrNull { it == today }
            ?: dates.lastOrNull { it.isBefore(today) }
            ?: dates.firstOrNull() ?: today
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
        normalize(s).split(' ').filter { it.isNotBlank() && it !in STOP }.map { it.removeSuffix("s") }.toSet()

    private fun resolve(target: String): Resolved {
        val want = tokens(target)
        if (want.isEmpty()) return Resolved.None
        val scored = repo.all().filter { it.status == Status.PENDING }
            .map { it to tokens(it.title).intersect(want).size.toDouble() / want.size }
            .filter { it.second >= 0.5 }
            .sortedWith(compareByDescending<Pair<Item, Double>> { it.second }.thenBy { it.first.start ?: LocalDateTime.MAX })
        if (scored.isEmpty()) return Resolved.None
        val top = scored.first().second
        val best = scored.filter { it.second == top }
        return if (best.size == 1) Resolved.One(best[0].first) else Resolved.Many(best.take(3).map { it.first })
    }

    private companion object {
        val STOP = setOf("my", "the", "a", "an", "appointment", "meeting", "event", "task", "reminder", "todo", "to", "of", "for", "that", "please", "with")
    }
}

internal object Fmt {
    private val dayFmt = DateTimeFormatter.ofPattern("EEE d MMM", Locale.ENGLISH)
    private val timeFmt = DateTimeFormatter.ofPattern("HH:mm", Locale.ENGLISH)
    fun day(d: LocalDate): String = dayFmt.format(d)
    fun time(t: java.time.LocalTime): String = timeFmt.format(t)
    fun dur(d: Duration): String {
        val m = d.toMinutes()
        return when {
            m < 60 -> "$m min"
            m % 60 == 0L -> "${m / 60} h"
            else -> "${m / 60} h ${m % 60} min"
        }
    }
    fun describe(i: Item): String {
        val s = i.start ?: return i.title
        val e = i.end
        val base = if (e == null || e == s) "${i.title}, ${day(s.toLocalDate())} ${time(s.toLocalTime())}"
        else "${i.title}, ${day(s.toLocalDate())} ${time(s.toLocalTime())}-${time(e.toLocalTime())} (${dur(Duration.between(s, e))})"
        return if (i.recurrence != null) "$base, repeating" else base
    }
}
