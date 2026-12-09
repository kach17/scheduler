package sched.app.presentation

import sched.core.Fmt
import sched.core.Kind
import sched.core.Say
import sched.core.Slot
import sched.core.TimeRange
import sched.app.logic.ContinuousLayout
import sched.app.logic.NowStatus
import sched.app.logic.StatusLine
import sched.core.Occurrence
import java.time.Duration
import java.time.LocalDateTime

/**
 * Every sentence the app says or shows that is built in code lives here, in one place, so the wording
 * (plain facts, no pressure, no shame) can be reviewed and later moved to string resources in one step.
 */
object Texts {
    const val VOICE_UNAVAILABLE = "Voice isn't set up yet. You can type instead."
    const val VOICE_FAILED = "Voice isn't working right now. You can type instead."
    const val HOLD_HINT = "Hold the mic, say it, then let go."
    const val NOTHING_PLANNED = "Nothing planned."
    const val EMPTY_HINT = "Hold the mic and say what is coming up, or tap a time."
    const val NO_TASKS = "No tasks waiting."
    const val SCHEDULE = "Schedule"
    const val TASKS = "Tasks"
    const val WHICH_ONE = "Which one?"
    const val NOT_UNDERSTOOD_SPOKEN = "I didn't catch that."
    const val NOT_UNDERSTOOD = "I didn't catch that. Try: \"Dentist appointment tomorrow at 3\"."
    const val NOTHING_TO_EXTEND = "Nothing to look further for."
    const val YES_NO_HINT = "Hold the mic and say yes or no."
    const val FILE_UNREADABLE = "I couldn't read that file."
    const val ALL_CLEAR = ""
    const val TYPE_HINT = "Type it, e.g. Dentist appointment tomorrow at 3"

    // Buttons and sheet copy. Kept here so wording is edited in one place and checked by tests.
    const val CONFIRM = "Confirm"
    const val NOT_NOW = "Not now"
    const val CLOSE = "Close"
    const val SEND = "Send"
    const val MARK_DONE = "Mark done"
    const val LOOK_FURTHER = "Look further"
    const val NO_SLOT_TITLE = "No free time found"
    const val DONE = "Done"
    const val MORE_OPTIONS = "More options"
    const val SAVE = "Save"
    const val DELETE = "Delete"
    const val REPEAT = "Repeat"
    const val REMIND_ME = "Remind me"
    const val UNTITLED = "Reminder"
    const val MISSED_TITLE = "Still on your list"
    const val MISSED_BODY = "This didn't get done. What would you like to do?"
    const val NEW_TIME = "New time"
    const val LET_IT_GO = "Let it go"
    const val KEEP = "Keep"
    const val SETTINGS = "Settings"
    const val CHOOSE_DATE = "Choose a date"
    const val SETTINGS_ATTENTION = "Settings, needs attention"
    const val WENT_WRONG = "Something went wrong. Please try again."
    const val BACK = "Back"
    const val TYPE = "Type"
    const val TALK = "Hold to talk"
    const val TOMORROW = "Tomorrow"
    const val RELEASE_TO_SEND = "Release to send · slide away to cancel"
    const val HEARING = "…"
    const val LISTENING = "Listening…"
    const val TYPE_IT = "Type it"
    const val CAPTURE_DROPPED = "Didn't catch that. Nothing saved."
    const val UNDO = "Undo"
    const val RESTORE = "Restore"
    const val DISCARDED = "Changes discarded"
    const val TITLE_FIELD = "Title"
    const val DATE_ROW = "Date"
    const val TIME_ROW = "Time"
    const val ADD = "Add"
    const val NEW_EVENT = "New event"
    const val EDIT_EVENT = "Edit event"
    const val START_TIME = "Starts"
    const val END_TIME = "Ends"
    const val NOW = "Now"
    const val TODAY = "Today"
    const val PREVIOUS_MONTH = "Previous month"
    const val NEXT_MONTH = "Next month"
    /** The chip that brings you back: "Now" while looking at today, "Today" from any other day. */
    /** A day in the month, said in full: "Wednesday, 9 December 2026, 2 items". */
    fun dayDescription(date: java.time.LocalDate, count: Int): String {
        val day = java.time.format.DateTimeFormatter.ofLocalizedDate(java.time.format.FormatStyle.FULL).format(date)
        return when (count) { 0 -> day; 1 -> "$day, 1 item"; else -> "$day, $count items" }
    }

