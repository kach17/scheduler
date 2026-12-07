package sched.core

import java.time.LocalDate
import java.time.LocalDateTime

enum class TriggerKind { REMINDER, DEADLINE_WARNING, FOLLOW_UP }

/** One notification to arm. The alarm layer only needs this list. */
data class Trigger(val itemId: Long, val at: LocalDateTime, val kind: TriggerKind, val occurrence: LocalDate)

/**
 * Derives every trigger time from the items. Call it again after any change, reboot,
 * time-zone change or app update, then re-arm: one function covers all cases.
 *
 * Defaults (one reminder only): appointments `appointmentReminderMinutes` before start,
 * tasks and reminders at their start. Tasks with a deadline also get one deadline warning.
 * Quiet hours delay a trigger to the end of quiet time unless that would pass the item's start.
 */
object ReminderPlanner {

    fun plan(items: List<Item>, now: LocalDateTime, until: LocalDateTime, s: Settings): List<Trigger> {
        val out = ArrayList<Trigger>()
        // Look a bit past `until` so "minutes before" triggers of later items are not missed.
        val lookahead = until.plusDays(1)
        for (item in items) {
            if (item.status != Status.PENDING) continue
            val rules = item.reminders.ifEmpty {
                listOf(ReminderRule(if (item.kind == Kind.APPOINTMENT) s.appointmentReminderMinutes else 0))
            }
            for (occ in item.occurrencesBetween(now.minusDays(1), lookahead)) {
                if (occ.done) continue
                for (r in rules) {
                    val at = occ.range.start.minusMinutes(r.minutesBefore.toLong())
                    add(out, item, at, occ.range.start, TriggerKind.REMINDER, occ.date, now, until, s)
                    if (s.followUpMinutes != null && item.kind != Kind.APPOINTMENT) {
                        add(out, item, at.plusMinutes(s.followUpMinutes.toLong()), occ.range.end.plusMinutes(s.followUpMinutes.toLong()),
                            TriggerKind.FOLLOW_UP, occ.date, now, until, s)
                    }
                }
            }
            val dl = item.deadline
            if (dl != null && item.kind == Kind.TASK) {
                add(out, item, dl.minus(s.deadlineWarning), dl, TriggerKind.DEADLINE_WARNING, dl.toLocalDate(), now, until, s)
            }
        }
        return out.distinct().sortedBy { it.at }
    }

    private fun add(
        out: MutableList<Trigger>, item: Item, rawAt: LocalDateTime, itemStart: LocalDateTime,
        kind: TriggerKind, date: LocalDate, now: LocalDateTime, until: LocalDateTime, s: Settings,
    ) {
        val at = applyQuietHours(rawAt, itemStart, s)
        if (at.isAfter(now) && !at.isAfter(until)) out.add(Trigger(item.id, at, kind, date))
    }

    internal fun applyQuietHours(at: LocalDateTime, itemStart: LocalDateTime, s: Settings): LocalDateTime {
        val from = s.quietFrom ?: return at
        val to = s.quietTo ?: return at
        val t = at.toLocalTime()
        val inQuiet = if (from.isAfter(to)) !t.isBefore(from) || t.isBefore(to) else !t.isBefore(from) && t.isBefore(to)
        if (!inQuiet) return at
        val endDate = if (from.isAfter(to) && !t.isBefore(from)) at.toLocalDate().plusDays(1) else at.toLocalDate()
        val shifted = endDate.atTime(to)
        return if (!shifted.isAfter(itemStart)) shifted else at   // never push past the item itself
    }

    /** Snooze: simply "now + minutes". Dismissing never completes an item. */
    fun snoozeTime(now: LocalDateTime, minutes: Int): LocalDateTime = now.plusMinutes(minutes.toLong())
}
