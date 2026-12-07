package sched.core

import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalDateTime
import java.time.temporal.TemporalAdjusters

/** What the parser can still be missing before a command can be acted on. */
enum class Slot { TITLE, TARGET, WHEN, TIME, DURATION }

enum class QueryScope { SCHEDULE, PENDING_TASKS }

/** Typed result of parsing. Knows nothing about storage, the clock or Android. */
sealed interface Command {
    fun missing(): List<Slot> = emptyList()

    data class CreateAppointment(
        val title: String, val at: When, val duration: Duration?, val recurrence: Recurrence?,
    ) : Command {
        override fun missing() = buildList { if (at.time == null) add(if (at.date == null) Slot.WHEN else Slot.TIME) }
    }

    /** Flexible task (no `at`), or a task at a fixed time. Recurring tasks need a time of day. */
    data class CreateTask(
        val title: String, val duration: Duration?, val at: When, val deadline: When?, val recurrence: Recurrence?,
    ) : Command {
        override fun missing() = buildList {
            if (title.isBlank()) add(Slot.TITLE)
            if (duration == null) add(Slot.DURATION)
            if (recurrence != null && at.time == null) add(Slot.TIME)
        }
    }

    data class AddReminder(val title: String, val at: When, val recurrence: Recurrence?) : Command {
        override fun missing() = buildList {
            if (title.isBlank()) add(Slot.TITLE)
            if (at.time == null) add(if (at.date == null) Slot.WHEN else Slot.TIME)
        }
    }

    data class Reschedule(val target: String, val at: When) : Command {
        override fun missing() = buildList {
            if (target.isBlank()) add(Slot.TARGET)
            if (at.isEmpty) add(Slot.WHEN)
        }
    }

    data class Cancel(val target: String) : Command {
        override fun missing() = if (target.isBlank()) listOf(Slot.TARGET) else emptyList()
    }

    data class Complete(val target: String) : Command {
        override fun missing() = if (target.isBlank()) listOf(Slot.TARGET) else emptyList()
    }

    data class Query(val scope: QueryScope, val range: TimeRange) : Command
    data class Unknown(val text: String) : Command
}

/** Deterministic text -> [Command]. Pure: pass `now` in. */
class Parser {

    fun parse(text: String, now: LocalDateTime): Command {
        val t = normalize(text)
        if (t.isEmpty()) return Command.Unknown(text)

        if (QUERY.containsMatchIn(t)) return parseQuery(t, now)

        COMPLETE.firstNotNullOfOrNull { it.find(t) }?.let { m ->
            // "finish the report by friday for 2 hours" is a new task, not a completion.
            val ex = Extractor.run(m.groupValues[1], now)
            val looksLikeNewTask = ex.deadline != null || ex.duration != null || !ex.at.isEmpty || ex.recurrence != null
            if (!looksLikeNewTask) return Command.Complete(m.groupValues[1].trim())
        }
        CANCEL.find(t)?.let { return Command.Cancel(it.groupValues[1].trim()) }
        if (t in BARE_VERBS) return when (t) {
            "complete" -> Command.Complete("")
            else -> Command.Cancel("")
        }

        RESCHEDULE_TO.find(t)?.let { m ->
            val ex = Extractor.run(m.groupValues[2], now)
            var at = ex.at
            if (at.time == null) bareTime(m.groupValues[2])?.let { at = at.merge(When(null, it.time, it.assumed)) }
            return Command.Reschedule(m.groupValues[1].trim(), at)
        }
        RESCHEDULE.find(t)?.let { return Command.Reschedule(it.groupValues[1].trim(), When()) }

        val ex = Extractor.run(t, now)
        val (title0, kindWord) = cleanTitle(ex.rest)
        val title = restoreCase(title0, text)

        if (REMINDER.containsMatchIn(t)) return Command.AddReminder(title, ex.at, ex.recurrence)

        val isAppointment = APPT_WORD.containsMatchIn(t) ||
            (BOOK_VERB.containsMatchIn(t) && ex.at.time != null)
        if (isAppointment) {
            val name = title.ifBlank { (kindWord ?: "appointment").replaceFirstChar { it.uppercase() } }
            return Command.CreateAppointment(name, ex.at, ex.duration, ex.recurrence)
        }
        return Command.CreateTask(title, ex.duration, ex.at, ex.deadline, ex.recurrence)
    }

    /** Applies the user's reply to a clarification question. Unfilled slots stay missing. */
    fun answer(cmd: Command, slot: Slot, reply: String, now: LocalDateTime): Command {
        val t = normalize(reply)
        val ex = Extractor.run(t, now)
        var at = ex.at
        if (at.time == null) bareTime(t)?.let { at = at.merge(When(null, it.time, it.assumed)) }
        val dur = ex.duration ?: bareDuration(t)
        val text = cleanTitle(t).first.ifBlank { t }

        return when (cmd) {
            is Command.CreateAppointment -> cmd.copy(at = cmd.at.merge(at), duration = cmd.duration ?: dur)
            is Command.CreateTask -> cmd.copy(
                title = if (slot == Slot.TITLE) text else cmd.title,
                duration = if (slot == Slot.DURATION) dur ?: cmd.duration else cmd.duration,
                at = cmd.at.merge(at).takeIf { slot == Slot.TIME || slot == Slot.WHEN } ?: cmd.at,
            )
            is Command.AddReminder -> cmd.copy(
                title = if (slot == Slot.TITLE) text else cmd.title, at = cmd.at.merge(at),
            )
            is Command.Reschedule -> cmd.copy(
                target = if (slot == Slot.TARGET) t else cmd.target, at = cmd.at.merge(at),
            )
            is Command.Cancel -> if (slot == Slot.TARGET) cmd.copy(target = t) else cmd
            is Command.Complete -> if (slot == Slot.TARGET) cmd.copy(target = t) else cmd
            else -> cmd
        }
    }

