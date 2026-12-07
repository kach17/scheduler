package sched.core

import java.time.DateTimeException
import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.temporal.TemporalAdjusters

/**
 * Text -> date / time / duration / recurrence extraction.
 * Works on normalised text (see [normalize]). Pure functions, no Android, no clock access.
 */

internal data class Match<T>(val value: T, val range: IntRange)

/** A possibly incomplete moment. `timeAssumed` = am/pm was guessed. */
data class When(val date: LocalDate? = null, val time: LocalTime? = null, val timeAssumed: Boolean = false) {
    val isEmpty get() = date == null && time == null

    /** Full date-time, or null if the time is missing. A time without a date means its next occurrence. */
    fun toDateTime(now: LocalDateTime): LocalDateTime? {
        val t = time ?: return null
        val d = date ?: nextDateOf(t, now)
        return d.atTime(t)
    }

    /** Deadline form: a date without time means end of that day. */
    fun toDeadline(now: LocalDateTime): LocalDateTime? {
        if (isEmpty) return null
        val t = time ?: LocalTime.of(23, 59)
        return (date ?: nextDateOf(t, now)).atTime(t)
    }

    fun merge(other: When) = When(other.date ?: date, other.time ?: time, if (other.time != null) other.timeAssumed else timeAssumed)
}

internal fun nextDateOf(t: LocalTime, now: LocalDateTime): LocalDate =
    if (now.toLocalDate().atTime(t).isAfter(now)) now.toLocalDate() else now.toLocalDate().plusDays(1)

internal enum class Daypart { AM, PM }

internal data class TimeOfDay(val time: LocalTime, val assumed: Boolean)

internal data class Extracted(
    val rest: String,
    val at: When,
    val deadline: When?,
    val duration: Duration?,
    val recurrence: Recurrence?,
)

fun normalize(text: String): String =
    text.lowercase()
        .replace('’', '\'')
        .replace(Regex("""\ba\.?\s?m\.?(?=\W|$)"""), "am")
        .replace(Regex("""\bp\.?\s?m\.?(?=\W|$)"""), "pm")
        .replace("o'clock", "").replace("oclock", "")
        .replace(Regex("""[,;!?"]"""), " ")
        .replace(Regex("""(?<!\d)\.|\.(?!\d)"""), " ")
        .replace(Regex("""\s+"""), " ")
        .trim()

internal object Lex {
    private val ones = listOf("one", "two", "three", "four", "five", "six", "seven", "eight", "nine")
    private val teens = listOf("ten", "eleven", "twelve", "thirteen", "fourteen", "fifteen", "sixteen", "seventeen", "eighteen", "nineteen")
    private val tens = listOf("twenty", "thirty", "forty", "fifty", "sixty", "seventy", "eighty", "ninety")
    private val onesRe = ones.joinToString("|")
    private val teensRe = teens.joinToString("|")
    private val tensRe = tens.joinToString("|")

    /** A number: digits or English words up to ninety-nine. */
    val NUM = """(?:\d+|(?:$tensRe)(?:[ -](?:$onesRe))?|$teensRe|$onesRe|zero)"""
    /** Minutes part of a clock time ("ten thirty", "10 30"). */
    val MIN2 = """(?:[0-5]\d|$teensRe|(?:twenty|thirty|forty|fifty)(?:[ -](?:$onesRe))?)"""
    val WD = "monday|tuesday|wednesday|thursday|friday|saturday|sunday"
    val MONTH = "january|february|march|april|may|june|july|august|september|october|november|december|jan|feb|mar|apr|jun|jul|aug|sept|sep|oct|nov|dec"

    fun parseNum(s: String): Int {
        s.toIntOrNull()?.let { return it }
        return s.split(' ', '-').sumOf { w ->
            val a = ones.indexOf(w); val b = teens.indexOf(w); val c = tens.indexOf(w)
            when { a >= 0 -> a + 1; b >= 0 -> 10 + b; c >= 0 -> 20 + 10 * c; else -> 0 }
        }
    }

    fun dow(name: String): DayOfWeek = DayOfWeek.valueOf(name.uppercase())
    fun month(name: String): Int =
        listOf("jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec").indexOf(name.take(3)) + 1
}

private fun <T> pick(c: List<Match<T>>): Match<T>? =
    c.minWithOrNull(compareBy({ it.range.first }, { -it.range.last }))

private fun String.cut(r: IntRange) = replaceRange(r, " ")

// ---------------------------------------------------------------- dates