    fun backChip(anchorIsToday: Boolean) = if (anchorIsToday) NOW else TODAY
    const val CANCEL = "Cancel"
    const val NEXT = "Next"
    const val BEDTIME = "Bedtime"
    const val WAKE_UP = "Wake-up"
    const val SLEEP = "Sleep hours"
    const val SECTION_LOOK = "Look"
    const val THEME_TITLE = "Theme"
    const val SPACING = "Spacing"
    const val SECTION_PLANNING = "Planning"
    const val SPACING_HELP = "Space kept free around each item."
    const val SECTION_SETUP = "Setup"
    const val SETUP_VOICE = "Voice"
    const val SETUP_REMINDERS = "Reminders"
    const val SETUP_MIC_OFF = "Microphone is off"
    const val SETUP_SPEECH_OFF = "Speech service isn't ready"
    const val SETUP_NOTIFICATIONS_OFF = "Notifications are off"
    const val SETUP_ALARMS_OFF = "Exact alarms are off"
    const val NEEDS_ATTENTION = "Needs attention"
    const val SET_UP = "Set up"
    const val REMINDERS_SILENT = "That reminder won't sound: notifications are off."
    const val SECTION_VOICE = "Voice"
    const val SECTION_CALENDAR = "Calendar"
    const val SPOKEN_REPLIES = "Spoken replies"
    const val SPOKEN_REPLIES_HELP = "After you speak a command"
    const val IMPORT_ROW = "Import a calendar file"
    const val IMPORT_ROW_HELP = "An .ics file from your files or email"
    const val IMPORT_TITLE = "Calendar file"
    const val ON_THIS_PHONE = "Everything stays on this phone."

    /** The question the app asks for a missing piece: the same words on the sheet and aloud. */
    fun question(slot: Slot): String = when (slot) {
        Slot.WHEN -> "When?"
        Slot.TIME -> "At what time?"
        Slot.TITLE -> "What is it called?"
        Slot.TARGET -> WHICH_ONE
    }

    /** What the core says, in words. The one place its facts become sentences. */
    fun say(s: Say): String = when (s) {
        is Say.Updated -> "Updated ${s.title}"
        is Say.Skipped -> if (s.day != null) "Skipped: ${s.title} · ${Fmt.day(s.day!!)}" else "Skipped: ${s.title}"
        is Say.LeftPending -> "Left pending: ${s.title}"
        is Say.Reschedule -> "Reschedule: ${Fmt.describe(s.item)}"
        is Say.Add -> "Add: ${Fmt.describe(s.item)}"
        is Say.Schedule -> "Schedule: ${Fmt.describe(s.item)}"
        is Say.Remind -> "Remind: ${s.title.ifBlank { UNTITLED }} at ${Fmt.day(s.start.toLocalDate())} ${Fmt.time(s.start.toLocalTime())}"
        is Say.Move -> "Move: ${Fmt.describe(s.item)}"
        is Say.Remove -> (if (s.item.kind == Kind.TASK) "Delete task" else "Cancel") + ": ${Fmt.describe(s.item)}"
        is Say.Done -> "Done: ${s.title}"
        is Say.Imported -> imported(s.count, s.source)
        is Say.OverlapsItem -> "Overlaps with ${s.title} (${span(s.range)})"
        is Say.OverlapsCalendar -> "Overlaps with a calendar event (${span(s.range)})"
        Say.MovesSeries -> "This moves the whole series."
        is Say.UsualDuration -> "Using your usual duration: ${Fmt.dur(s.length)}."
        Say.DeadlinePassed -> "That deadline has already passed."
        Say.TimePassed -> "That time has already passed."
        Say.WouldChangeDay -> "That would move it to another day. Say the day instead."
        is Say.NoItemOnDay -> "No ${s.title} on ${Fmt.day(s.day)}."
        is Say.NoUpcoming -> "No upcoming ${s.title} to skip."
        is Say.NoTime -> "${s.title} has no time to move."
        Say.NothingToExtend -> NOTHING_TO_EXTEND
        is Say.NoSlotOnDay -> "No free ${Fmt.dur(s.length)} slot on ${Fmt.day(s.day)}."
        Say.DeadlineTooClose -> "The deadline is too close: the earliest possible start is already at or after it."
        is Say.NoSlotBeforeDeadline -> "No free ${Fmt.dur(s.length)} slot before the deadline (${Fmt.day(s.deadline.toLocalDate())} ${Fmt.time(s.deadline.toLocalTime())})."
        is Say.NoSlotWithinDays -> "No free ${Fmt.dur(s.length)} slot in the next ${s.days} days."
        is Say.NoSlotWithinHours -> "No free ${Fmt.dur(s.length)} slot in the next ${s.hours} hours."
    }

    private fun span(r: TimeRange) = "${Fmt.time(r.start.toLocalTime())}-${Fmt.time(r.end.toLocalTime())}"

    fun stillOnList(n: Int) = "$n still on your list"
    fun addCount(n: Int) = "Add $n"

    fun notFound(target: String) = "I couldn't find \"$target\"."
    fun imported(count: Int, from: String) = "Added $count from $from"
    fun newEvents(n: Int) = if (n == 1) "1 new event" else "$n new events"
    fun alreadyHere(n: Int) = if (n == 1) "1 is already here" else "$n are already here"

    /** The one quiet line under the date: "Dentist · 50 min left", "Dentist in 10 min", or nothing. */
    fun caption(s: NowStatus): String = when (s) {
        NowStatus.Clear -> ALL_CLEAR
        is NowStatus.Running -> "${s.title} · ${countdown(s)}"
        is NowStatus.Upcoming -> if (s.until.isZero) "${s.title} now" else "${s.title} in ${length(s.until)}"
    }

