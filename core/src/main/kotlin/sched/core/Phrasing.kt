package sched.core

import java.time.LocalDateTime

/** How people word things around the content: politeness, obligation, deadlines, list phrases, title cleanup. Shared by intents. */
private val WS_RUN = Regex("""\s+""")

internal object Phrasing {
    fun clean(text: String): String = stripPolite(normalize(text))

    /** "can you please ...", "... please": politeness carries no information. */
    fun stripPolite(t: String): String {
        var s = t
        while (true) {
            val before = s
            s = POLITE.replace(s, "").trim()
            s = POLITE_END.replace(s, "").trim()
            if (s == before) return s
        }
    }

    /**
     * Rewrites the several ways of saying "X is due D" into the one form the extractor knows ("x due d"),
     * and "get X done by D" into "x by d". The subject-less "it's due on saturday" keeps an empty title,
     * so the app asks what it is.
     */
    fun rewrite(b: String): String {
        var s = b
        DEADLINE_FOR.find(s)?.let { s = "${it.groupValues[1]} due ${it.groupValues[2]}" }
        s = SUBJECTLESS_DUE.replace(s, "")
        s = IS_DUE.replace(s) { "${it.groupValues[1]} due" }
        s = BE_DONE_BY.replace(s) { "${it.groupValues[1]} ${prep(it.groupValues[2])} " }
        s = GET_DONE_BY.replace(s) { "${it.groupValues[1]} ${prep(it.groupValues[2])} " }
        return s
    }

    private fun prep(p: String) = if (p == "before") "before" else "by"

    /** Takes the speaker's framing off the front ("I need to", "I'll"), then rewrites deadlines. */
    fun body(t: String): String = rewrite(OBLIGATION.replace(WILL.replace(t, ""), ""))

    /** Parsing works on lower-case text; put the speaker's capitalisation back ("John", "Anna"). */
    fun restoreCase(title: String, original: String): String {
        val words = HashMap<String, String>()
        for (w in original.split(WS_RUN)) {
            val bare = w.trim { !it.isLetterOrDigit() && it != '\'' }
            if (bare.isNotEmpty()) words.putIfAbsent(bare.lowercase(), bare)
        }
        val out = title.split(' ').joinToString(" ") { w -> if (w.isNotEmpty() && w.any { it.isUpperCase() }) w else words[w] ?: w }
        return out.replaceFirstChar { it.uppercase() }
    }

    /** Returns the cleaned title and the appointment-ish kind word that was stripped, if any. */
    fun cleanTitle(rest: String): Pair<String, String?> {
        var s = rest.trim()
        s = LIST_PHRASE.replace(s, " ").trim()
        for (p in LEAD) s = p.replace(s, "")
        var kind: String? = null
        Vocab.KIND_ONLY.find(s)?.let { kind = it.groupValues[1]; s = "" }
        Vocab.KIND_WITH_LINK.find(s)?.let { kind = it.groupValues[1]; s = s.removeRange(it.range) }
        while (true) {
            val before = s
            s = Vocab.TRAIL.replace(s, "").trim()
            s = LEAD_JUNK.replace(s, "").trim()
            if (s == before) break
        }
        s = s.squeeze()
        return s.replaceFirstChar { it.uppercase() } to kind
    }

    val NOISE = setOf("yes", "no", "yeah", "yep", "nope", "ok", "okay", "undo", "thanks", "thank you", "stop", "never mind", "nevermind", "hello", "hi", "hey")
    val POLITE = Regex("""^(?:(?:hey|ok|okay|so|um|uh|well|please|can you|could you|would you|will you|would you mind|i need you to|i want you to|i'd like you to|go ahead and) ?)+""")
    val POLITE_END = Regex("""\s+(?:please|thanks|thank you)$""")
    val WILL = Regex("""^i(?:'ll| will) """)
    val OBLIGATION = Regex(
        """^(?:i(?:'ll| will|'d| would|'m going to| am going to)? )?(?:(?:really|just|still|also|probably|definitely|actually) )*""" +
            """(?:need to|needs to|have to|have got to|got to|gotta|want to|wanna|like to|must|should|ought to|remember to|""" +
            """(?:don'?t|do not) (?:let me )?forget (?:to|about))(?: (?:really|just|probably|definitely|actually|also|still))* """,
    )
    val DEADLINE_FOR = Regex("""^(?:the )?(?:deadline|due date) (?:for|of|on) (.+?) (?:is|will be|'s) (?:on )?(.+)$""")
    val SUBJECTLESS_DUE = Regex("""^(?:it'?s|its|it is|this is|that is|that'?s|this|that|it) (?=(?:due|needed|required|expected)\b)""")
    val IS_DUE = Regex("""^(.+?) (?:is|are|will be|'s) due\b""")
    val BE_DONE_BY = Regex("""^(.+?) (?:needs|has|have|must|should) (?:to )?be (?:done|finished|completed|ready|submitted|handed in|sent|in) (by|before|on|for) (?=.)""")
    val GET_DONE_BY = Regex("""^(?:get|have) (.+?) (?:done|finished|completed|ready|sorted|submitted|sent) (by|before|on|for) (?=.)""")
    val LIST_PHRASE = Regex("""\s+(?:in|on|to|into|onto) (?:my|the) (?:calendar|schedule|diary|planner|agenda|to-?do list|task list|list)\b""")
    val LEAD = listOf(
        Regex("""^(?:(?:please|hey|ok|okay) )+"""),
        Regex("""^(?:(?:set|add|make|create|put|new)(?: me)?(?: (?:an?|the|my))?(?: new)? reminder|reminders?)(?: (?:to|for|that|about|called|named))? ?"""),
        Regex("""^(?:remind me(?: to| about| that)?|add|create|make|schedule|book|set up|put|new|mark|block|pencil in)\b\s*(?:me )?(?:(?:an?|the|my) )?(?:(?:new|calendar) )?"""),
    )
    val LEAD_JUNK = Regex("""^(?:to|and|then|for|at|on)\b\s*""")
}
