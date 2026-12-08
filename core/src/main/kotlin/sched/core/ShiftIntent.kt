package sched.core

/** "push the meeting back 30 minutes", "delay X by an hour", "move X 15 minutes earlier". Direction words only where unambiguous. */
internal val ShiftIntent = Intent("shift", { parseShift(it.t) != null }) { parseShift(it.t) }

private fun parseShift(t: String): Command.Shift? {
    fun amount(s: String) = findDuration(s)?.value?.toMinutes()?.toInt()
    SHIFT_LATER.find(t)?.let { m -> amount(m.groupValues[2])?.let { return Command.Shift(m.groupValues[1].trim(), it) } }
    SHIFT_DELAY.find(t)?.let { m -> amount(m.groupValues[2])?.let { return Command.Shift(m.groupValues[1].trim(), it) } }
    SHIFT_EARLIER.find(t)?.let { m -> amount(m.groupValues[2])?.let { return Command.Shift(m.groupValues[1].trim(), -it) } }
    SHIFT_PULL.find(t)?.let { m -> amount(m.groupValues[2])?.let { return Command.Shift(m.groupValues[1].trim(), -it) } }
    SHIFT_DIR.find(t)?.let { m ->
        val d = findDuration(m.groupValues[1]) ?: return@let
        val target = m.groupValues[1].replaceRange(d.range, " ").squeeze()
        val mins = d.value.toMinutes().toInt()
        return Command.Shift(target, if (m.groupValues[2] == "earlier") -mins else mins)
    }
    return null
}

private val SHIFT_LATER = Regex("""^(?:push|move|bump|shift)\s+(.+?)\s+(?:back|later|out)(?:\s+by)?\s+(.+)$""")
private val SHIFT_DELAY = Regex("""^(?:delay|postpone|push back)\s+(.+?)\s+by\s+(.+)$""")
private val SHIFT_EARLIER = Regex("""^(?:move|bump|shift)\s+(.+?)\s+(?:earlier|up)(?:\s+by)?\s+(.+)$""")
private val SHIFT_PULL = Regex("""^pull\s+(.+?)\s+(?:forward|earlier|up)(?:\s+by)?\s+(.+)$""")
private val SHIFT_DIR = Regex("""^(?:push|move|bump|shift)\s+(.+)\s+(later|earlier)$""")
