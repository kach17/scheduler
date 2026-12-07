package sched.app.logic

import sched.core.*
import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime

/** Plain-text encoding of the Item fields that Room can't store directly. Pure Kotlin, so it is unit-checked. */
object Codec {
    fun dt(v: LocalDateTime?): String? = v?.toString()
    fun dt(s: String?): LocalDateTime? = s?.let(LocalDateTime::parse)

    fun dates(v: Set<LocalDate>): String = v.sorted().joinToString(",")
    fun dates(s: String): Set<LocalDate> = s.split(',').filter { it.isNotBlank() }.map(LocalDate::parse).toSet()

    fun reminders(v: List<ReminderRule>): String = v.joinToString(",") { it.minutesBefore.toString() }
    fun reminders(s: String): List<ReminderRule> =
        s.split(',').filter { it.isNotBlank() }.map { ReminderRule(it.toInt()) }

    fun weekdays(v: Set<DayOfWeek>): String = v.sorted().joinToString(",") { it.name }
    fun weekdays(s: String): Set<DayOfWeek> = s.split(',').filter { it.isNotBlank() }.map(DayOfWeek::valueOf).toSet()

    fun minutes(v: Duration?): Long? = v?.toMinutes()
    fun minutes(m: Long?): Duration? = m?.let(Duration::ofMinutes)
}
