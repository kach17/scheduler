package sched.app.presentation

import sched.core.Fmt
import sched.app.logic.NowStatus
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
    const val OK = "OK"
    const val LOOK_FURTHER = "Look further"
    const val NO_SLOT_TITLE = "No free time found"
    const val DONE = "Done"
    const val MOVE = "Move"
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
    const val BACK = "Back"
    const val TYPE = "Type"
    const val TALK = "Hold to talk"
    const val TOMORROW = "Tomorrow"
    const val RELEASE_TO_SEND = "Release to send"
    const val HEARING = "…"
    const val LISTENING = "Listening…"
    const val TYPE_IT = "Type it"
    const val CAPTURE_DROPPED = "Didn't catch that. Nothing saved."
    const val UNDO = "Undo"
    const val NOW = "Now"
    const val TODAY = "Today"
    const val PREVIOUS_MONTH = "Previous month"
    const val NEXT_MONTH = "Next month"
    /** The chip that brings you back: "Now" while looking at today, "Today" from any other day. */
    fun backChip(anchorIsToday: Boolean) = if (anchorIsToday) NOW else TODAY
    const val CANCEL = "Cancel"
    const val NEXT = "Next"
    const val BEDTIME = "Bedtime"
    const val WAKE_UP = "Wake-up"
    const val SLEEP = "Sleep"
    const val GAP_TITLE = "Gap between things"
    const val GAP_HELP = "Space kept free around each item."
    const val SECTION_SETUP = "Setup"
    const val SETUP_VOICE = "Voice"
    const val SETUP_REMINDERS = "Reminders"
    const val SETUP_MIC_OFF = "Microphone is off"
    const val SETUP_SPEECH_OFF = "Speech service isn't ready"
    const val SETUP_NOTIFICATIONS_OFF = "Notifications are off"
    const val SETUP_ALARMS_OFF = "Exact alarms are off"
    const val NEEDS_ATTENTION = "Needs attention"
    const val SETUP_ON = "On"
    const val SET_UP = "Set up"
    const val REMINDERS_SILENT = "That reminder won't sound: notifications are off."
    const val SECTION_DAY = "Day"
    const val SECTION_LOOK = "Look"
    const val THEME_TITLE = "Theme"
    const val COUNTDOWN_TITLE = "Countdown"
    const val COUNTDOWN_HELP = "“in 25 min” on what's next"
    const val SECTION_VOICE = "Voice"
    const val SECTION_CALENDAR = "Calendar"
    const val SPOKEN_REPLIES = "Spoken replies"
    const val SPOKEN_REPLIES_HELP = "After you speak a command"
    const val IMPORT_ROW = "Import a calendar file"
    const val IMPORT_ROW_HELP = "An .ics file from your files or email"
    const val IMPORT_TITLE = "Calendar file"
    const val ON_THIS_PHONE = "Everything stays on this phone."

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

    /** What the home-screen widget shows: a small label and one line. Absolute times, because it cannot refresh every minute. */
    data class WidgetText(val label: String, val line: String)

    fun widget(s: NowStatus, now: LocalDateTime): WidgetText = when (s) {
        NowStatus.Clear -> WidgetText("Today", NOTHING_PLANNED.trimEnd('.'))
        is NowStatus.Running -> WidgetText("Now · until ${Fmt.time(now.plus(s.left))}", s.title)
        is NowStatus.Upcoming ->
            if (s.until.isZero) WidgetText("Now", s.title)
            else WidgetText("Next", "${s.title} ${Fmt.time(now.plus(s.until))}")
    }

    /** "45 min", "2 h", "1 h 20 min". */
    fun length(d: Duration): String = Fmt.dur(d)
}
