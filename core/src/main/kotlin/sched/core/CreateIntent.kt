package sched.core

/** Anything that is not a command about something that already exists: a reminder, an appointment or a task. Last in the list. */
internal val CreateIntent = Intent("create", { true }) { create(it) }

private fun create(u: Utterance): Command {
    val t = u.t
    val body = Phrasing.body(t)
    val ex = Extractor.run(body, u.now)
    val (title0, kindWord) = Phrasing.cleanTitle(ex.rest)
    val title = Phrasing.restoreCase(title0, u.text)

    // A reminder, an appointment or a repeating item needs a real time: "morning" gives it a default, marked as assumed.
    fun withPartTime() = if (ex.at.time == null && ex.part != null) ex.at.merge(When(null, ex.part.defaultTime, true)) else ex.at

    if (REMINDER.containsMatchIn(t) || REMINDER.containsMatchIn(body)) return Command.AddReminder(title, withPartTime(), ex.recurrence)

    val isAppointment = Vocab.APPT_WORD.containsMatchIn(t) ||
        (BOOK_VERB.containsMatchIn(t) && ex.at.time != null)
    if (isAppointment) {
        val name = title.ifBlank { (kindWord ?: "appointment").replaceFirstChar { it.uppercase() } }
        return Command.CreateAppointment(name, withPartTime(), ex.duration, ex.recurrence)
    }
    return if (ex.recurrence != null) Command.CreateTask(title, ex.duration, withPartTime(), ex.deadline, ex.recurrence)
    else Command.CreateTask(title, ex.duration, ex.at, ex.deadline, null, ex.part)
}

private val REMINDER = Regex("""^(?:remind me|(?:set|add|make|create|put|new)(?: me)?(?: (?:an?|the|my))?(?: new)? reminder|reminders? (?:to|for|about|that)|(?:don'?t|do not) let me forget)\b""")
private val BOOK_VERB = Regex("""^(?:schedule|book|set up|mark|block|pencil in)\b""")
