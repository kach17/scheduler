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

internal enum class Daypart { AM, PM }

/**
 * "morning", "evening": a window, not a time. A flexible task is placed inside it; a reminder or appointment,
 * which needs a real time, gets [defaultTime] and says so (the time is marked as assumed).
 */
enum class DayPart(val from: LocalTime, val to: LocalTime, val defaultTime: LocalTime) {
    MORNING(LocalTime.of(6, 0), LocalTime.of(12, 0), LocalTime.of(9, 0)),
    AFTERNOON(LocalTime.of(12, 0), LocalTime.of(17, 0), LocalTime.of(14, 0)),
    EVENING(LocalTime.of(17, 0), LocalTime.of(22, 0), LocalTime.of(18, 0)),
    TONIGHT(LocalTime.of(18, 0), LocalTime.of(23, 0), LocalTime.of(20, 0)),
}

internal fun findDayPart(s: String): DayPart? = when {
    rx("""\btonight\b""").containsMatchIn(s) -> DayPart.TONIGHT
    rx("""\bmorning\b""").containsMatchIn(s) -> DayPart.MORNING
    rx("""\bafternoon\b""").containsMatchIn(s) -> DayPart.AFTERNOON
    rx("""\bevening\b""").containsMatchIn(s) -> DayPart.EVENING
    else -> null
}

internal data class TimeOfDay(val time: LocalTime, val assumed: Boolean)

internal data class Extracted(
    val rest: String,
    val at: When,
    val deadline: When?,
    val duration: Duration?,
    val recurrence: Recurrence?,
    val part: DayPart? = null,
)

fun normalize(text: String): String =
    text.lowercase()
        .replace('’', '\'')
        .replace(rx("""\ba\.?\s?m\.?(?=\W|$)"""), "am")
        .replace(rx("""\bp\.?\s?m\.?(?=\W|$)"""), "pm")
        .replace("o'clock", "").replace("oclock", "")
        .let { spellOrdinals(it) }
        .replace(rx("""\b(?:the )?end of (?:the )?day (?=tomorrow|today|${Lex.WD})"""), "")
        .replace(rx("""\b(?:the )?end of (?:the )?day\b|\beod\b|\bclose of business\b|\bcob\b"""), "today")
        .replace(rx("""\b(?:the )?end of (?:the )?week\b|\beow\b"""), "friday")
        .replace(rx("""[,;!?"]"""), " ")
        .replace(rx("""(?<!\d)\.|\.(?!\d)"""), " ")
        .squeeze()
        .trim()

private val ORD_WORDS = listOf(
    "first", "second", "third", "fourth", "fifth", "sixth", "seventh", "eighth", "ninth", "tenth", "eleventh", "twelfth",
    "thirteenth", "fourteenth", "fifteenth", "sixteenth", "seventeenth", "eighteenth", "nineteenth", "twentieth",
)

private fun ordinalValue(w: String): Int? {
    val x = w.replace('-', ' ')
    ORD_WORDS.indexOf(x).let { if (it >= 0) return it + 1 }
    if (x == "thirtieth") return 30
    val parts = x.split(' ')
    if (parts.size == 2 && parts[0] in listOf("twenty", "thirty")) {
        val unit = ORD_WORDS.indexOf(parts[1]).let { if (it in 0..8) it + 1 else return null }
        return (if (parts[0] == "twenty") 20 else 30) + unit
    }
    return null
}

/** "the fifteenth" -> "15th", only where a date is clearly meant ("on the first", "fifteenth of may", "may fifteenth"). */
private fun spellOrdinals(text: String): String {
    val word = """(?:(?:twenty|thirty)[ -](?:first|second|third|fourth|fifth|sixth|seventh|eighth|ninth)|thirtieth|twentieth|""" +
        ORD_WORDS.drop(0).filter { it != "twentieth" }.joinToString("|") + ")"
    val mon = "january|february|march|april|may|june|july|august|september|october|november|december|jan|feb|mar|apr|jun|jul|aug|sept|sep|oct|nov|dec"
    fun suffix(n: Int) = "$n" + when { n % 100 in 11..13 -> "th"; n % 10 == 1 -> "st"; n % 10 == 2 -> "nd"; n % 10 == 3 -> "rd"; else -> "th" }
    var s = text
    for (re in listOf(
        rx("""\b(on the |due the |by the |before the )($word)\b"""),
        rx("""\b(the |)($word)(?= of (?:$mon)\b)"""),
        rx("""\b((?:$mon) )($word)\b"""),
    )) s = re.replace(s) { m -> ordinalValue(m.groupValues[2])?.let { m.groupValues[1] + suffix(it) } ?: m.value }
    return s
}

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

