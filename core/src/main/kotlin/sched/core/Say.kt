package sched.core

import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime

/**
 * What the core has to tell the person, as a fact and not as words: what was done or would be done, what overlaps, why something
 * cannot be done. The app turns each into a sentence in one place (`Texts.say`), so wording is edited there, a test can check the
 * meaning instead of the English, and the core stays free of any language.
 */
sealed interface Say {
    // ---- what was done, or would be (a proposal's headline, a saved line)
    data class Updated(val title: String) : Say
    /** [day] is set when one day of a repeating item was skipped. */
    data class Skipped(val title: String, val day: LocalDate? = null) : Say
    data class LeftPending(val title: String) : Say
    data class Reschedule(val item: Item) : Say
    data class Add(val item: Item) : Say
    data class Schedule(val item: Item) : Say
    /** [title] may be blank. */
    data class Remind(val title: String, val start: LocalDateTime) : Say
    data class Move(val item: Item) : Say
    data class Remove(val item: Item) : Say
    data class Done(val title: String) : Say
    data class Imported(val count: Int, val source: String) : Say

    // ---- what to watch (warnings) and what to know (notes)
    data class OverlapsItem(val title: String, val range: TimeRange) : Say
    data class OverlapsCalendar(val range: TimeRange) : Say
    data object MovesSeries : Say
    data class UsualDuration(val length: Duration) : Say

    // ---- why it cannot be done
    data object DeadlinePassed : Say
    data object TimePassed : Say
    data object WouldChangeDay : Say
    data class NoItemOnDay(val title: String, val day: LocalDate) : Say
    data class NoUpcoming(val title: String) : Say
    data class NoTime(val title: String) : Say
    data object NothingToExtend : Say

    // ---- why no slot was found
    data class NoSlotOnDay(val length: Duration, val day: LocalDate) : Say
    data object DeadlineTooClose : Say
    data class NoSlotBeforeDeadline(val length: Duration, val deadline: LocalDateTime) : Say
    data class NoSlotWithinDays(val length: Duration, val days: Long) : Say
    data class NoSlotWithinHours(val length: Duration, val hours: Long) : Say
}
