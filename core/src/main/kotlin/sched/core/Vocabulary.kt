package sched.core

/**
 * The words the parser knows, in one place. Parser and service build their patterns and sets from these lists, so a new
 * synonym ("catch-up" for a meeting) is one edit here, not a hunt through regexes.
 */
internal object Vocab {
    /** Words that name what kind of item is meant. */
    val KINDS: Map<Kind, List<String>> = mapOf(
        Kind.APPOINTMENT to listOf("appointment", "meeting", "event"),
        Kind.TASK to listOf("task", "todo"),
        Kind.REMINDER to listOf("reminder"),
    )
    val KIND_WORDS: List<String> = KINDS.values.flatten()
    val APPOINTMENT_WORDS: List<String> = KINDS.getValue(Kind.APPOINTMENT)

    fun kindOf(word: String): Kind? = KINDS.entries.firstOrNull { word in it.value }?.key

    /** Small words that link a thing to its details; they never belong at the end of a title. */
    val CONNECTIVES = listOf(
        "at", "on", "for", "by", "in", "to", "from", "before", "until", "due", "about", "around", "approximately", "roughly",
        "and", "then", "the", "a", "an", "of", "it", "will", "would", "should", "probably", "maybe", "just",
        "is", "are", "was", "be", "must", "needs", "needs to", "has to", "need",
    )
    /** Words that say nothing about which item is meant when matching a spoken target against titles. */
    val FILLER = setOf("my", "the", "a", "an", "to", "of", "for", "that", "please", "with")
    val TARGET_STOP: Set<String> = FILLER + KIND_WORDS

    private fun alt(words: List<String>) = words.joinToString("|")
    val KIND_ONLY = Regex("""^(${alt(KIND_WORDS)})$""")
    val KIND_WITH_LINK = Regex("""^(${alt(KIND_WORDS)}) (?:called|named|for|about|to|that)\b""")
    val APPT_WORD = Regex("""(?<!before the )(?<!after the )(?<!until the )(?<!during the )(?<!by the )(?<!for the )\b(?:${alt(APPOINTMENT_WORDS)})\b""")
    val TRAIL = Regex("""\s*\b(?:${alt(CONNECTIVES)})$""")
}