internal fun String.cut(r: IntRange) = replaceRange(r, " ")

// ---------------------------------------------------------------- dates

internal fun findDate(s: String, today: LocalDate): Match<LocalDate>? {
    val c = ArrayList<Match<LocalDate>>()
    rx("""\bday after tomorrow\b""").find(s)?.let { c += Match(today.plusDays(2), it.range) }
    rx("""\btomorrow\b""").find(s)?.let { c += Match(today.plusDays(1), it.range) }
    rx("""\b(?:today|tonight)\b""").find(s)?.let { c += Match(today, it.range) }
    rx("""\bnext week\b""").find(s)?.let { c += Match(upcoming(today, DayOfWeek.MONDAY, false), it.range) }
    rx("""\b(?:(next|this|on|coming) )?(${Lex.WD})\b""").find(s)?.let { m ->
        c += Match(upcoming(today, Lex.dow(m.groupValues[2]), m.groupValues[1] == "next"), m.range)
    }
    rx("""\bin (${Lex.NUM}|an?) (day|days|week|weeks)\b""").find(s)?.let { m ->
        val n = m.groupValues[1].let { if (it == "a" || it == "an") 1 else Lex.parseNum(it) }
        c += Match(today.plusDays(if (m.groupValues[2].startsWith("week")) 7L * n else n.toLong()), m.range)
    }
    fun monthDate(day: Int, mon: Int): LocalDate? = try {
        LocalDate.of(today.year, mon, day).let { if (it.isBefore(today)) it.plusYears(1) else it }
    } catch (e: DateTimeException) { null }
    rx("""\b(?:on )?(?:the )?(\d{1,2})(?:st|nd|rd|th)?(?: of)? (${Lex.MONTH})\b""").find(s)?.let { m ->
        monthDate(m.groupValues[1].toInt(), Lex.month(m.groupValues[2]))?.let { c += Match(it, m.range) }
    }
    rx("""\b(?:on )?(${Lex.MONTH}) (\d{1,2})(?:st|nd|rd|th)?\b""").find(s)?.let { m ->
        monthDate(m.groupValues[2].toInt(), Lex.month(m.groupValues[1]))?.let { c += Match(it, m.range) }
    }
    // "on the 15th": the next 15th, this month if it is still ahead, else next month.
    rx("""\b(?:on )?(?:the )?(\d{1,2})(?:st|nd|rd|th)\b(?! of)(?! ?(?:${Lex.MONTH})\b)""").find(s)?.let { m ->
        val day = m.groupValues[1].toInt()
        var ym = java.time.YearMonth.from(today)
        repeat(13) {
            if (day in 1..ym.lengthOfMonth() && !ym.atDay(day).isBefore(today)) {
                c += Match(ym.atDay(day), m.range); return pick(c)
            }
            ym = ym.plusMonths(1)
        }
    }
    return pick(c)
}

// ---------------------------------------------------------------- times

