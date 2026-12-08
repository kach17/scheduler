package sched.app.logic

import sched.core.*
import java.time.*
import java.time.format.DateTimeFormatter

data class IcsEvent(val title: String, val start: LocalDateTime, val end: LocalDateTime, val recurrence: Recurrence?)

/**
 * Minimal, forgiving .ics reader: timed events, simple repeats (daily / weekly with days / monthly).
 * All-day events are skipped on purpose (they don't take a slot of the day). Times are converted to local time.
 * Pure Kotlin, so it is unit-checked here.
 */
object IcsImport {
    /** Title for a calendar event that has none. It becomes the item's title, so it is data, not interface wording. */
    private const val UNTITLED = "Event"

    fun parse(text: String, zone: ZoneId): List<IcsEvent> {
        val lines = unfold(text)
        val out = ArrayList<IcsEvent>()
        var cur: MutableMap<String, Pair<Map<String, String>, String>>? = null
        for (line in lines) {
            when {
                line.equals("BEGIN:VEVENT", true) -> cur = HashMap()
                line.equals("END:VEVENT", true) -> { cur?.let { toEvent(it, zone)?.let(out::add) }; cur = null }
                cur != null -> {
                    val colon = line.indexOf(':'); if (colon < 0) continue
                    val head = line.substring(0, colon).split(';')
                    val params = head.drop(1).mapNotNull { p -> p.split('=', limit = 2).takeIf { it.size == 2 }?.let { it[0].uppercase() to it[1] } }.toMap()
                    cur[head[0].uppercase()] = params to line.substring(colon + 1)
                }
            }
        }
        return out.sortedBy { it.start }
    }

    private fun unfold(text: String): List<String> {
        val out = ArrayList<String>()
        for (raw in text.replace("\r\n", "\n").replace('\r', '\n').split('\n')) {
            if ((raw.startsWith(" ") || raw.startsWith("\t")) && out.isNotEmpty()) out[out.lastIndex] = out.last() + raw.substring(1)
            else out.add(raw)
        }
        return out
    }

    private fun unescape(s: String) = s.replace("\\n", " ").replace("\\N", " ").replace("\\,", ",").replace("\\;", ";").replace("\\\\", "\\").trim()

    private fun toEvent(p: Map<String, Pair<Map<String, String>, String>>, zone: ZoneId): IcsEvent? {
        val (sp, sv) = p["DTSTART"] ?: return null
        if (sp["VALUE"].equals("DATE", true) || sv.length == 8) return null          // all-day
        val start = dateTime(sv, sp["TZID"], zone) ?: return null
        val end = p["DTEND"]?.let { (ep, ev) -> if (ev.length == 8) null else dateTime(ev, ep["TZID"], zone) }
            ?: p["DURATION"]?.let { duration(it.second)?.let(start::plus) }
            ?: start
        if (end.isBefore(start)) return null
        val title = unescape(p["SUMMARY"]?.second ?: "").ifBlank { UNTITLED }
        return IcsEvent(title, start, end, p["RRULE"]?.let { rule(it.second) })
    }

    private val basic = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss")

    private fun dateTime(v: String, tzid: String?, zone: ZoneId): LocalDateTime? = try {
        val utc = v.endsWith("Z")
        val ldt = LocalDateTime.parse(v.removeSuffix("Z").let { if (it.length == 13) it + "00" else it }, basic)
        when {
            utc -> ldt.atZone(ZoneOffset.UTC).withZoneSameInstant(zone).toLocalDateTime()
            tzid != null -> runCatching { ldt.atZone(ZoneId.of(tzid)).withZoneSameInstant(zone).toLocalDateTime() }.getOrDefault(ldt)
            else -> ldt                                                                  // floating time = local
        }
    } catch (e: Exception) { null }

    private fun duration(v: String): Duration? = try { Duration.parse(v.removePrefix("+")) } catch (e: Exception) { null }

    private fun rule(v: String): Recurrence? {
        val kv = v.split(';').mapNotNull { it.split('=', limit = 2).takeIf { p -> p.size == 2 }?.let { p -> p[0].uppercase() to p[1] } }.toMap()
        val interval = kv["INTERVAL"]?.toIntOrNull()?.coerceAtLeast(1) ?: 1
        val freq = when (kv["FREQ"]?.uppercase()) { "DAILY" -> Freq.DAILY; "WEEKLY" -> Freq.WEEKLY; "MONTHLY" -> Freq.MONTHLY; else -> return null }
        val days = kv["BYDAY"]?.split(',')?.mapNotNull {
            when (it.takeLast(2).uppercase()) {
                "MO" -> DayOfWeek.MONDAY; "TU" -> DayOfWeek.TUESDAY; "WE" -> DayOfWeek.WEDNESDAY; "TH" -> DayOfWeek.THURSDAY
                "FR" -> DayOfWeek.FRIDAY; "SA" -> DayOfWeek.SATURDAY; "SU" -> DayOfWeek.SUNDAY; else -> null
            }
        }?.toSet().orEmpty()
        return Recurrence(freq, interval, if (freq == Freq.WEEKLY) days else emptySet())
    }

    private fun key(title: String, start: LocalDateTime) = title.trim().lowercase() + "|" + start

    /** Events not yet in the app (same title and start = already here), and how many were duplicates. Past one-offs are dropped. */
    fun split(events: List<IcsEvent>, existing: List<Item>, now: LocalDateTime): Pair<List<IcsEvent>, Int> {
        val have = existing.filter { it.start != null }.map { key(it.title, it.start!!) }.toSet()
        val current = events.filter { it.recurrence != null || !it.end.isBefore(now) }
        val fresh = current.filter { key(it.title, it.start) !in have }
        return fresh to (current.size - fresh.size)
    }

    fun toItem(e: IcsEvent, now: LocalDateTime) = Item(
        kind = Kind.APPOINTMENT, title = e.title, start = e.start, end = e.end,
        recurrence = e.recurrence, created = now, modified = now,
    )
}
