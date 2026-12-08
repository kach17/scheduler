package sched.core

import java.time.LocalDateTime

/**
 * "No, Thursday" / "I meant 5pm" / "actually make it 6": a spoken fix to the last thing created. Returns the last command with its
 * moment replaced, or null when the sentence is anything else. It is deliberately narrow: it needs a correction opener AND nothing
 * left over but a date or time, so "no I need to call mom at 5" is a new sentence, not a correction.
 * Only creations carry a moment to fix; the caller undoes the previous result and applies this one.
 */
internal object Correction {
    private val OPENER = Regex("""^(?:(?:no|nope|sorry|wait|actually|oops|not that|i meant|i mean|make it|change it to|change that to|it should be|it's|its|i said)\b[, ]*)+""")
    private val FLUFF = Regex("""\b(?:on|at|for|to|the|it|that|be|should|please)\b""")

    /** The new moment a correction sentence names, or null if the sentence is not a correction. */
    fun moment(text: String, now: LocalDateTime): When? {
        val t = Phrasing.clean(text)
        val opener = OPENER.find(t) ?: return null
        val rest = t.substring(opener.range.last + 1).trim()
        if (rest.isEmpty()) return null
        val ex = Extractor.reply(rest, now)
        val left = FLUFF.replace(ex.rest, " ").squeeze()
        if (left.isNotEmpty() || ex.at.isEmpty) return null
        return ex.at
    }

    fun apply(last: Command, text: String, now: LocalDateTime): Command? {
        val at = moment(text, now) ?: return null
        return when (last) {
            is Command.CreateAppointment -> last.copy(at = last.at.merge(at))
            is Command.CreateTask -> last.copy(at = last.at.merge(at))
            is Command.AddReminder -> last.copy(at = last.at.merge(at))
            else -> null
        }
    }
}
