package sched.core

import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime

/**
 * What can be read out of a sentence, as a registry. A [Fact] is a typed key; a [Reading] holds one sentence and works out a fact
 * the first time it is asked for, then remembers it. Asking for the date runs only what the date depends on, so a sentence is
 * never read for things nobody wants.
 *
 * Text is consumed: a rule blanks out the words it explained, so the next rule cannot read them again ("every tuesday" is a repeat,
 * not a date; "by friday" is a deadline, not when it happens). That is why rules declare what they must run `after`.
 * What is left over, when everything wanted has been read, is the title.
 *
 * To teach the parser a new kind of fact: add a [Fact], add a [Rule] to [RULES] saying what it must run after, and add its
 * sentences to the corpus.
 */
internal class Fact<T : Any>(val name: String)

internal object F {
    val RECURRENCE = Fact<Recurrence>("recurrence")
    /** "in 20 minutes", "in half an hour": a moment relative to now. */
    val RELATIVE = Fact<When>("relative")
    /** "by friday", "due monday at noon". */
    val DEADLINE = Fact<When>("deadline")
    val DATE = Fact<LocalDate>("date")
    /** A clock time, or the start of a range ("2 to 3pm"). */
    val TIME = Fact<TimeOfDay>("time")
    /** A spoken length, or the length of a range. */
    val DURATION = Fact<Duration>("duration")
    val DAYPART = Fact<DayPart>("daypart")
}

internal class Rule(val fact: Fact<*>, val after: List<Fact<*>>, val run: (Reading) -> Unit)

internal class Reading(text: String, val now: LocalDateTime) {
    /** The words not yet explained by any fact. */
    var rest: String = text; private set
    val today: LocalDate get() = now.toLocalDate()
    /** am/pm hint from the whole sentence ("tonight", "dinner"), taken before any words are consumed. */
    val hint: Daypart? = daypartHint(text)
    private val raw = text
    private val found = HashMap<Fact<*>, Any>()
    private val ran = HashSet<Fact<*>>()

    @Suppress("UNCHECKED_CAST")
    operator fun <T : Any> get(f: Fact<T>): T? { ensure(f); return found[f] as T? }

    @Suppress("UNCHECKED_CAST")
    internal fun peek(f: Fact<*>): Any? = found[f]

    internal fun <T : Any> put(f: Fact<T>, value: T?, consumed: List<IntRange> = emptyList()) {
        if (value != null) found[f] = value
        for (r in consumed.sortedByDescending { it.first }) rest = rest.cut(r)
    }

    internal fun consumeDaypartWords() { rest = rest.replace(DAYPART_WORDS, " ") }
    internal val original: String get() = raw

    /** The unexplained words, tidied: what is left to become the title. */
    fun residue(): String = rest.replace(DAYPART_WORDS, " ").squeeze()

    private fun ensure(f: Fact<*>) {
        if (!ran.add(f)) return
        val rule = RULES.first { it.fact === f }
        rule.after.forEach { ensure(it) }
        rule.run(this)
    }
}

private val DEADLINE_KW = Regex("""\b(?:by|before|due on|due|until|no later than)\b""")
private val RELATIVE = Regex("""\bin (?:half an hour|(${Lex.NUM}|an?) (hours?|hrs?|minutes?|mins?))\b""")
internal val DAYPART_WORDS = Regex("""\b(?:(?:in the|this) )?(?:morning|afternoon|evening)\b|\btonight\b""")

/** Listed in the order they must run; `after` makes the dependency explicit so a request for one fact pulls in what it needs. */
internal val RULES: List<Rule> = listOf(
    Rule(F.RECURRENCE, emptyList()) { r ->
        findRecurrence(r.rest)?.let { r.put(F.RECURRENCE, it.value, listOf(it.range)) }
    },
    Rule(F.RELATIVE, listOf(F.RECURRENCE)) { r ->
        RELATIVE.find(r.rest)?.let { m ->
            val mins = if (m.groupValues[1].isEmpty()) 30L else {
                val n = m.groupValues[1].let { if (it == "a" || it == "an") 1 else Lex.parseNum(it) }
                if (m.groupValues[2].startsWith("h")) n * 60L else n.toLong()
            }
            val target = r.now.plusMinutes(mins)
            r.put(F.RELATIVE, When(target.toLocalDate(), target.toLocalTime()), listOf(m.range))
        }
    },
    // Deadline: keyword followed closely by a date and/or time.
    Rule(F.DEADLINE, listOf(F.RECURRENCE, F.RELATIVE)) { r ->
        DEADLINE_KW.find(r.rest)?.let { kw ->
            val tailStart = kw.range.last + 1
            val tail = r.rest.substring(tailStart)
            val d = findDate(tail, r.today)?.takeIf { it.range.first <= 4 }
            val tm = findTime(tail, r.hint)?.takeIf { it.range.first <= 4 || (d != null && it.range.first - d.range.last <= 6) }
            if (d != null || tm != null) {
                r.put(F.DEADLINE, When(d?.value, tm?.value?.time, tm?.value?.assumed ?: false), listOfNotNull(
                    kw.range, d?.range?.let { (tailStart + it.first)..(tailStart + it.last) },
                    tm?.range?.let { (tailStart + it.first)..(tailStart + it.last) },
                ))
            }
        }
    },
    // A relative moment ("in 20 minutes") already says when, so no date or time is read.
    Rule(F.DATE, listOf(F.RECURRENCE, F.RELATIVE, F.DEADLINE)) { r ->
        if (r.peek(F.RELATIVE) == null) findDate(r.rest, r.today)?.let { r.put(F.DATE, it.value, listOf(it.range)) }
    },
    Rule(F.TIME, listOf(F.DATE)) { r ->
        if (r.peek(F.RELATIVE) == null) {
            val range = findRange(r.rest, r.hint)
            val tm = if (range != null) Match(range.value.first, range.range) else findTime(r.rest, r.hint)
            if (range != null) r.put(F.DURATION, range.value.second)
            if (tm != null) { r.put(F.TIME, tm.value, listOf(tm.range)); r.consumeDaypartWords() }
        }
    },
    Rule(F.DURATION, listOf(F.TIME)) { r ->
        findDuration(r.rest)?.let { m -> r.put(F.DURATION, r.peek(F.DURATION) as? Duration ?: m.value, listOf(m.range)) }
    },
    Rule(F.DAYPART, emptyList()) { r -> r.put(F.DAYPART, findDayPart(r.original)) },
)

internal object Extractor {
    /** Like [run], for a short spoken answer ("5", "tomorrow", "at 6"): a bare number is read as a time of day. */
    fun reply(t: String, now: LocalDateTime): Extracted {
        val ex = run(t, now)
        if (ex.at.time != null) return ex
        val bare = bareTime(t) ?: return ex
        return ex.copy(at = ex.at.merge(When(null, bare.time, bare.assumed)))
    }

    /** Reads everything a new item can say: used for create, for replies to questions, and to tell a completion from a new task. */
    fun run(t: String, now: LocalDateTime): Extracted {
        val r = Reading(t, now)
        val recurrence = r[F.RECURRENCE]
        val relative = r[F.RELATIVE]
        val deadline = r[F.DEADLINE]
        val date = r[F.DATE]
        val time = r[F.TIME]
        val duration = r[F.DURATION]
        val part = r[F.DAYPART]
        val at = relative ?: When(date, time?.time, time?.assumed ?: false)
        return Extracted(r.residue(), at, deadline, duration, recurrence, part)
    }
}
