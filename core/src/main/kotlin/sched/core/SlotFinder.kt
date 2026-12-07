package sched.core

import java.time.Duration
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit

sealed interface SlotResult {
    data class Found(val range: TimeRange) : SlotResult
    data object None : SlotResult
}

/**
 * Finds the earliest uninterrupted slot. Pure function of its inputs.
 *
 * Constraints, each a simple rule:
 *  - `blocked`: hard blocks (sleep, unavailable periods), used as is.
 *  - `commitments`: existing items and calendar events; a buffer is kept around them.
 *  - window: [notBefore, notAfter] (so never in the past, never past the deadline).
 *  - daily cap: scheduled minutes per day (protects free time).
 * A task is never split: the whole duration must fit in one gap.
 */
class SlotFinder(private val settings: Settings) {

    fun find(
        duration: Duration,
        notBefore: LocalDateTime,
        notAfter: LocalDateTime,
        commitments: List<TimeRange>,
        blocked: List<TimeRange>,
    ): SlotResult {
        val inflated = commitments.map { TimeRange(it.start.minus(settings.buffer), it.end.plus(settings.buffer)) }
        val hard = (blocked + inflated).sortedBy { it.start }
        var cursor = roundUp(notBefore)
        while (!cursor.plus(duration).isAfter(notAfter)) {
            val cand = TimeRange(cursor, cursor.plus(duration))
            val hit = hard.firstOrNull { it.overlaps(cand) }
            if (hit != null) { cursor = roundUp(hit.end); continue }
            if (!underDailyCap(cand, commitments)) { cursor = cand.start.toLocalDate().plusDays(1).atStartOfDay(); continue }
            return SlotResult.Found(cand)
        }
        return SlotResult.None
    }

    private fun underDailyCap(c: TimeRange, commitments: List<TimeRange>): Boolean {
        val dayStart = c.start.toLocalDate().atStartOfDay()
        val day = TimeRange(dayStart, dayStart.plusDays(1))
        val load = commitments.sumOf { r ->
            val s = maxDt(r.start, day.start); val e = minDt(r.end, day.end)
            if (e.isAfter(s)) Duration.between(s, e).toMinutes() else 0L
        }
        return load + c.duration.toMinutes() <= settings.dailyCap.toMinutes()
    }

    internal fun roundUp(t: LocalDateTime): LocalDateTime {
        val g = settings.granularityMinutes
        val base = t.truncatedTo(ChronoUnit.MINUTES)
        val r = base.plusMinutes(((g - base.minute % g) % g).toLong())
        return if (r.isBefore(t)) r.plusMinutes(g.toLong()) else r
    }
}