private fun sameWeek(a: LocalDate, b: LocalDate): Boolean {
    val mon = TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)
    return a.with(mon) == b.with(mon)
}

/** "friday" = next Friday after today. "next friday" = skips the one still in this Mon-Sun week. */
fun upcoming(today: LocalDate, dow: DayOfWeek, next: Boolean): LocalDate {
    var d = today.plusDays(1)
    while (d.dayOfWeek != dow) d = d.plusDays(1)
    if (next && sameWeek(today, d)) d = d.plusDays(7)
    return d
}

internal fun findDate(s: String, today: LocalDate): Match<LocalDate>? {
    val c = ArrayList<Match<LocalDate>>()
    Regex("""\bday after tomorrow\b""").find(s)?.let { c += Match(today.plusDays(2), it.range) }
    Regex("""\btomorrow\b""").find(s)?.let { c += Match(today.plusDays(1), it.range) }
    Regex("""\b(?:today|tonight)\b""").find(s)?.let { c += Match(today, it.range) }
    Regex("""\bnext week\b""").find(s)?.let { c += Match(upcoming(today, DayOfWeek.MONDAY, false), it.range) }
    Regex("""\b(?:(next|this|on|coming) )?(${Lex.WD})\b""").find(s)?.let { m ->
        c += Match(upcoming(today, Lex.dow(m.groupValues[2]), m.groupValues[1] == "next"), m.range)
    }
    Regex("""\bin (${Lex.NUM}|an?) (day|days|week|weeks)\b""").find(s)?.let { m ->
        val n = m.groupValues[1].let { if (it == "a" || it == "an") 1 else Lex.parseNum(it) }
        c += Match(today.plusDays(if (m.groupValues[2].startsWith("week")) 7L * n else n.toLong()), m.range)
    }
    fun monthDate(day: Int, mon: Int): LocalDate? = try {
        LocalDate.of(today.year, mon, day).let { if (it.isBefore(today)) it.plusYears(1) else it }
    } catch (e: DateTimeException) { null }
    Regex("""\b(?:on )?(?:the )?(\d{1,2})(?:st|nd|rd|th)?(?: of)? (${Lex.MONTH})\b""").find(s)?.let { m ->
        monthDate(m.groupValues[1].toInt(), Lex.month(m.groupValues[2]))?.let { c += Match(it, m.range) }
    }
    Regex("""\b(?:on )?(${Lex.MONTH}) (\d{1,2})(?:st|nd|rd|th)?\b""").find(s)?.let { m ->
        monthDate(m.groupValues[2].toInt(), Lex.month(m.groupValues[1]))?.let { c += Match(it, m.range) }
    }
    return pick(c)
}

// ---------------------------------------------------------------- times

internal fun daypartHint(s: String): Daypart? = when {
    Regex("""\b(tonight|evening|afternoon)\b""").containsMatchIn(s) -> Daypart.PM
    Regex("""\bmorning\b""").containsMatchIn(s) -> Daypart.AM
    else -> null
}

/** Resolves hour/minute/meridiem. Bare hours: 1-6 -> PM, 7-11 -> AM, 12 -> noon, unless a daypart hint says otherwise. */
internal fun resolveTime(h: Int, m: Int, mer: String?, hint: Daypart?): TimeOfDay? {
    if (m !in 0..59 || h !in 0..24) return null
    var hour = h; var assumed = false
    when {
        mer == "pm" -> if (h < 12) hour = h + 12
        mer == "am" -> if (h == 12) hour = 0
        h in 1..12 -> {
            assumed = true
            hour = when {
                h == 12 -> if (hint == Daypart.AM) 0 else 12
                hint == Daypart.PM -> h + 12
                hint == Daypart.AM -> h
                h <= 6 -> h + 12
                else -> h
            }
        }
    }
    if (hour == 24) hour = 0
    return TimeOfDay(LocalTime.of(hour, m), assumed)
}

