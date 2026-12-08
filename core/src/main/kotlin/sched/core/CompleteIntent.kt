package sched.core


internal val CompleteIntent = Intent("complete", { u -> u.t == "complete" || COMPLETE.any { it.containsMatchIn(u.t) } }) { u ->
    if (u.t == "complete") Command.Complete("") else COMPLETE.firstNotNullOfOrNull { it.find(u.t) }?.let { m ->
        // "finish the report by friday for 2 hours" is a new task, not a completion.
        val ex = Extractor.run(m.groupValues[1], u.now)
        val looksLikeNewTask = ex.deadline != null || ex.duration != null || !ex.at.isEmpty || ex.recurrence != null ||
            DEADLINE_WORD.containsMatchIn(m.groupValues[1])
        if (looksLikeNewTask) null else Command.Complete(m.groupValues[1].trim())
    }
}

private val DEADLINE_WORD = Regex("""\b(?:by|before|until|due)\b""")
private val COMPLETE = listOf(
    Regex("""^(?:mark|set)\s+(.+?)\s+(?:as\s+)?(?:completed?|done|finished)$"""),
    Regex("""^(?:complete|finish|tick off|check off)\s+(.+)$"""),
    Regex("""^i(?:'ve| have)?\s+(?:finished|completed|done)\s+(.+)$"""),
    Regex("""^(?:i'm|i am)?\s*done with\s+(.+)$"""),
)