    /** Beyond this, "in 5 h" is not helpful: the clock time says more. */
    private val COUNTDOWN_REACH = Duration.ofHours(3)

    /** Short, for the highlighted block: "20 min left", "in 25 min", "now", or nothing when it is far off. */
    fun countdown(s: NowStatus): String? = when (s) {
        NowStatus.Clear -> null
        is NowStatus.Running -> "${length(s.left)} left"
        is NowStatus.Upcoming -> when {
            s.until.isZero -> "now"
            s.until > COUNTDOWN_REACH -> null
            else -> "in ${length(s.until)}"
        }
    }

    // ---- reminder notifications
    const val REMINDER = "Reminder"
    fun snooze(minutes: Int) = "Snooze $minutes min"
    fun dueAt(deadline: LocalDateTime?) = deadline?.let { "Due ${Fmt.time(it)}" } ?: "Due soon"
    fun startsIn(minutes: Long, at: LocalDateTime) = "In ${maxOf(minutes, 1)} min, at ${Fmt.time(at)}"

    // ---- dates, said once: the screens never format a date themselves
    private val dayTitleFmt = java.time.format.DateTimeFormatter.ofPattern("EEEE d MMMM")
    private val monthTitleFmt = java.time.format.DateTimeFormatter.ofPattern("LLLL yyyy")
    /** "Wednesday 9 December": the title over the timeline. */
    fun dayTitle(date: java.time.LocalDate): String = dayTitleFmt.withLocale(java.util.Locale.getDefault()).format(date)
    /** "December 2026": the month's title. */
    fun monthTitle(month: java.time.YearMonth): String =
        monthTitleFmt.withLocale(java.util.Locale.getDefault()).format(month).replaceFirstChar { it.uppercase() }
    /** "M": the column head of a weekday in the month. */
    fun weekdayInitial(day: java.time.DayOfWeek): String = day.getDisplayName(java.time.format.TextStyle.NARROW, java.util.Locale.getDefault())
    /** "Thursday". */
    fun weekdayName(day: java.time.DayOfWeek): String = day.getDisplayName(java.time.format.TextStyle.FULL, java.util.Locale.getDefault())

    // ---- timeline
    fun dayBegins(day: String) = "$day begins"

    // ---- first run: three screens, one place for their words
    data class FirstRunText(val title: String, val body: String, val primary: String, val secondary: String? = null)
    val FIRST_MIC = FirstRunText("Hold to talk", "Hold the mic, say it, let go. Your voice is understood on this phone and never leaves it.", "Allow microphone")
    val FIRST_PACK = FirstRunText("Voice is not available", "This phone has no speech recognition set up, so voice is off. You can still type everything. Installing the offline English pack in the phone's speech settings turns voice on.", "Add the language pack", "Type instead")
    val FIRST_REMINDERS = FirstRunText("Reminders on time", "Allow notifications and exact alarms so a reminder arrives when it should, even in Airplane Mode.", "Allow reminders", "Not now")


    /** "16:00", "Tomorrow 16:00", "Fri 11 Dec 16:00": the shortest wording that is still unambiguous. */
    fun at(start: LocalDateTime, now: LocalDateTime): String {
        val time = Fmt.time(start)
        return when (start.toLocalDate()) {
            now.toLocalDate() -> time
            now.toLocalDate().plusDays(1) -> "Tomorrow $time"
            else -> "${Fmt.day(start.toLocalDate())} $time"
        }
    }

    /** The line the capture overlay shows after saving: "Saved · Call mom · 16:00". */
    fun saved(title: String, whenText: String? = null) =
        if (whenText == null) "Saved · $title" else "Saved · $title · $whenText"

    /** Short spoken answer to "what's next?": one sentence, absolute times. */
    fun spokenNext(s: NowStatus, now: LocalDateTime): String = when (s) {
        NowStatus.Clear -> NOTHING_PLANNED
        is NowStatus.Running -> "${s.title} until ${Fmt.time(now.plus(s.left))}"
        is NowStatus.Upcoming -> if (s.until.isZero) "${s.title} now" else "${s.title} at ${Fmt.time(now.plus(s.until))}"
    }

    // ---- home-screen widget. Absolute times, because it cannot refresh every minute.
    const val WIDGET_TODAY = "Today"
    const val NOTHING_PLANNED_SHORT = "Nothing planned"

    /** The small line above an item's title: "Now · until 10:00", "15:00", "Tomorrow 09:00", "Thu 10:00". */
    fun widgetLabel(o: Occurrence, now: LocalDateTime): String = when {
        StatusLine.isRunning(o, now) -> "Now · until ${Fmt.time(o.range.end)}"
        !o.range.start.isAfter(now) -> "Now"
        o.range.start.toLocalDate() == now.toLocalDate() -> Fmt.time(o.range.start)
        else -> "${ContinuousLayout.title(o.range.start.toLocalDate(), now.toLocalDate())} ${Fmt.time(o.range.start)}"
    }

    /** "45 min", "2 h", "1 h 20 min". */
    fun length(d: Duration): String = Fmt.dur(d)
}
