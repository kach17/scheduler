package sched.core

import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import kotlin.system.exitProcess

// Tiny dependency-free test harness: `./gradlew :core:checks` (or run main directly).
private var failures = 0
private var total = 0

private fun check(name: String, block: () -> Unit) {
    total++
    try { block(); println("ok    $name") } catch (e: Throwable) { failures++; println("FAIL  $name\n        ${e.message}") }
}
private fun <T> eq(actual: T, expected: T, what: String = "") {
    if (actual != expected) throw AssertionError("$what expected <$expected> but was <$actual>")
}
private fun isTrue(c: Boolean, msg: String) { if (!c) throw AssertionError(msg) }

// Monday 7 Dec 2026, 08:00
private val NOW = LocalDateTime.of(2026, 12, 7, 8, 0)
private val parser = Parser()
private fun dt(d: Int, h: Int, m: Int = 0, month: Int = 12) = LocalDateTime.of(2026, month, d, h, m)
private fun D(d: Int, month: Int = 12) = LocalDate.of(2026, month, d)
private fun T(h: Int, m: Int = 0) = LocalTime.of(h, m)
private fun mins(m: Long) = Duration.ofMinutes(m)

private class Env(val clock: FixedClock = FixedClock(NOW), val busy: MutableList<TimeRange> = mutableListOf(),
                  settings: Settings = Settings()) {
    val repo = InMemoryItemRepository()
    val changes = mutableListOf<List<Change>>()
    val svc = ScheduleService(repo, { w -> busy.filter { it.overlaps(w) } }, clock, { settings }, { changes += it })
    fun appt(title: String, start: LocalDateTime, minutes: Long = 60) = repo.save(
        Item(kind = Kind.APPOINTMENT, title = title, start = start, end = start.plusMinutes(minutes)))
    fun task(title: String, start: LocalDateTime?, minutes: Long, status: Status = Status.PENDING) = repo.save(
        Item(kind = Kind.TASK, title = title, start = start, end = start?.plusMinutes(minutes), estimate = mins(minutes), status = status))
}

/** The item a flexible task was saved as (flexible tasks are saved at once; there is no confirm step). */
private fun Outcome.saved(): Item =
    (this as? Outcome.Applied)?.changes?.single()?.after ?: throw AssertionError("expected a saved item but was $this")

private inline fun <reified T> Outcome.expect(): T {
    if (this !is T) throw AssertionError("expected ${T::class.simpleName} but was $this")
    return this
}

// ---- golden corpus: one line per sentence, so every parsing failure we meet stays fixed ----



