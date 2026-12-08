package sched.core

import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

/** All times in core are local wall-clock times. Time zones are handled at the Android edge. */

enum class Kind { APPOINTMENT, TASK, REMINDER }
enum class Status { PENDING, DONE, SKIPPED }
enum class Freq { DAILY, WEEKLY, MONTHLY }

data class TimeRange(val start: LocalDateTime, val end: LocalDateTime) {
    init { require(!end.isBefore(start)) { "end before start" } }
    fun overlaps(o: TimeRange) = start.isBefore(o.end) && o.start.isBefore(end)
    val duration: Duration get() = Duration.between(start, end)
}

/**
 * - Every N days:        DAILY, interval = N
 * - Selected weekdays:   WEEKLY, weekdays = {...}
 * - Weekly:              WEEKLY, weekdays empty (uses the anchor's weekday)
 * - Monthly:             MONTHLY (clamped to month length)
 */
data class Recurrence(val freq: Freq, val interval: Int = 1, val weekdays: Set<DayOfWeek> = emptySet()) {
    init { require(interval >= 1) { "interval must be >= 1" } }

    fun matches(anchor: LocalDate, d: LocalDate): Boolean {
        if (d.isBefore(anchor)) return false
        return when (freq) {
            Freq.DAILY -> ChronoUnit.DAYS.between(anchor, d) % interval == 0L
            Freq.WEEKLY -> {
                val monday = TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)
                val weeks = ChronoUnit.WEEKS.between(anchor.with(monday), d.with(monday))
                val days = weekdays.ifEmpty { setOf(anchor.dayOfWeek) }
                weeks % interval == 0L && d.dayOfWeek in days
            }
            Freq.MONTHLY -> {
                val months = ChronoUnit.MONTHS.between(anchor.withDayOfMonth(1), d.withDayOfMonth(1))
                months % interval == 0L && d.dayOfMonth == minOf(anchor.dayOfMonth, d.lengthOfMonth())
            }
        }
    }

    /** Occurrence dates in [from, to] (inclusive). */
    fun datesBetween(anchor: LocalDate, from: LocalDate, to: LocalDate): List<LocalDate> {
        val out = ArrayList<LocalDate>()
        var d = if (from.isAfter(anchor)) from else anchor
        while (!d.isAfter(to)) {
            if (matches(anchor, d)) out.add(d)
            d = d.plusDays(1)
        }
        return out
    }
}

data class ReminderRule(val minutesBefore: Int)

private val EPOCH: LocalDateTime = LocalDateTime.of(2000, 1, 1, 0, 0)

/**
 * One shared structure for appointments, tasks and reminders (type-specific fields are nullable).
 * - Appointment: fixed start/end.
 * - Task: `estimate` always; `start/end` once scheduled; optional deadline / earliestStart.
 * - Reminder: start == end, no duration.
 * For recurring items `start` is the first occurrence; each occurrence's completion is in `doneDates`.
 */
data class Item(
    val id: Long = 0,
    val kind: Kind,
    val title: String,
    val description: String? = null,
    val start: LocalDateTime? = null,
    val end: LocalDateTime? = null,
    val estimate: Duration? = null,
    val deadline: LocalDateTime? = null,
    val earliestStart: LocalDateTime? = null,
    val status: Status = Status.PENDING,
    val doneDates: Set<LocalDate> = emptySet(),
    /** Occurrences of a recurring item that were skipped: not done, simply not happening. */
    val skippedDates: Set<LocalDate> = emptySet(),
    val missedAcknowledged: Boolean = false,
    val recurrence: Recurrence? = null,
    val reminders: List<ReminderRule> = emptyList(),
    val calendarEventId: Long? = null,
    val created: LocalDateTime = EPOCH,
    val modified: LocalDateTime = EPOCH,
) {
    val range: TimeRange? get() = start?.let { TimeRange(it, end ?: it) }
}

data class Occurrence(val item: Item, val range: TimeRange, val date: LocalDate, val done: Boolean)

/** Concrete occurrences of this item overlapping [from, to) (zero-length items count if their start is inside). */
fun Item.occurrencesBetween(from: LocalDateTime, to: LocalDateTime): List<Occurrence> {
    val s = start ?: return emptyList()
    val len = if (end != null) Duration.between(s, end) else Duration.ZERO
    val win = TimeRange(from, to)
    fun inWindow(r: TimeRange) =
        if (r.duration.isZero) !r.start.isBefore(from) && r.start.isBefore(to) else r.overlaps(win)

    val rec = recurrence
    if (rec == null) {
        val r = TimeRange(s, s.plus(len))
        return if (inWindow(r)) listOf(Occurrence(this, r, s.toLocalDate(), status == Status.DONE)) else emptyList()
    }
    return rec.datesBetween(s.toLocalDate(), from.toLocalDate().minusDays(1), to.toLocalDate())
        .map { d -> d.atTime(s.toLocalTime()).let { st -> Occurrence(this, TimeRange(st, st.plus(len)), d, d in doneDates) } }
        .filter { it.date !in skippedDates && inWindow(it.range) }
}

internal fun minDt(a: LocalDateTime, b: LocalDateTime) = if (a.isBefore(b)) a else b
internal fun maxDt(a: LocalDateTime, b: LocalDateTime) = if (a.isAfter(b)) a else b
