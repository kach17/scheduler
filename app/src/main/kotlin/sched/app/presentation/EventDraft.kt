package sched.app.presentation

import sched.core.Fmt
import sched.core.Kind
import sched.core.Occurrence
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/**
 * What the edit form is holding while the person types: one value, compared with where it started to know
 * whether anything changed. `end` is null for a reminder, which is a moment rather than a stretch.
 */
data class EventDraft(val title: String, val date: LocalDate, val start: LocalTime, val end: LocalTime?) {
    val length: Duration? get() = end?.let { Duration.between(start, it) }
    val canSave: Boolean get() = title.isNotBlank()

    fun withTitle(t: String) = copy(title = t)
    fun withDate(d: LocalDate) = copy(date = d)

    /** New times. An end that is not after the start is pushed a little past it instead of being refused. */
    fun withTimes(start: LocalTime, end: LocalTime?): EventDraft {
        val fixed = end?.let { if (it.isAfter(start)) it else start.plusMinutes(MIN_MINUTES).takeIf { p -> p.isAfter(start) } ?: LAST_MINUTE }
        return copy(start = start, end = fixed)
    }

    /** "17:45 – 18:30", or just "17:45" for a reminder. */
    val timeText: String get() = if (end == null) Fmt.time(start) else "${Fmt.time(start)} – ${Fmt.time(end)}"

    companion object {
        private const val MIN_MINUTES = 15L
        private val LAST_MINUTE = LocalTime.of(23, 59)

        fun of(occ: Occurrence): EventDraft {
            val s = occ.range.start; val e = occ.range.end
            val end = when {
                occ.item.kind == Kind.REMINDER -> null
                e.toLocalDate() != s.toLocalDate() -> LAST_MINUTE      // runs past midnight: the form shows this day's part
                else -> e.toLocalTime()
            }
            return EventDraft(occ.item.title, s.toLocalDate(), s.toLocalTime(), end)
        }

        fun blank(start: LocalDateTime, length: Duration): EventDraft {
            val end = start.plus(length)
            return EventDraft("", start.toLocalDate(), start.toLocalTime(), if (end.toLocalDate() == start.toLocalDate()) end.toLocalTime() else LAST_MINUTE)
        }
    }
}