fun main() {
    check("format: times follow the phone's 12/24-hour setting") {
        val t = java.time.LocalTime.of(16, 5)
        try {
            Fmt.use24Hour = { true };  require(Fmt.time(t) == "16:05") { Fmt.time(t) }
            Fmt.use24Hour = { false }; require(Fmt.time(t) == "4:05 PM") { Fmt.time(t) }; require(Fmt.time(java.time.LocalTime.of(0, 0)) == "12:00 AM")
        } finally { Fmt.use24Hour = { true } }
    }
    check("parser: corpus (every sentence we have met, parsed as expected)") {
        val bad = CORPUS.lines().filter { " => " in it }.mapNotNull { line ->
            val (input, want) = line.split(" => ", limit = 2)
            val got = brief(parser.parse(input, NOW))
            if (got == want.trim()) null else "$input\n          want $want\n          got  $got"
        }
        isTrue(bad.isEmpty(), "\n        " + bad.joinToString("\n        "))
    }
    // ------------------------------------------------------------------ parser
    check("parse: Add an appointment tomorrow at 10") {
        val c = parser.parse("Add an appointment tomorrow at 10.", NOW) as Command.CreateAppointment
        eq(c.title, "Appointment"); eq(c.at.date, D(8)); eq(c.at.time, T(10)); eq(c.missing(), emptyList())
    }
    check("parse: Remind me to buy groceries (asks for when)") {
        val c = parser.parse("Remind me to buy groceries.", NOW) as Command.AddReminder
        eq(c.title, "Buy groceries"); eq(c.missing(), listOf(Slot.WHEN))
    }
    check("parse: Move my dentist appointment to Friday") {
        val c = parser.parse("Move my dentist appointment to Friday.", NOW) as Command.Reschedule
        eq(c.target, "my dentist appointment"); eq(c.at.date, D(11)); eq(c.at.time, null)
    }
    check("parse: What do I have tomorrow") {
        val c = parser.parse("What do I have tomorrow?", NOW) as Command.Query
        eq(c.scope, QueryScope.SCHEDULE); eq(c.range, TimeRange(dt(8, 0), dt(9, 0)))
    }
    check("parse: Mark shopping as completed") {
        eq(parser.parse("Mark shopping as completed.", NOW), Command.Complete("shopping"))
    }
    check("parse: Clean the kitchen (no length said: nothing is missing, length stays unset)") {
        val c = parser.parse("Clean the kitchen.", NOW) as Command.CreateTask
        eq(c.title, "Clean the kitchen"); eq(c.missing(), emptyList()); eq(c.duration, null); eq(c.at.isEmpty, true)
    }
    check("parse: duration in the same sentence") {
        val c = parser.parse("Clean the kitchen for 30 minutes", NOW) as Command.CreateTask
        eq(c.duration, mins(30)); eq(c.title, "Clean the kitchen"); eq(c.missing(), emptyList())
    }
    check("parse: deadline with date, time and word-number duration") {
        val c = parser.parse("Finish the report by Friday at 5 pm, about two hours", NOW) as Command.CreateTask
        eq(c.title, "Finish the report"); eq(c.duration, mins(120))
        eq(c.deadline, When(D(11), T(17))); eq(c.at.isEmpty, true)
    }
    check("parse: deadline without time = end of day") {
        val c = parser.parse("write the essay by friday for 90 minutes", NOW) as Command.CreateTask
        eq(c.deadline?.toDeadline(NOW), dt(11, 23, 59)); eq(c.duration, mins(90))
    }
    check("parse: every N days") {
        val c = parser.parse("water the plants every 3 days at 8 am for 10 minutes", NOW) as Command.CreateTask
        eq(c.recurrence, Recurrence(Freq.DAILY, 3)); eq(c.at.time, T(8)); eq(c.title, "Water the plants")
    }
    check("parse: selected weekdays and 'an hour'") {
        val c = parser.parse("gym every Monday and Wednesday at 6 pm for an hour", NOW) as Command.CreateTask
        eq(c.recurrence, Recurrence(Freq.WEEKLY, 1, setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY)))
        eq(c.at.time, T(18)); eq(c.duration, mins(60)); eq(c.title, "Gym")
    }
    check("parse: weekly / monthly / daily / weekdays") {
        eq((parser.parse("pay rent monthly at 9 am for 5 minutes", NOW) as Command.CreateTask).recurrence, Recurrence(Freq.MONTHLY))
        eq((parser.parse("stretch every day at 7 am for 10 minutes", NOW) as Command.CreateTask).recurrence, Recurrence(Freq.DAILY))
        eq((parser.parse("review inbox every weekday at 9 am for 15 minutes", NOW) as Command.CreateTask).recurrence?.weekdays?.size, 5)
        eq((parser.parse("call mom weekly at 6 pm for 20 minutes", NOW) as Command.CreateTask).recurrence, Recurrence(Freq.WEEKLY))
    }
    check("parse: relative time 'in 2 hours'") {
        val c = parser.parse("remind me in 2 hours to call mom", NOW) as Command.AddReminder
        eq(c.at.toDateTime(NOW), dt(7, 10)); eq(c.title, "Call mom")
    }
    check("parse: explicit date + verb schedule makes an appointment") {
        val c = parser.parse("schedule dentist on december 15th at 3 pm", NOW) as Command.CreateAppointment
        eq(c.title, "Dentist"); eq(c.at, When(D(15), T(15)))
    }
    check("parse: bare hours get a sensible am/pm, daypart overrides") {
        eq((parser.parse("take medicine at half past 7 tonight", NOW) as Command.CreateTask).at, When(D(7), T(19, 30), true))
        eq((parser.parse("add appointment at 3 tomorrow", NOW) as Command.CreateAppointment).at.time, T(15))
        eq((parser.parse("add appointment at 9 tomorrow", NOW) as Command.CreateAppointment).at.time, T(9))
        eq((parser.parse("add appointment at 10:30 am tomorrow", NOW) as Command.CreateAppointment).at, When(D(8), T(10, 30)))
        eq((parser.parse("add appointment at ten thirty tomorrow", NOW) as Command.CreateAppointment).at.time, T(10, 30))
        eq((parser.parse("add appointment at noon tomorrow", NOW) as Command.CreateAppointment).at.time, T(12))
        eq((parser.parse("add appointment at 8 in the evening tomorrow", NOW) as Command.CreateAppointment).at.time, T(20))
    }
    check("parse: 'Friday' is next Friday; 'next Monday' is next week") {
        eq(upcoming(D(7), DayOfWeek.FRIDAY, false), D(11))
        eq(upcoming(D(7), DayOfWeek.FRIDAY, true), D(18))     // Mon -> "next Friday" = following week
        eq(upcoming(D(7), DayOfWeek.MONDAY, true), D(14))
        eq(upcoming(D(11), DayOfWeek.FRIDAY, false), D(18))   // said on a Friday = next week's
    }
    check("parse: queries (week, tasks)") {
        val w = parser.parse("what's on this week", NOW) as Command.Query
        eq(w.range, TimeRange(dt(7, 0), dt(14, 0)))
        eq((parser.parse("show my pending tasks", NOW) as Command.Query).scope, QueryScope.PENDING_TASKS)
    }
    check("parse: cancel / complete variants / unknown") {
        eq(parser.parse("cancel the dentist appointment", NOW), Command.Cancel("the dentist appointment"))
        eq(parser.parse("I finished the laundry", NOW), Command.Complete("the laundry"))
        eq(parser.parse("done with shopping", NOW), Command.Complete("shopping"))
        eq(parser.parse("   ", NOW) is Command.Unknown, true)
    }
    check("parse: keeps capitalisation, strips filler, bare verbs ask which one") {
        eq((parser.parse("call John at 5", NOW) as Command.CreateTask).title, "Call John")
        eq((parser.parse("Meeting with Anna tomorrow at 3 for an hour", NOW) as Command.CreateAppointment).title, "Meeting with Anna")
        val c = parser.parse("clean the bathroom it takes about forty five minutes", NOW) as Command.CreateTask
        eq(c.title, "Clean the bathroom"); eq(c.duration, mins(45))
        eq(parser.parse("cancel", NOW).let { (it as Command.Cancel).missing() }, listOf(Slot.TARGET))
        eq(parser.parse("Add a dentist appointment for tomorrow at 2:30 p.m.", NOW).let { (it as Command.CreateAppointment).at }, When(D(8), T(14, 30)))
    }
    check("parse: answers to clarification questions") {
        val r = parser.parse("remind me to buy groceries", NOW)
        val filled = parser.answer(r, Slot.WHEN, "tomorrow at 5 pm", NOW) as Command.AddReminder
        eq(filled.missing(), emptyList()); eq(filled.at, When(D(8), T(17)))
    }

    // ------------------------------------------------------------------ recurrence
    check("recurrence: every 3 days, weekdays, monthly clamp") {
        eq(Recurrence(Freq.DAILY, 3).datesBetween(D(7), D(7), D(20)), listOf(D(7), D(10), D(13), D(16), D(19)))
        val mw = Recurrence(Freq.WEEKLY, 1, setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY))
        eq(mw.datesBetween(D(7), D(7), D(16)), listOf(D(7), D(9), D(14), D(16)))
        eq(Recurrence(Freq.MONTHLY).datesBetween(LocalDate.of(2027, 1, 31), LocalDate.of(2027, 1, 31), LocalDate.of(2027, 3, 31)),
            listOf(LocalDate.of(2027, 1, 31), LocalDate.of(2027, 2, 28), LocalDate.of(2027, 3, 31)))
        eq(Recurrence(Freq.WEEKLY, 2).datesBetween(D(7), D(7), D(28)), listOf(D(7), D(21)))
    }
    check("recurrence: each occurrence has its own completion status") {
        val item = Item(kind = Kind.TASK, title = "Pills", start = dt(7, 9), end = dt(7, 9, 5), recurrence = Recurrence(Freq.DAILY), doneDates = setOf(D(8)))
        val occ = item.occurrencesBetween(dt(7, 0), dt(10, 0))
        eq(occ.map { it.date to it.done }, listOf(D(7) to false, D(8) to true, D(9) to false))
    }

    // ------------------------------------------------------------------ the brief's example flow
    check("flow: 'Clean the kitchen' is saved at once with the fixed 15 min, no questions, undo removes it") {
        val e = Env()
        val a = e.svc.say("Clean the kitchen.").expect<Outcome.Applied>()
        val item = e.repo.all().single()
        eq(item.title, "Clean the kitchen")
        eq(item.start, dt(7, 8, 15)); eq(item.end, dt(7, 8, 30))            // 15 min lead time, 15 min default length
        eq(e.changes.size, 1)
        e.svc.undo(a)
        eq(e.repo.all().size, 0)
    }
    check("flow: a length that was said is used, not the default") {
        val e = Env()
        e.svc.say("Clean the kitchen for 45 minutes").expect<Outcome.Applied>()
        eq(e.repo.all().single().let { it.end!!.let { end -> java.time.Duration.between(it.start, end) } }, mins(45))
    }
    check("flow: 'call mom at 4pm for half an hour' keeps the time and the length") {
        val e = Env()
        e.svc.say("call mom at 4pm for half an hour").expect<Outcome.Applied>()
        val it = e.repo.all().single()
        eq(it.start, dt(7, 16, 0)); eq(it.end, dt(7, 16, 30))
    }
    check("flow: 'call mom at 4pm' keeps the time and gets the default length") {
        val e = Env()
        e.svc.say("call mom at 4pm").expect<Outcome.Applied>()
        val it = e.repo.all().single()
        eq(it.start, dt(7, 16, 0)); eq(it.end, dt(7, 16, 15))
    }

    // ------------------------------------------------------------------ scheduling rules
    check("slots: skip existing appointments, keep a buffer") {
        val e = Env(); e.appt("Meeting", dt(7, 8), 60)
        val p = e.svc.say("clean the kitchen for 30 minutes").saved()
        eq(p.start, dt(7, 9, 15))        // 09:00 end + 10 min buffer, rounded to 15
    }
    check("slots: never inside sleep, rolls to morning") {
        val e = Env(FixedClock(dt(7, 22, 45)))
        val p = e.svc.say("read for 30 minutes").saved()
        eq(p.start, dt(8, 7, 0))
    }
    check("slots: a date or daypart narrows where a task lands, and is never dropped") {
        val e = Env()
        eq(e.svc.say("call mom tomorrow").saved().start!!.toLocalDate(), D(8), "date-only task lands on that day")
        val m = e.svc.say("call dad tomorrow morning").saved().start!!
        isTrue(m.toLocalDate() == D(8) && m.hour in 6..11, "morning window, got $m")
        val ev = e.svc.say("run tomorrow evening").saved().start!!
        isTrue(ev.toLocalDate() == D(8) && ev.hour in 17..21, "evening window, got $ev")
        val tn = e.svc.say("tidy up tonight").saved().start!!
        isTrue(tn.toLocalDate() == D(7) && tn.hour in 18..22, "tonight window, got $tn")
    }
    check("slots: a full daypart falls back to the rest of that day") {
        val e = Env(); e.busy += TimeRange(dt(8, 6), dt(8, 12))
        val p = e.svc.say("call mom tomorrow morning").saved().start!!
        eq(p.toLocalDate(), D(8)); isTrue(p.hour >= 12, "after the busy morning, got $p")
    }
    check("intents: a sentence is claimed by one intent, or the overlap is declared and the earlier one wins") {
        // Overlaps we accept on purpose. The first name is earlier in the list, so it wins.
        val declared = mapOf(
            "next+question" to "'what's next' is a question word but is about the schedule",
            "query+question" to "'what/how ... on friday' is a schedule question; any other question is not",
            "shift+reschedule" to "'move X 15 minutes later' is a shift, 'move X to 5pm' a reschedule",
        )
        val undeclared = CORPUS.lines().filter { " => " in it }.map { it.substringBefore(" => ") }.mapNotNull { sentence ->
            val c = parser.claimedBy(sentence, NOW)
            if (c.size > 1 && c.joinToString("+") !in declared) "$sentence -> ${c.joinToString("+")}" else null
        }
        isTrue(undeclared.isEmpty(), "undeclared overlaps; reorder the intents or declare the overlap:\n        " + undeclared.joinToString("\n        "))
    }
    check("effects: every command does what effectOf declares") {
        // One example per command. A new command needs a line here, and must behave as declared.
        fun world() = Env().also { e ->
            e.appt("Dentist", dt(9, 10)); e.task("Report", null, 30)
            e.repo.save(Item(kind = Kind.APPOINTMENT, title = "Judo", start = dt(8, 19, 15), end = dt(8, 20, 45), recurrence = Recurrence(Freq.WEEKLY, 1, setOf(DayOfWeek.TUESDAY))))
        }
        val examples = mapOf(
            "call mom at 4pm" to Effect.APPLY, "dentist appointment tomorrow at 3pm" to Effect.APPLY, "remind me at 5pm to stretch" to Effect.APPLY,
            "finish the report" to Effect.APPLY, "skip judo" to Effect.APPLY,
            "move the dentist to 3pm tomorrow" to Effect.CONFIRM, "push the dentist back by 30 minutes" to Effect.CONFIRM, "cancel the dentist" to Effect.CONFIRM,
            "what's on tomorrow" to Effect.READ, "what is the capital of france" to Effect.READ,
        )
        val seen = mutableSetOf<String>()
        for ((say, want) in examples) {
            val cmd = parser.parse(say, NOW)
            eq(effectOf(cmd), want, "declared effect of '$say'")
            val out = world().svc.handle(cmd)
            val got = when (out) { is Outcome.Applied -> Effect.APPLY; is Outcome.Proposed -> Effect.CONFIRM; else -> Effect.READ }
            eq(got, want, "'$say' -> $out")
            seen += cmd::class.simpleName!!
        }
        eq(seen.size, 10, "one example for each of the 10 command types: $seen")
    }
    check("skip: one occurrence of a repeating item, then the next is untouched") {
        val e = Env()
        val judo = e.repo.save(Item(kind = Kind.APPOINTMENT, title = "Judo", start = dt(8, 19, 15), end = dt(8, 20, 45),
            recurrence = Recurrence(Freq.WEEKLY, 1, setOf(DayOfWeek.TUESDAY))))
        val a = e.svc.say("skip judo").expect<Outcome.Applied>()
        eq(a.changes.single().after!!.skippedDates, setOf(D(8)), "next Tuesday skipped")
        eq(judo.occurrencesBetween(dt(7, 0), dt(16, 0)).size, 2, "before skipping")
        eq(a.changes.single().after!!.occurrencesBetween(dt(7, 0), dt(16, 0)).map { it.date }, listOf(D(15)), "after skipping")
        e.svc.undo(a)
        eq(e.repo.get(judo.id)!!.skippedDates, emptySet<LocalDate>(), "undo restores")
    }
    check("skip: a named day, and a day with no occurrence says so") {
        val e = Env()
        e.repo.save(Item(kind = Kind.APPOINTMENT, title = "Judo", start = dt(8, 19, 15), end = dt(8, 20, 45),
            recurrence = Recurrence(Freq.WEEKLY, 1, setOf(DayOfWeek.TUESDAY))))
        eq(e.svc.say("skip judo on december 15").expect<Outcome.Applied>().changes.single().after!!.skippedDates, setOf(D(15)))
        e.svc.say("skip judo wednesday").expect<Outcome.Invalid>()     // Judo is on Tuesdays
    }
    check("skip: a single item is left out, not deleted") {
        val e = Env(); e.appt("Dentist", dt(9, 10))
        eq(e.svc.say("skip the dentist").expect<Outcome.Applied>().changes.single().after!!.status, Status.SKIPPED)
    }
    check("shift: moves an item by the amount and never silently") {
        val e = Env(); e.appt("Meeting", dt(7, 14), 60)
        val p = e.svc.say("push the meeting back by 30 minutes").expect<Outcome.Proposed>()
        eq(p.proposal.changes.single().after!!.start, dt(7, 14, 30))
        eq(p.proposal.changes.single().after!!.end, dt(7, 15, 30))
        val q = e.svc.say("move the meeting 15 minutes earlier").expect<Outcome.Proposed>()
        eq(q.proposal.changes.single().after!!.start, dt(7, 13, 45))
    }
    check("shift: refuses the past and crossing midnight") {
        val e = Env(); e.appt("Early", dt(7, 8, 30), 30); e.appt("Late", dt(7, 23, 30), 30)
        e.svc.say("move early 1 hour earlier").expect<Outcome.Invalid>()
        e.svc.say("push late back by an hour").expect<Outcome.Invalid>()
    }
    check("slots: never in the past, never overlapping (property)") {
        val e = Env(); e.appt("A", dt(7, 9), 45); e.appt("B", dt(7, 11), 120); e.busy += TimeRange(dt(7, 14), dt(7, 15))
        val taken = mutableListOf<TimeRange>()
        repeat(6) { i ->
            e.clock.current = NOW.plusMinutes(7L * i)
            val p = e.svc.say("task number $i for 40 minutes").saved()
            val it = p
            val r = TimeRange(it.start!!, it.end!!)
            isTrue(!r.start.isBefore(e.clock.current), "in the past: $r")
            for (x in e.repo.all().filter { o -> o.id != it.id }) isTrue(!TimeRange(x.start!!, x.end!!).overlaps(r), "overlaps ${x.title}")
            isTrue(!e.busy.any { it.overlaps(r) }, "overlaps calendar event")
            isTrue(r.duration == mins(40), "split or resized")
            taken += r
        }
    }
    check("slots: tasks are never split; too long for any gap -> no slot") {
        val e = Env(); e.busy += TimeRange(dt(7, 8), dt(8, 8))              // everything busy for 24 h
        val o = e.svc.say("deep work for 3 hours").expect<Outcome.NoSlot>()
        eq(o.canExtend, true)
    }
    check("slots: 24 h default, extended search only on request") {
        val e = Env(); e.busy += TimeRange(dt(7, 8), dt(8, 9))
        e.svc.say("clean for 30 minutes").expect<Outcome.NoSlot>().also { eq(it.canExtend, true) }
        val c = parser.parse("clean for 30 minutes", NOW)
        val p = e.svc.handle(c, extended = true).saved()
        isTrue(p.start!!.isAfter(dt(8, 9)), "should land after the busy block")
    }
    check("slots: respects deadline, explains when impossible") {
        val e = Env()
        val ok = e.svc.say("finish report by tomorrow at 5 pm for 2 hours").saved()
        isTrue(!ok.end!!.isAfter(dt(8, 17)), "past deadline")
        val tight = e.svc.say("finish report by today at 8:30 am for 30 minutes").expect<Outcome.NoSlot>()
        eq(tight.canExtend, false); isTrue(tight.reason is Say.NoSlotBeforeDeadline || tight.reason == Say.DeadlineTooClose, "the reason names the deadline: ${tight.reason}")
        e.svc.say("finish report by today at 7 am for 30 minutes").expect<Outcome.Invalid>()
    }
    check("slots: deadline search can reach beyond 24 h; blocked periods respected") {
        val s = Settings(blocked = Settings().blocked + WeeklyBlock(DayOfWeek.values().toSet(), T(8), T(18), "Work"))
        val e = Env(settings = s)
        val p = e.svc.say("tax return by friday for 2 hours").saved()
        eq(p.start, dt(7, 18, 0))
    }
    check("slots: daily cap protects free time") {
        val e = Env(settings = Settings(dailyCap = Duration.ofHours(2)))
        e.appt("Long", dt(7, 9), 90)
        val p = e.svc.say("clean for 45 minutes").saved()
        eq(p.start!!.toLocalDate(), D(8))
    }
    check("slots: learned duration after two similar tasks") {
        val e = Env(); e.task("Clean the kitchen", dt(6, 9), 30, Status.DONE); e.task("clean the kitchen", dt(5, 9), 40, Status.DONE)
        val p = e.svc.say("Clean the kitchen").saved()
        eq(p.estimate, mins(35))
    }

    // ------------------------------------------------------------------ confirmation rules
    check("confirm: moves and cancels are never silent, undo restores") {
        val e = Env(); val dentist = e.appt("Dentist", dt(9, 10))
        val mv = e.svc.say("Move my dentist appointment to Friday").expect<Outcome.Proposed>()
        eq(e.repo.get(dentist.id)!!.start, dt(9, 10))                       // unchanged until commit
        eq(mv.proposal.changes.single().after!!.start, dt(11, 10))          // keeps the original time of day
        val applied = e.svc.commit(mv.proposal)
        eq(e.repo.get(dentist.id)!!.start, dt(11, 10))
        e.svc.undo(applied); eq(e.repo.get(dentist.id)!!.start, dt(9, 10))
        val cx = e.svc.say("cancel dentist").expect<Outcome.Proposed>()
        eq(e.repo.all().size, 1)
        val done = e.svc.commit(cx.proposal); eq(e.repo.all().size, 0)
        e.svc.undo(done); eq(e.repo.get(dentist.id)!!.title, "Dentist")
    }
    check("confirm: conflicting appointment needs confirmation, clean one applies with undo") {
        val e = Env(); e.appt("Dentist", dt(8, 10))
        val clash = e.svc.say("add appointment tomorrow at 10:30 am").expect<Outcome.Proposed>()
        eq(clash.proposal.warnings.size, 1)
        val clean = e.svc.say("add appointment tomorrow at 3 pm").expect<Outcome.Applied>()
        eq(e.repo.all().size, 2); e.svc.undo(clean); eq(e.repo.all().size, 1)
    }
    check("confirm: existing appointment is never moved to make room") {
        val e = Env(); val a = e.appt("Meeting", dt(7, 9), 60)
        e.svc.say("clean for 30 minutes").expect<Outcome.Applied>()
        eq(e.repo.get(a.id)!!.start, dt(7, 9))
    }
    check("confirm: past times rejected") {
        val e = Env()
        e.svc.say("add appointment today at 7 am").expect<Outcome.Invalid>()
        e.svc.say("remind me today at 6 am to call").expect<Outcome.Invalid>()
    }
    check("confirm: target resolution (not found / ambiguous / picked)") {
        val e = Env(); e.appt("Dentist checkup", dt(9, 10)); e.appt("Dentist cleaning", dt(10, 10))
        e.svc.say("cancel the gym").expect<Outcome.NotFound>()
        val amb = e.svc.say("cancel dentist").expect<Outcome.Ambiguous>()
        eq(amb.candidates.size, 2)
        e.svc.handle(amb.command, chosen = amb.candidates[0]).expect<Outcome.Proposed>()
    }

    // ------------------------------------------------------------------ tasks, queries
    check("tasks: complete (one-off and one recurring occurrence), undo") {
        val e = Env(); val t = e.task("Shopping", dt(7, 17), 60)
        val a = e.svc.say("mark shopping as completed").expect<Outcome.Applied>()
        eq(e.repo.get(t.id)!!.status, Status.DONE); e.svc.undo(a); eq(e.repo.get(t.id)!!.status, Status.PENDING)
        val r = e.repo.save(Item(kind = Kind.TASK, title = "Pills", start = dt(7, 9), end = dt(7, 9, 5), recurrence = Recurrence(Freq.DAILY)))
        e.svc.say("done with pills").expect<Outcome.Applied>()
        eq(e.repo.get(r.id)!!.doneDates, setOf(D(7))); eq(e.repo.get(r.id)!!.status, Status.PENDING)
    }
    check("query: daily agenda includes recurring occurrences, sorted") {
        val e = Env(); e.appt("Dentist", dt(8, 10)); e.repo.save(Item(kind = Kind.TASK, title = "Pills", start = dt(7, 9), end = dt(7, 9, 5), recurrence = Recurrence(Freq.DAILY)))
        val a = e.svc.say("what do I have tomorrow").expect<Outcome.Agenda>()
        eq(a.entries.map { it.item.title }, listOf("Pills", "Dentist"))
        eq(e.svc.say("show my tasks").expect<Outcome.Pending>().tasks.size, 1)
    }
    check("query: what's next is its own short question, not the day's list") {
        for (q in listOf("what's next", "What's next?", "what is next", "what now", "what do I do now", "what's up next"))
            eq((parser.parse(q, NOW) as Command.Query).scope, QueryScope.NEXT, q)
        eq((parser.parse("what do I have today", NOW) as Command.Query).scope, QueryScope.SCHEDULE)
        eq((parser.parse("what do I have next week", NOW) as Command.Query).scope, QueryScope.SCHEDULE)
        val e = Env(); e.appt("Dentist", dt(7, 15)); val done = e.appt("Gym", dt(7, 9))
        e.svc.handle(Command.Complete("Gym"), chosen = done)
        val n = e.svc.say("what's next").expect<Outcome.Next>()
        eq(n.now, NOW); eq(n.entries.map { it.item.title }, listOf("Dentist"))
    }
    check("reminders can be marked done like anything else") {
        val e = Env(); val r = e.repo.save(Item(kind = Kind.REMINDER, title = "Pills", start = dt(7, 9), end = dt(7, 9)))
        e.svc.handle(Command.Complete("Pills"), chosen = r).expect<Outcome.Applied>()
        eq(e.repo.get(r.id)!!.status, Status.DONE)
    }
    check("tasks: recurring task asks for a time if missing; creates series") {
        val e = Env()
        val q = e.svc.say("stretch every day for 10 minutes").expect<Outcome.NeedInfo>()
        eq(q.slot, Slot.TIME)
        val applied = e.svc.reply(q, "7 am").expect<Outcome.Applied>()
        val item = applied.changes.single().after!!
        eq(item.start, dt(8, 7)); eq(item.recurrence, Recurrence(Freq.DAILY))   // 07:00 today has passed
    }

    // ------------------------------------------------------------------ missed tasks
    check("missed: detected, never rescheduled automatically; user chooses") {
        val e = Env(FixedClock(dt(7, 12))); val t = e.task("Laundry", dt(7, 9), 30)
        eq(e.svc.missedTasks().map { it.id }, listOf(t.id))
        eq(e.repo.get(t.id)!!.start, dt(7, 9))                               // untouched
        val p = e.svc.resolveMissed(t, MissedAction.RESCHEDULE).expect<Outcome.Proposed>()
        isTrue(p.proposal.changes.single().after!!.start!!.isAfter(dt(7, 12)), "must be in the future")
        e.svc.resolveMissed(t, MissedAction.LEAVE_PENDING); eq(e.svc.missedTasks().size, 0)
        eq(e.repo.get(t.id)!!.status, Status.PENDING)
        val t2 = e.task("Dishes", dt(7, 10), 30)
        e.svc.resolveMissed(t2, MissedAction.SKIP); eq(e.repo.get(t2.id)!!.status, Status.SKIPPED)
    }
    check("missed: rescheduling a missed task leaves other tasks where they are") {
        val e = Env(FixedClock(dt(7, 12))); val missed = e.task("Laundry", dt(7, 9), 30); val other = e.task("Call", dt(7, 13), 30)
        val p = e.svc.resolveMissed(missed, MissedAction.RESCHEDULE).expect<Outcome.Proposed>()
        eq(p.proposal.changes.size, 1); eq(e.repo.get(other.id)!!.start, dt(7, 13))
    }

    // ------------------------------------------------------------------ reminders
    check("reminders: appointment 10 min before, task at start, deadline warning, done skipped") {
        val s = Settings()
        val a = Item(id = 1, kind = Kind.APPOINTMENT, title = "A", start = dt(7, 14), end = dt(7, 15))
        val t = Item(id = 2, kind = Kind.TASK, title = "T", start = dt(7, 16), end = dt(7, 17), deadline = dt(7, 20))
        val d = Item(id = 3, kind = Kind.TASK, title = "D", start = dt(7, 10), end = dt(7, 11), status = Status.DONE)
        val tr = ReminderPlanner.plan(listOf(a, t, d), NOW, NOW.plusDays(1), s)
        eq(tr.map { it.at to it.kind }, listOf(
            dt(7, 13, 50) to TriggerKind.REMINDER, dt(7, 16) to TriggerKind.REMINDER, dt(7, 18) to TriggerKind.DEADLINE_WARNING))
    }
    check("reminders: quiet hours delay, but never past the item itself") {
        val s = Settings()
        val early = Item(id = 1, kind = Kind.REMINDER, title = "Early", start = dt(8, 6), end = dt(8, 6))
        val late = Item(id = 2, kind = Kind.REMINDER, title = "Late", start = dt(7, 22, 30), end = dt(7, 22, 30))
        val tr = ReminderPlanner.plan(listOf(early, late), NOW, NOW.plusDays(2), s)
        eq(tr.first { it.itemId == 1L }.at, dt(8, 6))                       // delaying to 08:00 would pass the item: keep
        eq(tr.first { it.itemId == 2L }.at, dt(7, 22, 30))
        val shiftable = Item(id = 3, kind = Kind.APPOINTMENT, title = "Morning", start = dt(8, 8, 5), end = dt(8, 9))
        eq(ReminderPlanner.plan(listOf(shiftable), NOW, NOW.plusDays(2), s).single().at, dt(8, 8, 0))  // 07:55 is quiet -> 08:00
    }
    check("reminders: recurring occurrences, per-occurrence done, snooze") {
        val r = Item(id = 1, kind = Kind.TASK, title = "Pills", start = dt(7, 20), end = dt(7, 20, 5),
            recurrence = Recurrence(Freq.DAILY), doneDates = setOf(D(8)))
        val tr = ReminderPlanner.plan(listOf(r), NOW, dt(10, 12), Settings())
        eq(tr.map { it.occurrence }, listOf(D(7), D(9)))
        eq(ReminderPlanner.snoozeTime(NOW, 10), dt(7, 8, 10))
    }
    check("reminders: follow-up optional, dismiss never completes (status untouched)") {
        val t = Item(id = 1, kind = Kind.TASK, title = "T", start = dt(7, 12), end = dt(7, 13))
        val tr = ReminderPlanner.plan(listOf(t), NOW, NOW.plusDays(1), Settings(followUpMinutes = 15))
        eq(tr.map { it.kind }, listOf(TriggerKind.REMINDER, TriggerKind.FOLLOW_UP))
        eq(t.status, Status.PENDING)
    }

    check("details: repeat and reminder lead time update, undo restores") {
        val e = Env(); val a = e.appt("Gym", dt(8, 18))
        val ap = e.svc.updateDetails(a, Recurrence(Freq.WEEKLY, 1, setOf(DayOfWeek.TUESDAY)), 30)
        eq(e.repo.get(a.id)!!.recurrence?.freq, Freq.WEEKLY); eq(e.repo.get(a.id)!!.reminders, listOf(ReminderRule(30)))
        e.svc.undo(ap); eq(e.repo.get(a.id)!!.recurrence, null); eq(e.repo.get(a.id)!!.reminders, emptyList<ReminderRule>())
        e.svc.updateDetails(a, null, null); eq(e.repo.get(a.id)!!.reminders, emptyList<ReminderRule>())
    }
    check("import: addAll adds everything in one undoable change") {
        val e = Env()
        val items = listOf(Item(kind = Kind.APPOINTMENT, title = "A", start = dt(9, 10), end = dt(9, 11)), Item(kind = Kind.APPOINTMENT, title = "B", start = dt(9, 12), end = dt(9, 13)))
        val ap = e.svc.addAll(items, Say.Imported(2, "file.ics"))
        eq(e.repo.all().size, 2); eq(e.changes.last().size, 2)
        e.svc.undo(ap); eq(e.repo.all().size, 0)
    }

    println("\n${total - failures}/$total checks passed")
    if (failures > 0) exitProcess(1)
}
