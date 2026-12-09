package sched.app.logic

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.TemporalAdjusters

data class MonthCell(val date: LocalDate, val inMonth: Boolean, val past: Boolean, val today: Boolean, val dots: Int, val count: Int = 0)

/** The month overlay as plain data: whole weeks, how busy each day is, which days are behind us. */
object MonthGrid {
    /** 0 = nothing, then 1, 2 or 3 dots. Three is "a lot"; more detail belongs on the timeline. */
    fun dots(count: Int): Int = when { count <= 0 -> 0; count == 1 -> 1; count <= 3 -> 2; else -> 3 }

    fun cells(month: YearMonth, today: LocalDate, first: DayOfWeek, load: Map<LocalDate, Int>): List<MonthCell> {
        val start = month.atDay(1).with(TemporalAdjusters.previousOrSame(first))
        val end = month.atEndOfMonth().with(TemporalAdjusters.nextOrSame(first.minus(1)))
        return generateSequence(start) { it.plusDays(1) }.takeWhile { !it.isAfter(end) }
            .map { MonthCell(it, YearMonth.from(it) == month, it.isBefore(today), it == today, dots(load[it] ?: 0), load[it] ?: 0) }.toList()
    }

    fun weekdays(first: DayOfWeek): List<DayOfWeek> = (0L..6L).map { first.plus(it) }
}