internal fun findTime(s: String, hint: Daypart?): Match<TimeOfDay>? {
    val c = ArrayList<Match<TimeOfDay>>()
    Regex("""\b(?:at |@ ?)?(\d{1,2}):(\d{2}) ?(am|pm)?\b""").find(s)?.let { m ->
        resolveTime(m.groupValues[1].toInt(), m.groupValues[2].toInt(), m.groupValues[3].ifEmpty { null }, hint)
            ?.let { c += Match(it, m.range) }
    }
    Regex("""\b(?:at )?(\d{1,2}) ?(am|pm)\b""").find(s)?.let { m ->
        resolveTime(m.groupValues[1].toInt(), 0, m.groupValues[2], hint)?.let { c += Match(it, m.range) }
    }
    Regex("""\bat (${Lex.NUM})(?: (${Lex.MIN2})(?! ?(?:minutes?|mins?|hours?|hrs?|am|pm|:|\d)))?(?: ?(am|pm))?\b""").find(s)?.let { m ->
        val min = m.groupValues[2].let { if (it.isEmpty()) 0 else Lex.parseNum(it) }
        resolveTime(Lex.parseNum(m.groupValues[1]), min, m.groupValues[3].ifEmpty { null }, hint)
            ?.let { c += Match(it, m.range) }
    }
    Regex("""\b(?:at )?(noon|midday|midnight)\b""").find(s)?.let { m ->
        c += Match(TimeOfDay(if (m.groupValues[1] == "midnight") LocalTime.MIDNIGHT else LocalTime.NOON, false), m.range)
    }
    Regex("""\b(half|quarter) (past|to) (${Lex.NUM})\b""").find(s)?.let { m ->
        val base = Lex.parseNum(m.groupValues[3])
        val mins = if (m.groupValues[1] == "half") 30 else 15
        val (h, mm) = if (m.groupValues[2] == "past") base to mins else ((if (base == 1) 12 else base - 1) to 60 - mins)
        resolveTime(h, mm, null, hint)?.let { c += Match(it, m.range) }
    }
    return pick(c)
}

/** A bare number as an answer to "At what time?" ("10", "3", "10:30"). */
internal fun bareTime(s: String): TimeOfDay? {
    val m = Regex("""^(\d{1,2})(?::(\d{2}))?$""").find(s.trim()) ?: return null
    return resolveTime(m.groupValues[1].toInt(), m.groupValues[2].ifEmpty { "0" }.toInt(), null, null)
}

// ---------------------------------------------------------------- durations

private const val PRE = """(?:(?:for|about|around|roughly|approximately|maybe|takes?) )*"""

internal fun findDuration(s: String): Match<Duration>? {
    val c = ArrayList<Match<Duration>>()
    fun n(x: String) = if (x == "a" || x == "an") 1 else Lex.parseNum(x)
    Regex("""\b$PRE(?:a )?half (?:an? )?hour\b""").find(s)?.let { c += Match(Duration.ofMinutes(30), it.range) }
    Regex("""\b$PRE(${Lex.NUM}|an?) hours? and (?:a )?half\b""").find(s)?.let {
        c += Match(Duration.ofMinutes(n(it.groupValues[1]) * 60L + 30), it.range)
    }
    Regex("""\b$PRE(\d+\.\d+) hours?\b""").find(s)?.let {
        c += Match(Duration.ofMinutes((it.groupValues[1].toDouble() * 60).toLong()), it.range)
    }
    Regex("""\b$PRE(${Lex.NUM}|an?) (?:hours?|hrs?)(?: and (${Lex.NUM}) (?:minutes?|mins?))?\b""").find(s)?.let {
        val extra = it.groupValues[2].let { g -> if (g.isEmpty()) 0 else Lex.parseNum(g) }
        c += Match(Duration.ofMinutes(n(it.groupValues[1]) * 60L + extra), it.range)
    }
    Regex("""\b$PRE(${Lex.NUM}) (?:minutes?|mins?)\b""").find(s)?.let {
        c += Match(Duration.ofMinutes(Lex.parseNum(it.groupValues[1]).toLong()), it.range)
    }
    return pick(c)
}

/** A bare number as an answer to "How long?": 10+ = minutes, below 10 = hours. */
internal fun bareDuration(s: String): Duration? {
    val v = s.trim().toIntOrNull() ?: return null
    return if (v >= 10) Duration.ofMinutes(v.toLong()) else Duration.ofHours(v.toLong())
}

// ---------------------------------------------------------------- recurrence

