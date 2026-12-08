package sched.core

import java.time.Duration
import java.time.LocalDate

/** What the parser can still be missing before a command can be acted on. */
enum class Slot { TITLE, TARGET, WHEN, TIME }

enum class QueryScope { SCHEDULE, PENDING_TASKS, NEXT }

/** Typed result of parsing. Knows nothing about storage, the clock or Android. */
sealed interface Command {
    fun missing(): List<Slot> = emptyList()

    /** The same command about a different item; commands that name no item are unchanged. */
    fun withTarget(target: String): Command = this

    data class CreateAppointment(
        val title: String, val at: When, val duration: Duration?, val recurrence: Recurrence?,
    ) : Command {
        override fun missing() = buildList { if (at.time == null) add(if (at.date == null) Slot.WHEN else Slot.TIME) }
    }

    /** Flexible task (no `at`), or a task at a fixed time. Recurring tasks need a time of day. */
    data class CreateTask(
        val title: String, val duration: Duration?, val at: When, val deadline: When?, val recurrence: Recurrence?,
        /** "tomorrow morning": place inside this window instead of at a fixed time. */
        val part: DayPart? = null,
    ) : Command {
        override fun missing() = buildList {
            if (title.isBlank()) add(Slot.TITLE)
            if (recurrence != null && at.time == null) add(Slot.TIME)
        }
    }

    data class AddReminder(val title: String, val at: When, val recurrence: Recurrence?) : Command {
        override fun missing() = buildList {
            if (title.isBlank()) add(Slot.TITLE)
            if (at.time == null) add(if (at.date == null) Slot.WHEN else Slot.TIME)
        }
    }

    data class Reschedule(val target: String, val at: When) : Command {
        override fun withTarget(target: String) = copy(target = target)
        override fun missing() = buildList {
            if (target.isBlank()) add(Slot.TARGET)
            if (at.isEmpty) add(Slot.WHEN)
        }
    }

    data class Cancel(val target: String) : Command {
        override fun withTarget(target: String) = copy(target = target)
        override fun missing() = if (target.isBlank()) listOf(Slot.TARGET) else emptyList()
    }

    data class Complete(val target: String) : Command {
        override fun withTarget(target: String) = copy(target = target)
        override fun missing() = if (target.isBlank()) listOf(Slot.TARGET) else emptyList()
    }

    /** Skip one occurrence (recurring) or leave an item out (single). `date` null = the next one. */
    data class Skip(val target: String, val date: LocalDate?) : Command {
        override fun withTarget(target: String) = copy(target = target)
        override fun missing() = if (target.isBlank()) listOf(Slot.TARGET) else emptyList()
    }

    /** Move an existing item by an amount: positive = later, negative = earlier. */
    data class Shift(val target: String, val minutes: Int) : Command {
        override fun withTarget(target: String) = copy(target = target)
        override fun missing() = if (target.isBlank()) listOf(Slot.TARGET) else emptyList()
    }

    data class Query(val scope: QueryScope, val range: TimeRange) : Command
    data class Unknown(val text: String) : Command
}
