package sched.app.logic

import sched.core.Kind
import sched.core.Occurrence
import java.time.Duration
import java.time.LocalDateTime

/** What is going on right now, as plain facts. Wording lives in `Texts`. */
sealed interface NowStatus {
    data object Clear : NowStatus
    /** An event is running. */
    data class Running(val left: Duration, val title: String) : NowStatus
    /** The next thing starts in `until` (zero = right now). */
    data class Upcoming(val until: Duration, val title: String) : NowStatus
}

object StatusLine {
    /** True while an event (not a reminder) is underway. */
    fun isRunning(o: Occurrence, now: LocalDateTime) =
        o.item.kind != Kind.REMINDER && !o.range.start.isAfter(now) && o.range.end.isAfter(now)

    /** The one occurrence that matters now: what is running, otherwise what starts next. The timeline highlights the same one. */
    fun focus(now: LocalDateTime, entries: List<Occurrence>): Occurrence? {
        val live = entries.filter { it.item.kind != Kind.REMINDER || !it.range.start.isBefore(now) }.sortedBy { it.range.start }
        return live.firstOrNull { isRunning(it, now) } ?: live.firstOrNull { !it.range.start.isBefore(now) }
    }

    /** `entries` must be pending (not done) occurrences, any order. */
    fun of(now: LocalDateTime, entries: List<Occurrence>): NowStatus {
        val o = focus(now, entries) ?: return NowStatus.Clear
        return if (isRunning(o, now)) NowStatus.Running(Duration.between(now, o.range.end), o.item.title)
        else NowStatus.Upcoming(Duration.between(now, o.range.start), o.item.title)
    }
}
