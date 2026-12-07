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
    /** `entries` must be pending (not done) occurrences, any order. */
    fun of(now: LocalDateTime, entries: List<Occurrence>): NowStatus {
        val live = entries.filter { it.item.kind != Kind.REMINDER || !it.range.start.isBefore(now) }.sortedBy { it.range.start }
        val current = live.firstOrNull { it.item.kind != Kind.REMINDER && !it.range.start.isAfter(now) && it.range.end.isAfter(now) }
        if (current != null) return NowStatus.Running(Duration.between(now, current.range.end), current.item.title)
        val next = live.firstOrNull { !it.range.start.isBefore(now) } ?: return NowStatus.Clear
        return NowStatus.Upcoming(Duration.between(now, next.range.start), next.item.title)
    }
}
