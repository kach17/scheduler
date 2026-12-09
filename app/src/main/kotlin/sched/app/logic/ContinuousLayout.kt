package sched.app.logic

import sched.core.Fmt
import sched.core.Occurrence
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

data class DayHeader(val topDp: Float, val date: LocalDate, val title: String)
data class HourMark(val topDp: Float, val label: String)
data class PlacedBlock(val occ: Occurrence, val topDp: Float, val heightDp: Float, val lane: Int)
/** One day's visible stretch of the timeline, so a tap can be turned back into a time. */
data class DayBody(val date: LocalDate, val topDp: Float, val startMin: Int, val endMin: Int)
data class NightBand(val topDp: Float, val heightDp: Float)
data class Continuous(
    val headers: List<DayHeader>,
    val hours: List<HourMark>,
    val blocks: List<PlacedBlock>,
    val nights: List<NightBand>,
    val totalDp: Float,
    val nowDp: Float,
    val bodies: List<DayBody> = emptyList(),
)

/**
 * One continuous vertical timeline across several days. Each day shows only its waking hours
 * (the sleep gap is a short night band), so scrolling down is simply "later". No day picker needed.
 * Pure and unit-checked; the UI only draws what this returns.
 */
object ContinuousLayout {
    const val DP_PER_MIN = 1.5f
    const val HEADER_DP = 56f
    const val NIGHT_DP = 72f
    const val MIN_BLOCK_DP = 64f
    const val BOTTOM_PAD_DP = 24f

    fun title(date: LocalDate, today: LocalDate): String = when (date) {
        today -> "Today"
        today.plusDays(1) -> "Tomorrow"
        else -> Fmt.day(date)
    }

    /** `anchor` is the first day shown (today unless the person jumped elsewhere); the now-line and the trimmed morning belong to today only. */
    fun build(now: LocalDateTime, entries: List<Occurrence>, days: Int, wake: LocalTime, sleep: LocalTime, anchor: LocalDate = now.toLocalDate()): Continuous {
        val today = now.toLocalDate()
        val wakeMin = wake.hour * 60 + wake.minute
        var sleepMin = sleep.hour * 60 + sleep.minute
        if (sleepMin <= wakeMin + 120) sleepMin = 23 * 60          // not a usable sleep window: assume 23:00
        val nowMin = now.hour * 60 + now.minute

        val headers = ArrayList<DayHeader>(); val hours = ArrayList<HourMark>()
        val blocks = ArrayList<PlacedBlock>(); val nights = ArrayList<NightBand>(); val bodies = ArrayList<DayBody>()
        var y = 0f; var nowDp = 0f

        for (i in 0 until days) {
            val date = anchor.plusDays(i.toLong())
            headers.add(DayHeader(y, date, title(date, today))); y += HEADER_DP

            var startMin = wakeMin
            if (date == today) startMin = minOf(maxOf(wakeMin, (nowMin - 45) / 15 * 15), sleepMin - 60)
            val bodyTop = y
            val bodyH = (sleepMin - startMin) * DP_PER_MIN
            bodies.add(DayBody(date, bodyTop, startMin, sleepMin))

            var h = (startMin + 59) / 60 * 60
            while (h <= sleepMin) { hours.add(HourMark(bodyTop + (h - startMin) * DP_PER_MIN, Fmt.time(LocalTime.of(h / 60, 0)))); h += 60 }

            val dayStart = date.atStartOfDay()
            val laneEnds = ArrayList<Float>()
            for (o in entries.filter { it.range.start.toLocalDate() == date }.sortedBy { it.range.start }) {
                val sMin = Duration.between(dayStart, o.range.start).toMinutes().toInt()
                val rawEnd = Duration.between(dayStart, o.range.end).toMinutes().toInt()
                val eMin = minOf(rawEnd, sleepMin)
                val zero = rawEnd == sMin
                if (zero) { if (sMin < startMin || sMin > sleepMin) continue }
                else if (eMin <= startMin || sMin >= sleepMin) continue
                val s = maxOf(sMin, startMin)
                val top = bodyTop + (s - startMin) * DP_PER_MIN
                val height = maxOf((eMin - s) * DP_PER_MIN, MIN_BLOCK_DP)
                var lane = laneEnds.indexOfFirst { it <= top }
                if (lane < 0) { laneEnds.add(top + height); lane = laneEnds.size - 1 } else laneEnds[lane] = top + height
                blocks.add(PlacedBlock(o, top, height, lane))
            }
            if (date == today) nowDp = bodyTop + minOf(maxOf(nowMin - startMin, 0), sleepMin - startMin) * DP_PER_MIN
            y = bodyTop + bodyH
            if (i < days - 1) { nights.add(NightBand(y, NIGHT_DP)); y += NIGHT_DP }
        }
        return Continuous(headers, hours, blocks, nights, y + BOTTOM_PAD_DP, nowDp, bodies)
    }

    /** Taps land on a quarter hour. */
    const val SNAP_MIN = 15

    /** The time under a tap at this height, rounded down to a quarter hour; null outside the waking hours or in the past. */
    fun timeAt(c: Continuous, yDp: Float, now: LocalDateTime): LocalDateTime? {
        val b = c.bodies.firstOrNull { yDp >= it.topDp && yDp < it.topDp + (it.endMin - it.startMin) * DP_PER_MIN } ?: return null
        val min = b.startMin + ((yDp - b.topDp) / DP_PER_MIN).toInt() / SNAP_MIN * SNAP_MIN
        val tapped = b.date.atStartOfDay().plusMinutes(min.toLong())
        val sinceMidnight = now.hour * 60 + now.minute
        val nextQuarter = now.toLocalDate().atStartOfDay().plusMinutes(((sinceMidnight + SNAP_MIN - 1) / SNAP_MIN * SNAP_MIN).toLong())
        return when {
            !tapped.isBefore(nextQuarter) -> tapped
            tapped.plusMinutes(SNAP_MIN.toLong()).isAfter(now) -> nextQuarter      // the quarter hour we are inside: start at the next one
            else -> null
        }
    }

    /** Where a moment sits on the timeline, or null when it falls in a sleeping stretch or off the window. */
    fun topOf(c: Continuous, at: LocalDateTime): Float? {
        val b = c.bodies.firstOrNull { it.date == at.toLocalDate() } ?: return null
        val min = at.hour * 60 + at.minute
        return if (min < b.startMin || min >= b.endMin) null else b.topDp + (min - b.startMin) * DP_PER_MIN
    }

    /** Which day heading applies at this scroll offset. */
    fun dayAt(c: Continuous, offsetDp: Float): DayHeader =
        c.headers.lastOrNull { it.topDp <= offsetDp + HEADER_DP } ?: c.headers.first()
}
