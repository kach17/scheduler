package sched.app.presentation

import sched.app.logic.NowStatus
import java.time.Duration

/**
 * Every sentence the app says or shows that is built in code lives here, in one place, so the wording
 * (plain facts, no pressure, no shame) can be reviewed and later moved to string resources in one step.
 */
object Texts {
    const val VOICE_UNAVAILABLE = "Voice isn't available on this phone. You can type instead."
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
    const val UNDO = "Undo"
    const val NOW = "Now"
    const val CANCEL = "Cancel"
    const val NEXT = "Next"
    const val BEDTIME = "Bedtime"
    const val WAKE_UP = "Wake-up"
    const val SLEEP = "Sleep"
    const val GAP_TITLE = "Gap between things"
    const val GAP_HELP = "Space kept free around each item."
    const val SECTION_DAY = "Day"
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
        is NowStatus.Running -> "${s.title} · ${length(s.left)} left"
        is NowStatus.Upcoming -> if (s.until.isZero) "${s.title} now" else "${s.title} in ${length(s.until)}"
    }

    /** "45 min", "2 h", "1 h 20 min". */
    fun length(d: Duration): String {
        val m = maxOf(d.toMinutes(), 1)
        return when {
            m < 60 -> "$m min"
            m % 60 == 0L -> "${m / 60} h"
            else -> "${m / 60} h ${m % 60} min"
        }
    }
}
