package sched.core

internal val RescheduleIntent = Intent("reschedule", { RESCHEDULE_TO.containsMatchIn(it.t) || RESCHEDULE.containsMatchIn(it.t) }) { u ->
    RESCHEDULE_TO.find(u.t)?.let { m ->
        Command.Reschedule(m.groupValues[1].trim(), Extractor.reply(m.groupValues[2], u.now).at)
    } ?: RESCHEDULE.find(u.t)?.let { Command.Reschedule(it.groupValues[1].trim(), When()) }
}

private val RESCHEDULE_TO = Regex("""^(?:move|reschedule|postpone|push|shift|change)\s+(.+?)\s+(?:to|until|till|for|onto)\s+(.+)$""")
private val RESCHEDULE = Regex("""^(?:move|reschedule|postpone)\s+(.+)$""")