internal fun findRecurrence(s: String): Match<Recurrence>? {
    val c = ArrayList<Match<Recurrence>>()
    fun days(g: String) = Regex(Lex.WD).findAll(g).map { Lex.dow(it.value) }.toSet()
    val wdList = """(?:${Lex.WD})s?(?:(?: and | )(?:${Lex.WD})s?)*"""

    Regex("""\bevery other (day|week)\b""").find(s)?.let {
        c += Match(Recurrence(if (it.groupValues[1] == "day") Freq.DAILY else Freq.WEEKLY, 2), it.range)
    }
    Regex("""\bevery (${Lex.NUM}) (days?|weeks?|months?)\b""").find(s)?.let {
        val f = when { it.groupValues[2].startsWith("day") -> Freq.DAILY; it.groupValues[2].startsWith("week") -> Freq.WEEKLY; else -> Freq.MONTHLY }
        val n = Lex.parseNum(it.groupValues[1])
        if (n >= 1) c += Match(Recurrence(f, n), it.range)
    }
    Regex("""\bevery (?:day|morning|evening|night)\b|\bdaily\b""").find(s)?.let { c += Match(Recurrence(Freq.DAILY), it.range) }
    Regex("""\bevery weekday\b|\b(?:on )?weekdays\b""").find(s)?.let {
        c += Match(Recurrence(Freq.WEEKLY, 1, DayOfWeek.values().filter { d -> d.value <= 5 }.toSet()), it.range)
    }
    Regex("""\bevery ($wdList)\b""").find(s)?.let { c += Match(Recurrence(Freq.WEEKLY, 1, days(it.groupValues[1])), it.range) }
    Regex("""\b(?:on )?((?:${Lex.WD})s(?:(?: and | )(?:${Lex.WD})s?)*)\b""").find(s)?.let {
        c += Match(Recurrence(Freq.WEEKLY, 1, days(it.groupValues[1])), it.range)
    }
    Regex("""\bweekly\b|\bevery week\b""").find(s)?.let { c += Match(Recurrence(Freq.WEEKLY), it.range) }
    Regex("""\bmonthly\b|\bevery month\b""").find(s)?.let { c += Match(Recurrence(Freq.MONTHLY), it.range) }
    return pick(c)
}

// ---------------------------------------------------------------- orchestration

private val DEADLINE_KW = Regex("""\b(?:by|before|due on|due|until|no later than)\b""")
private val RELATIVE = Regex("""\bin (?:half an hour|(${Lex.NUM}|an?) (hours?|hrs?|minutes?|mins?))\b""")
private val DAYPART_WORDS = Regex("""\b(?:(?:in the|this) )?(?:morning|afternoon|evening)\b|\btonight\b""")

internal object Extractor {
    fun run(t: String, now: LocalDateTime): Extracted {
        var s = t
        val today = now.toLocalDate()
        val hint = daypartHint(s)

        var recurrence: Recurrence? = null
        findRecurrence(s)?.let { recurrence = it.value; s = s.cut(it.range) }

        var at = When()
        RELATIVE.find(s)?.let { m ->
            val mins = if (m.groupValues[1].isEmpty()) 30L else {
                val n = m.groupValues[1].let { if (it == "a" || it == "an") 1 else Lex.parseNum(it) }
                if (m.groupValues[2].startsWith("h")) n * 60L else n.toLong()
            }
            val target = now.plusMinutes(mins)
            at = When(target.toLocalDate(), target.toLocalTime())
            s = s.cut(m.range)
        }

        // Deadline: keyword followed closely by a date and/or time.
        var deadline: When? = null
        DEADLINE_KW.find(s)?.let { kw ->
            val tailStart = kw.range.last + 1
            val tail = s.substring(tailStart)
            val d = findDate(tail, today)?.takeIf { it.range.first <= 4 }
            val tm = findTime(tail, hint)?.takeIf { it.range.first <= 4 || (d != null && it.range.first - d.range.last <= 6) }
            if (d != null || tm != null) {
                deadline = When(d?.value, tm?.value?.time, tm?.value?.assumed ?: false)
                val cuts = listOfNotNull(
                    kw.range, d?.range?.let { (tailStart + it.first)..(tailStart + it.last) },
                    tm?.range?.let { (tailStart + it.first)..(tailStart + it.last) },
                ).sortedByDescending { it.first }
                for (r in cuts) s = s.cut(r)
            }
        }

        if (at.isEmpty) {
            val d = findDate(s, today)
            if (d != null) { at = At(d.value, null); s = s.cut(d.range) }
            val tm = findTime(s, hint)
            if (tm != null) {
                at = When(at.date, tm.value.time, tm.value.assumed)
                s = s.cut(tm.range)
                s = s.replace(DAYPART_WORDS, " ")
            }
        }

        var duration: Duration? = null
        findDuration(s)?.let { duration = it.value; s = s.cut(it.range) }

        return Extracted(s.replace(Regex("""\s+"""), " ").trim(), at, deadline, duration, recurrence)
    }

    private fun At(d: LocalDate?, t: LocalTime?) = When(d, t)
}
