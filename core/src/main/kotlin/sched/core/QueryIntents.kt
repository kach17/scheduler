package sched.core

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.temporal.TemporalAdjusters

// "What's next?" is a different question from "what's on today?": one short answer, not a list.
internal val NextIntent = Intent("next", { NEXT_Q.containsMatchIn(it.t) }) {
    Command.Query(QueryScope.NEXT, TimeRange(it.now.toLocalDate().atStartOfDay(), it.now.toLocalDate().plusDays(1).atStartOfDay()))
}

internal val QueryIntent = Intent("query", { QUERY.containsMatchIn(it.t) && (!it.t.startsWith("what") || WHAT_SCHEDULE.containsMatchIn(it.t)) }) {
    parseQuery(it.t, it.now)
}

// A question that is not about the schedule must not turn into a task titled with the question.
internal val QuestionIntent = Intent("question", { QUESTION.containsMatchIn(it.t) }) { Command.Unknown(it.text) }

private fun parseQuery(t: String, now: LocalDateTime): Command.Query {
    val today = now.toLocalDate()
    val scope = if (TASK_WORD.containsMatchIn(t)) QueryScope.PENDING_TASKS else QueryScope.SCHEDULE
    val nextMonday = today.with(TemporalAdjusters.next(DayOfWeek.MONDAY))
    val range = when {
        rx("""\bnext week\b""").containsMatchIn(t) ->
            TimeRange(nextMonday.atStartOfDay(), nextMonday.plusWeeks(1).atStartOfDay())
        rx("""\b(?:this week|week|weekly)\b""").containsMatchIn(t) ->
            TimeRange(today.atStartOfDay(), nextMonday.atStartOfDay())
        else -> {
            val d = findDate(t, today)?.value ?: today
            TimeRange(d.atStartOfDay(), d.plusDays(1).atStartOfDay())
        }
    }
    return Command.Query(scope, range)
}

private val NEXT_Q = Regex("""^(?:what'?s|what is|whats|what)\s+(?:(?:up )?next|now|on now|coming up)$|^what (?:do i do|should i do) now$""")
private val QUERY = Regex("""^(?:what|show|do i have|have i got|am i free|list|read out|tell me|any)\b""")
private val WHAT_SCHEDULE = Regex("""\b(?:on|have|got|schedule|calendar|agenda|plans?|tasks?|to-?dos?|meetings?|events?|appointments?|reminders?|free|busy|left|pending|today|tomorrow|tonight|week|${Lex.WD})\b""")
private val QUESTION = Regex("""^(?:what|who|why|how|where|when)\b|^(?:is|are|was|were|does|did|should|could|would|can|will|am)\s+(?:i|it|there|that|this|we|you|the|my|he|she|they)\b""")
private val TASK_WORD = Regex("""\b(?:tasks?|to-?dos?|pending|unfinished|open)\b""")
