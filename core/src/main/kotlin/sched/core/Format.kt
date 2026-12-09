package sched.core

import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/** The one place that turns days, times and lengths into text. The core and the app both use it, so "16:00" and "1 h 20 min" are written one way everywhere. */
object Fmt {
    private val dayFmt = DateTimeFormatter.ofPattern("EEE d MMM", Locale.ENGLISH)
    private val time24 = DateTimeFormatter.ofPattern("HH:mm", Locale.ENGLISH)
    private val time12 = DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH)

    /** Whether to write "16:00" or "4:00 PM". The app points this at the phone's clock setting; the core defaults to 24-hour. */
    @Volatile var use24Hour: () -> Boolean = { true }
    private fun timeFmt() = if (use24Hour()) time24 else time12

    fun day(d: LocalDate): String = dayFmt.format(d)
    fun time(t: LocalTime): String = timeFmt().format(t)
    fun time(t: LocalDateTime): String = timeFmt().format(t)

    /** "45 min", "2 h", "1 h 20 min". Never "0 min". */
    fun dur(d: Duration): String {
        val m = maxOf(d.toMinutes(), 1)
        return when {
            m < 60 -> "$m min"
            m % 60 == 0L -> "${m / 60} h"
            else -> "${m / 60} h ${m % 60} min"
        }
    }

    fun describe(i: Item): String {
        val s = i.start ?: return i.title
        val e = i.end
        val base = if (e == null || e == s) "${i.title}, ${day(s.toLocalDate())} ${time(s)}"
        else "${i.title}, ${day(s.toLocalDate())} ${time(s)}-${time(e)} (${dur(Duration.between(s, e))})"
        return if (i.recurrence != null) "$base, repeating" else base
    }
}