    // ------------------------------------------------------------ query

    private fun parseQuery(t: String, now: LocalDateTime): Command.Query {
        val today = now.toLocalDate()
        val scope = if (TASK_WORD.containsMatchIn(t)) QueryScope.PENDING_TASKS else QueryScope.SCHEDULE
        val nextMonday = today.with(TemporalAdjusters.next(DayOfWeek.MONDAY))
        val range = when {
            Regex("""\bnext week\b""").containsMatchIn(t) ->
                TimeRange(nextMonday.atStartOfDay(), nextMonday.plusWeeks(1).atStartOfDay())
            Regex("""\b(?:this week|week|weekly)\b""").containsMatchIn(t) ->
                TimeRange(today.atStartOfDay(), nextMonday.atStartOfDay())
            else -> {
                val d = findDate(t, today)?.value ?: today
                TimeRange(d.atStartOfDay(), d.plusDays(1).atStartOfDay())
            }
        }
        return Command.Query(scope, range)
    }

    // ------------------------------------------------------------ title cleanup

    /** Parsing works on lower-case text; put the speaker's capitalisation back ("John", "Anna"). */
    private fun restoreCase(title: String, original: String): String {
        val words = HashMap<String, String>()
        for (w in original.split(Regex("""\s+"""))) {
            val bare = w.trim { !it.isLetterOrDigit() && it != '\'' }
            if (bare.isNotEmpty()) words.putIfAbsent(bare.lowercase(), bare)
        }
        val out = title.split(' ').joinToString(" ") { w -> if (w.isNotEmpty() && w.any { it.isUpperCase() }) w else words[w] ?: w }
        return out.replaceFirstChar { it.uppercase() }
    }

    /** Returns the cleaned title and the appointment-ish kind word that was stripped, if any. */
    internal fun cleanTitle(rest: String): Pair<String, String?> {
        var s = rest.trim()
        for (p in LEAD) s = p.replace(s, "")
        var kind: String? = null
        KIND_ONLY.find(s)?.let { kind = it.groupValues[1]; s = "" }
        KIND_WITH_LINK.find(s)?.let { kind = it.groupValues[1]; s = s.removeRange(it.range) }
        while (true) {
            val before = s
            s = TRAIL.replace(s, "").trim()
            s = LEAD_JUNK.replace(s, "").trim()
            if (s == before) break
        }
        s = s.replace(Regex("""\s+"""), " ").trim()
        return s.replaceFirstChar { it.uppercase() } to kind
    }

    private companion object {
        val QUERY = Regex("""^(?:what|show|do i have|am i free|list|read out|tell me|any)\b""")
        val TASK_WORD = Regex("""\b(?:tasks?|to-?dos?|pending|unfinished|open)\b""")
        val COMPLETE = listOf(
            Regex("""^(?:mark|set)\s+(.+?)\s+(?:as\s+)?(?:completed?|done|finished)$"""),
            Regex("""^(?:complete|finish|tick off|check off)\s+(.+)$"""),
            Regex("""^i(?:'ve| have)?\s+(?:finished|completed|done)\s+(.+)$"""),
            Regex("""^(?:i'm|i am)?\s*done with\s+(.+)$"""),
        )
        val BARE_VERBS = setOf("cancel", "delete", "remove", "complete")
        val CANCEL = Regex("""^(?:cancel|delete|remove|drop|scrap|get rid of)\s+(.+)$""")
        val RESCHEDULE_TO = Regex("""^(?:move|reschedule|postpone|push|shift|change)\s+(.+?)\s+(?:to|until|till|for|onto)\s+(.+)$""")
        val RESCHEDULE = Regex("""^(?:move|reschedule|postpone)\s+(.+)$""")
        val REMINDER = Regex("""^(?:please )?remind me\b""")
        val APPT_WORD = Regex("""\b(?:appointment|meeting|event)\b""")
        val BOOK_VERB = Regex("""^(?:please )?(?:schedule|book|set up)\b""")

        val LEAD = listOf(
            Regex("""^(?:(?:please|hey|ok|okay) )+"""),
            Regex("""^(?:i need to|i have to|i want to|i'd like to|i would like to|i must|i should|need to|have to|don't forget to|do not forget to|remember to) """),
            Regex("""^(?:remind me(?: to| about| that)?|add|create|make|schedule|book|set up|put|new)\b\s*(?:me )?(?:(?:an?|the|my) )?(?:(?:new|calendar) )?"""),
        )
        val KIND_ONLY = Regex("""^(appointment|meeting|event|task|reminder|todo)$""")
        val KIND_WITH_LINK = Regex("""^(appointment|meeting|event|task|reminder|todo) (?:called|named|for|about|to|that)\b""")
        val TRAIL = Regex("""\s*\b(?:at|on|for|by|in|to|from|before|until|due|about|around|approximately|roughly|and|then|the|a|an|of|it|will|would|should|probably|maybe|just)$""")
        val LEAD_JUNK = Regex("""^(?:to|and|then|for|at|on)\b\s*""")
    }
}