internal fun daypartHint(s: String): Daypart? = when {
    rx("""\b(?:tonight|evening|afternoon|dinner|supper|night)\b""").containsMatchIn(s) -> Daypart.PM
    rx("""\b(?:morning|breakfast|alarm|wake (?:me )?up)\b""").containsMatchIn(s) -> Daypart.AM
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

private const val HOUR12 = """(?:1[0-2]|[1-9]|one|two|three|four|five|six|seven|eight|nine|ten|eleven|twelve)"""

internal fun findTime(s: String, hint: Daypart?): Match<TimeOfDay>? {
    val c = ArrayList<Match<TimeOfDay>>()
    rx("""\b(?:at |@ ?)?(\d{1,2}):(\d{2}) ?(am|pm)?\b""").find(s)?.let { m ->
        resolveTime(m.groupValues[1].toInt(), m.groupValues[2].toInt(), m.groupValues[3].ifEmpty { null }, hint)
            ?.let { c += Match(it, m.range) }
    }
    rx("""\b(?:at )?(\d{1,2}) ?(am|pm)\b""").find(s)?.let { m ->
        resolveTime(m.groupValues[1].toInt(), 0, m.groupValues[2], hint)?.let { c += Match(it, m.range) }
    }
    rx("""\bat (${Lex.NUM})(?: (${Lex.MIN2})(?! ?(?:minutes?|mins?|hours?|hrs?|am|pm|:|\d)))?(?: ?(am|pm))?\b""").find(s)?.let { m ->
        val min = m.groupValues[2].let { if (it.isEmpty()) 0 else Lex.parseNum(it) }
        resolveTime(Lex.parseNum(m.groupValues[1]), min, m.groupValues[3].ifEmpty { null }, hint)
            ?.let { c += Match(it, m.range) }
    }
    rx("""\b(?:at )?(${HOUR12})(?: (${Lex.MIN2}))? ?(am|pm)\b""").find(s)?.let { m ->
        val min = m.groupValues[2].let { if (it.isEmpty()) 0 else Lex.parseNum(it) }
        resolveTime(Lex.parseNum(m.groupValues[1]), min, m.groupValues[3], hint)?.let { c += Match(it, m.range) }
    }
    rx("""\b(?:at )?(noon|midday|midnight)\b""").find(s)?.let { m ->
        c += Match(TimeOfDay(if (m.groupValues[1] == "midnight") LocalTime.MIDNIGHT else LocalTime.NOON, false), m.range)
    }
    rx("""\b(half|quarter) (past|to) (${Lex.NUM})\b""").find(s)?.let { m ->
        val base = Lex.parseNum(m.groupValues[3])
        val mins = if (m.groupValues[1] == "half") 30 else 15
        val (h, mm) = if (m.groupValues[2] == "past") base to mins else ((if (base == 1) 12 else base - 1) to 60 - mins)
        resolveTime(h, mm, null, hint)?.let { c += Match(it, m.range) }
    }
    return pick(c)
}

/** "2 to 3pm", "from 9 to 5", "between 2 and 3:30pm", "7-8am": a start time and how long it lasts. */
internal fun findRange(s: String, hint: Daypart?): Match<Pair<TimeOfDay, Duration>>? {
    val m = rx("""\b(from |between |at )?(\d{1,2})(?::(\d{2}))? ?(am|pm)? ?(?:to|-|until|till|and) ?(\d{1,2})(?::(\d{2}))? ?(am|pm)?\b""").find(s) ?: return null
    val lead = m.groupValues[1]; val m1 = m.groupValues[4].ifEmpty { null }; val m2 = m.groupValues[7].ifEmpty { null }
    // "2 to 3" alone is too easily something else ("bring 2 to 3 people"): ask for a lead word, a colon time or am/pm.
    val clocky = m.groupValues[3].isNotEmpty() || m.groupValues[6].isNotEmpty() || m1 != null || m2 != null
    if (lead.isEmpty() && !clocky) return null
    if (lead == "between " && !s.substring(m.range.first, m.range.last + 1).contains(" and ")) return null
    val h1 = m.groupValues[2].toInt(); val h2 = m.groupValues[5].toInt()
    val min1 = m.groupValues[3].ifEmpty { "0" }.toInt(); val min2 = m.groupValues[6].ifEmpty { "0" }.toInt()
    // One am/pm covers both ends unless that would make the end come first ("11 to 1pm").
    var a = resolveTime(h1, min1, m1 ?: m2, hint) ?: return null
    val b = resolveTime(h2, min2, m2 ?: m1, hint) ?: return null
    if (m1 == null && m2 != null && a.time.isAfter(b.time)) a = resolveTime(h1, min1, "am", hint) ?: return null
    if (!b.time.isAfter(a.time)) return null
    return Match(a to Duration.between(a.time, b.time), m.range)
}

/** A bare number as an answer to "At what time?" ("10", "3", "10:30"). */
internal fun bareTime(s: String): TimeOfDay? {
    val m = rx("""^(\d{1,2})(?::(\d{2}))?$""").find(s.trim()) ?: return null
    return resolveTime(m.groupValues[1].toInt(), m.groupValues[2].ifEmpty { "0" }.toInt(), null, null)
}

// ---------------------------------------------------------------- durations

private const val PRE = """(?:(?:for|about|around|roughly|approximately|maybe|takes?) )*"""

internal fun findDuration(s: String): Match<Duration>? {
    val c = ArrayList<Match<Duration>>()
    fun n(x: String) = if (x == "a" || x == "an") 1 else Lex.parseNum(x)
    rx("""\b$PRE(?:a )?half (?:an? )?hour\b""").find(s)?.let { c += Match(Duration.ofMinutes(30), it.range) }
    rx("""\b$PRE(${Lex.NUM}|an?) hours? and (?:a )?half\b""").find(s)?.let {
        c += Match(Duration.ofMinutes(n(it.groupValues[1]) * 60L + 30), it.range)
    }
    rx("""\b$PRE(${Lex.NUM}|an?) and (?:a )?half hours?\b""").find(s)?.let {
        c += Match(Duration.ofMinutes(n(it.groupValues[1]) * 60L + 30), it.range)
    }
    rx("""\b$PRE(?:a )?quarter (?:of an? )?hour\b""").find(s)?.let { c += Match(Duration.ofMinutes(15), it.range) }
    rx("""\b$PRE(?:three|3) quarters (?:of an? )?hour\b""").find(s)?.let { c += Match(Duration.ofMinutes(45), it.range) }
    rx("""\b$PRE(\d+\.\d+) hours?\b""").find(s)?.let {
        c += Match(Duration.ofMinutes((it.groupValues[1].toDouble() * 60).toLong()), it.range)
    }
    rx("""\b$PRE(${Lex.NUM}|an?) (?:hours?|hrs?)(?: and (${Lex.NUM}) (?:minutes?|mins?))?\b""").find(s)?.let {
        val extra = it.groupValues[2].let { g -> if (g.isEmpty()) 0 else Lex.parseNum(g) }
        c += Match(Duration.ofMinutes(n(it.groupValues[1]) * 60L + extra), it.range)
    }
    rx("""\b$PRE(${Lex.NUM}) (?:minutes?|mins?)\b""").find(s)?.let {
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

    rx("""\bevery other (day|week)\b""").find(s)?.let {
        c += Match(Recurrence(if (it.groupValues[1] == "day") Freq.DAILY else Freq.WEEKLY, 2), it.range)
    }
    rx("""\bevery other ($wdList)\b""").find(s)?.let { c += Match(Recurrence(Freq.WEEKLY, 2, days(it.groupValues[1])), it.range) }
    rx("""\bevery (${Lex.NUM}) (days?|weeks?|months?)\b""").find(s)?.let {
        val f = when { it.groupValues[2].startsWith("day") -> Freq.DAILY; it.groupValues[2].startsWith("week") -> Freq.WEEKLY; else -> Freq.MONTHLY }
        val n = Lex.parseNum(it.groupValues[1])
        if (n >= 1) c += Match(Recurrence(f, n), it.range)
    }
    rx("""\bevery (?:day|morning|evening|night)\b|\bdaily\b""").find(s)?.let { c += Match(Recurrence(Freq.DAILY), it.range) }
    rx("""\bevery weekday\b|\b(?:on )?weekdays\b""").find(s)?.let {
        c += Match(Recurrence(Freq.WEEKLY, 1, DayOfWeek.values().filter { d -> d.value <= 5 }.toSet()), it.range)
    }
    rx("""\bevery ($wdList)\b""").find(s)?.let { c += Match(Recurrence(Freq.WEEKLY, 1, days(it.groupValues[1])), it.range) }
    rx("""\b(?:on )?((?:${Lex.WD})s(?:(?: and | )(?:${Lex.WD})s?)*)\b""").find(s)?.let {
        c += Match(Recurrence(Freq.WEEKLY, 1, days(it.groupValues[1])), it.range)
    }
    rx("""\bweekly\b|\bevery week\b""").find(s)?.let { c += Match(Recurrence(Freq.WEEKLY), it.range) }
    rx("""\bmonthly\b|\bevery month\b""").find(s)?.let { c += Match(Recurrence(Freq.MONTHLY), it.range) }
    return pick(c)
}
