package sched.app.presentation

import sched.core.*
import java.time.LocalDateTime

/** Anything shown as one option in a joined button group. */
interface Labeled { val label: String }

/** How often an item repeats. Knows how to read itself from an item and how to build the core value. */
enum class RepeatChoice(override val label: String) : Labeled {
    NEVER("Never"), DAILY("Daily"), WEEKLY("Weekly"), MONTHLY("Monthly");

    fun recurrence(start: LocalDateTime?): Recurrence? = when (this) {
        NEVER -> null
        DAILY -> Recurrence(Freq.DAILY)
        WEEKLY -> Recurrence(Freq.WEEKLY, 1, setOfNotNull(start?.dayOfWeek))
        MONTHLY -> Recurrence(Freq.MONTHLY)
    }

    companion object {
        fun of(item: Item): RepeatChoice = when (item.recurrence?.freq) {
            null -> NEVER; Freq.DAILY -> DAILY; Freq.WEEKLY -> WEEKLY; Freq.MONTHLY -> MONTHLY
        }
    }
}

/** How long before the start a reminder arrives. */
enum class RemindChoice(override val label: String, val minutes: Int) : Labeled {
    AT_TIME("At time", 0), TEN_MIN("10 min", 10), ONE_HOUR("1 hour", 60), ONE_DAY("1 day", 1440);

    companion object {
        /** What the item has now; if it has nothing set, appointments get 10 minutes and everything else is at the time. */
        fun of(item: Item): RemindChoice =
            item.reminders.firstOrNull()?.let { r -> entries.firstOrNull { it.minutes == r.minutesBefore } }
                ?: if (item.kind == Kind.APPOINTMENT) TEN_MIN else AT_TIME
    }
}

/** Free gap kept around items. */
enum class GapChoice(val minutes: Int) : Labeled {
    FIVE(5), TEN(10), FIFTEEN(15), TWENTY(20);

    override val label: String get() = "$minutes min"

    companion object { fun of(minutes: Int): GapChoice = entries.firstOrNull { it.minutes == minutes } ?: TEN }
}

/** Light, dark, or whatever the phone is set to. */
enum class ThemeChoice(override val label: String) : Labeled {
    SYSTEM("System"), LIGHT("Light"), DARK("Dark");

    fun dark(systemIsDark: Boolean): Boolean = when (this) { SYSTEM -> systemIsDark; LIGHT -> false; DARK -> true }

    companion object { fun named(name: String?): ThemeChoice = entries.firstOrNull { it.name == name } ?: SYSTEM }
}
