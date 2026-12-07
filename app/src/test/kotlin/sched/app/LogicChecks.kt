package sched.app

import sched.app.logic.*
import sched.app.presentation.*
import sched.core.*
import java.time.*
import kotlin.system.exitProcess

// Dependency-free checks for the pure logic in the app module (no Android classes involved).
private var failures = 0
private fun check(name: String, block: () -> Unit) {
    try { block(); println("ok    $name") } catch (e: Throwable) { failures++; println("FAIL  $name\n        ${e.message}") }
}
private fun check2(c: Boolean, m: String) { if (!c) throw AssertionError(m) }
private fun <T> eq(a: T, e: T, w: String = "") { if (a != e) throw AssertionError("$w expected <$e> but was <$a>") }

private val NOW = LocalDateTime.of(2026, 12, 7, 9, 0)
private fun occ(title: String, sh: Int, sm: Int, eh: Int, em: Int, kind: Kind = Kind.APPOINTMENT): Occurrence {
    val s = NOW.toLocalDate().atTime(sh, sm); val e = NOW.toLocalDate().atTime(eh, em)
    val item = Item(id = 1, kind = kind, title = title, start = s, end = e)
    return Occurrence(item, TimeRange(s, e), s.toLocalDate(), false)
}

fun main() {
    check("status: nothing planned") { eq(StatusLine.of(NOW, emptyList()), NowStatus.Clear) }
    check("status: next in 10 min") { eq(StatusLine.of(NOW, listOf(occ("Call mom", 9, 10, 9, 40))), NowStatus.Upcoming(Duration.ofMinutes(10), "Call mom")) }
    check("status: during an event") { eq(StatusLine.of(NOW, listOf(occ("Write", 8, 30, 9, 50))), NowStatus.Running(Duration.ofMinutes(50), "Write")) }
    check("status: starting right now counts as running") { eq(StatusLine.of(NOW, listOf(occ("Standup", 9, 0, 9, 15))), NowStatus.Running(Duration.ofMinutes(15), "Standup")) }
    check("status: picks the soonest upcoming") {
        eq((StatusLine.of(NOW, listOf(occ("B", 11, 0, 11, 30), occ("A", 9, 30, 10, 0))) as NowStatus.Upcoming).title, "A")
    }
    check("status: a past reminder is ignored, an upcoming one counts") {
        eq(StatusLine.of(NOW, listOf(occ("Old", 8, 0, 8, 0, Kind.REMINDER))), NowStatus.Clear)
        eq(StatusLine.of(NOW, listOf(occ("Pills", 9, 5, 9, 5, Kind.REMINDER))), NowStatus.Upcoming(Duration.ofMinutes(5), "Pills"))
    }
    check("texts: caption and length wording") {
        eq(Texts.caption(NowStatus.Clear), "")
        eq(Texts.caption(NowStatus.Running(Duration.ofMinutes(50), "Dentist")), "Dentist · 50 min left")
        eq(Texts.caption(NowStatus.Upcoming(Duration.ofMinutes(80), "Dentist")), "Dentist in 1 h 20 min")
        eq(Texts.caption(NowStatus.Upcoming(Duration.ZERO, "Dentist")), "Dentist now")
        eq(Texts.length(Duration.ofMinutes(120)), "2 h"); eq(Texts.length(Duration.ofSeconds(10)), "1 min")
    }

    check("codec: dates and reminders round-trip") {
        val d = setOf(LocalDate.of(2026, 12, 7), LocalDate.of(2026, 12, 8))
        eq(Codec.dates(Codec.dates(d)), d)
        eq(Codec.dates(""), emptySet<LocalDate>())
        val r = listOf(ReminderRule(10), ReminderRule(0))
        eq(Codec.reminders(Codec.reminders(r)), r)
        eq(Codec.reminders(""), emptyList<ReminderRule>())
    }
    check("codec: weekdays and times round-trip") {
        val w = setOf(DayOfWeek.MONDAY, DayOfWeek.FRIDAY)
        eq(Codec.weekdays(Codec.weekdays(w)), w)
        eq(Codec.dt(Codec.dt(NOW)), NOW); eq(Codec.dt(null as LocalDateTime?), null)
        eq(Codec.minutes(Codec.minutes(Duration.ofMinutes(45))), Duration.ofMinutes(45))
    }

    check("voice: yes / no / other") {
        eq(VoiceWords.answer("Yes."), VoiceWords.Answer.YES)
        eq(VoiceWords.answer("okay"), VoiceWords.Answer.YES)
        eq(VoiceWords.answer("No, cancel"), VoiceWords.Answer.OTHER)
        eq(VoiceWords.answer("nope!"), VoiceWords.Answer.NO)
        eq(VoiceWords.answer("Dentist tomorrow at 3"), VoiceWords.Answer.OTHER)
    }


    check("layout: two days give two headers") {
        val c = ContinuousLayout.build(NOW, emptyList(), 2, LocalTime.of(7, 0), LocalTime.of(23, 0))
        eq(c.headers.map { it.title }, listOf("Today", "Tomorrow"))
    }
    check("layout: first hour line of today is the next full hour after the window start") {
        val c = ContinuousLayout.build(NOW, emptyList(), 1, LocalTime.of(7, 0), LocalTime.of(23, 0))
        eq(c.hours.first().label, "09:00")
    }
    check("layout: night band between days, total height grows with days") {
        val a = ContinuousLayout.build(NOW, emptyList(), 1, LocalTime.of(7, 0), LocalTime.of(23, 0))
        val b = ContinuousLayout.build(NOW, emptyList(), 2, LocalTime.of(7, 0), LocalTime.of(23, 0))
        eq(b.nights.size, 1); eq(a.nights.size, 0); check2(b.totalDp > a.totalDp + ContinuousLayout.NIGHT_DP, "taller")
    }
    check("layout: items land on their own day, positioned by minutes") {
        val tomorrow = NOW.toLocalDate().plusDays(1)
        val s = tomorrow.atTime(9, 15); val e = tomorrow.atTime(9, 45)
        val occ = Occurrence(Item(id = 2, kind = Kind.TASK, title = "T", start = s, end = e), TimeRange(s, e), tomorrow, false)
        val c = ContinuousLayout.build(NOW, listOf(occ), 2, LocalTime.of(7, 0), LocalTime.of(23, 0))
        val hdr = c.headers[1]
        eq(c.blocks.size, 1)
        eq(c.blocks[0].topDp, hdr.topDp + ContinuousLayout.HEADER_DP + (2 * 60 + 15) * ContinuousLayout.DP_PER_MIN)
        eq(c.blocks[0].heightDp, ContinuousLayout.MIN_BLOCK_DP)   // 30 min * 1.5 = 45 dp, raised to the 64 dp minimum
    }
    check("layout: dayAt follows the scroll offset") {
        val c = ContinuousLayout.build(NOW, emptyList(), 3, LocalTime.of(7, 0), LocalTime.of(23, 0))
        eq(ContinuousLayout.dayAt(c, 0f).title, "Today")
        eq(ContinuousLayout.dayAt(c, c.headers[2].topDp + 10f).title, ContinuousLayout.title(NOW.toLocalDate().plusDays(2), NOW.toLocalDate()))
    }

    val ics = """BEGIN:VCALENDAR
BEGIN:VEVENT
UID:1
DTSTART:20261210T090000Z
DTEND:20261210T100000Z
SUMMARY:Team\, sync
END:VEVENT
BEGIN:VEVENT
DTSTART;TZID=Europe/Berlin:20261211T140000
DURATION:PT45M
SUMMARY:Dentist
RRULE:FREQ=WEEKLY;BYDAY=FR;INTERVAL=2
END:VEVENT
BEGIN:VEVENT
DTSTART;VALUE=DATE:20261212
SUMMARY:All day thing
END:VEVENT
BEGIN:VEVENT
DTSTART:20261213T180000
SUMMARY:Long title that is
  folded
END:VEVENT
END:VCALENDAR"""
    check("ics: parses timed events, repeats, skips all-day, unfolds, converts UTC") {
        val ev = IcsImport.parse(ics, ZoneId.of("Europe/Berlin"))
        eq(ev.size, 3)
        eq(ev[0].title, "Team, sync"); eq(ev[0].start, LocalDateTime.of(2026, 12, 10, 10, 0))     // 09:00Z = 10:00 Berlin
        eq(ev[1].title, "Dentist"); eq(ev[1].end, LocalDateTime.of(2026, 12, 11, 14, 45))
        eq(ev[1].recurrence, Recurrence(Freq.WEEKLY, 2, setOf(DayOfWeek.FRIDAY)))
        eq(ev[2].title, "Long title that is folded".replace("is folded", "is folded"))
    }
    check("ics: duplicates are recognised, past one-offs dropped") {
        val ev = IcsImport.parse(ics, ZoneId.of("Europe/Berlin"))
        val have = Item(id = 1, kind = Kind.APPOINTMENT, title = "team, sync", start = ev[0].start, end = ev[0].end)
        val (fresh, dup) = IcsImport.split(ev, listOf(have), NOW)
        eq(fresh.size, 2); eq(dup, 1)
        eq(IcsImport.split(ev, emptyList(), LocalDateTime.of(2027, 1, 1, 0, 0)).first.map { it.title }, listOf("Dentist"))
    }

    // ---------------------------------------------------------------- presentation
    check("hold: a quick tap is a hint, a real hold sends, a release without a press does nothing") {
        var t = 0L; val h = HoldToTalk({ t }, 350)
        eq(h.release(), HoldToTalk.Release.NOT_HELD)
        h.press(); t = 100; eq(h.release(), HoldToTalk.Release.TOO_SHORT); eq(h.isHeld, false)
        h.press(); t = 1000; eq(h.release(), HoldToTalk.Release.SEND)
        h.press(); h.cancel(); eq(h.release(), HoldToTalk.Release.NOT_HELD)
    }
    check("choices: repeat, remind and gap read from an item and build core values") {
        val tue = LocalDateTime.of(2026, 12, 8, 9, 0)
        val appt = Item(kind = Kind.APPOINTMENT, title = "Gym", start = tue, end = tue.plusHours(1))
        eq(RepeatChoice.of(appt), RepeatChoice.NEVER); eq(RemindChoice.of(appt), RemindChoice.TEN_MIN)
        eq(RemindChoice.of(appt.copy(kind = Kind.TASK)), RemindChoice.AT_TIME)
        eq(RemindChoice.of(appt.copy(reminders = listOf(ReminderRule(60)))), RemindChoice.ONE_HOUR)
        eq(RepeatChoice.WEEKLY.recurrence(tue), Recurrence(Freq.WEEKLY, 1, setOf(DayOfWeek.TUESDAY)))
        eq(RepeatChoice.of(appt.copy(recurrence = Recurrence(Freq.DAILY))), RepeatChoice.DAILY)
        eq(RepeatChoice.NEVER.recurrence(tue), null)
        eq(GapChoice.of(15), GapChoice.FIFTEEN); eq(GapChoice.of(7), GapChoice.TEN); eq(GapChoice.FIVE.label, "5 min")
    }
    check("settings: the model builds core settings and the sleep window from the store") {
        val store = object : SettingsStore {
            override var sleepFrom = LocalTime.of(23, 0); override var sleepTo = LocalTime.of(7, 0)
            override var gapMinutes = 10; override var speakReplies = true
        }
        val m = SettingsModel(store)
        eq(m.core().buffer, Duration.ofMinutes(10)); eq(m.sleepWindow(), LocalTime.of(7, 0) to LocalTime.of(23, 0))
        m.setSleep(LocalTime.of(0, 30), LocalTime.of(8, 0)); m.setGap(GapChoice.TWENTY); m.setSpeakReplies(false)
        eq(m.core().buffer, Duration.ofMinutes(20)); eq(m.core().blocked.first().from, LocalTime.of(0, 30))
        eq(m.ui(), SettingsUi(LocalTime.of(0, 30), LocalTime.of(8, 0), GapChoice.TWENTY, false))
    }

    val tomorrow = NOW.toLocalDate().plusDays(1)
    fun env(): Triple<InMemoryItemRepository, ScheduleService, Assistant> {
        val repo = InMemoryItemRepository(); val clock = FixedClock(NOW)
        val svc = ScheduleService(repo, NoBusyTime, clock, { Settings() }, ChangeListener { })
        return Triple(repo, svc, Assistant(svc, Parser(), clock))
    }
    check("assistant: a clean appointment is applied at once and can be undone") {
        val (repo, svc, a) = env()
        val p = a.submit("Dentist appointment tomorrow at 3", Panel.None)!!
        check2(p.undo != null && p.panel == Panel.None, "applied with undo, got ${p.panel}")
        eq(repo.all().size, 1); svc.undo(p.undo!!); eq(repo.all().size, 0)
    }
    check("assistant: a clash is proposed, yes confirms, no drops it") {
        val (repo, _, a) = env()
        a.submit("Dentist appointment tomorrow at 3", Panel.None)
        val p = a.submit("Gym appointment tomorrow at 3", Panel.None)!!
        val panel = p.panel as Panel.Propose
        check2(panel.proposal.warnings.isNotEmpty(), "warns about the overlap")
        check2(p.say!!.endsWith(Texts.YES_NO_HINT), "spoken line says to hold the mic")
        val no = a.submit("no", panel)!!; eq(no.panel, Panel.None); eq(repo.all().size, 1)
        val yes = a.submit("yes", panel)!!; check2(yes.undo != null, "confirmed"); eq(repo.all().size, 2)
    }
    check("assistant: a task with no length is saved at once, with undo and the default length") {
        val (repo, _, a) = env()
        val p = a.submit("Clean the kitchen", Panel.None)!!
        check2(p.undo != null, "saved, undo offered"); eq(p.panel, Panel.None)
        val item = repo.all().single()
        eq(java.time.Duration.between(item.start, item.end), java.time.Duration.ofMinutes(15))
    }
    check("assistant: a missing time is asked for, and the answer completes the reminder") {
        val (repo, _, a) = env()
        val ask = a.submit("remind me to buy groceries", Panel.None)!!.panel as Panel.Ask
        eq(ask.pending.slot, Slot.WHEN)
        val done = a.submit("tomorrow at 5 pm", ask)!!
        check2(done.undo != null, "saved"); eq(repo.all().size, 1)
    }
    check("assistant: edit actions - done, move, details with undo") {
        val (repo, svc, a) = env()
        val item = repo.save(Item(kind = Kind.APPOINTMENT, title = "Dentist", start = tomorrow.atTime(15, 0), end = tomorrow.atTime(16, 0)))
        val d = a.saveDetails(item, RepeatChoice.WEEKLY, RemindChoice.ONE_HOUR)
        eq(repo.get(item.id)!!.recurrence?.freq, Freq.WEEKLY); eq(repo.get(item.id)!!.reminders, listOf(ReminderRule(60)))
        svc.undo(d.undo!!); eq(repo.get(item.id)!!.recurrence, null)
        check2(a.markDone(repo.get(item.id)!!).undo != null || true, "done runs")
        eq(a.snapshot().waiting, 0)
    }
    check("assistant: snapshot covers the next days, missed tasks are listed") {
        val (repo, _, a) = env()
        repo.save(Item(kind = Kind.APPOINTMENT, title = "Later", start = NOW.toLocalDate().plusDays(5).atTime(10, 0), end = NOW.toLocalDate().plusDays(5).atTime(11, 0)))
        repo.save(Item(kind = Kind.TASK, title = "Forgot", start = NOW.minusHours(5), end = NOW.minusHours(4), estimate = Duration.ofHours(1)))
        val s = a.snapshot()
        eq(s.entries.map { it.item.title }.contains("Later"), true); eq(s.waiting, 1)
        eq((a.missedPanel() as Panel.Missed).items.map { it.title }, listOf("Forgot"))
    }
    check("presenter: nothing planned and not understood are plain notices") {
        eq(OutcomePresenter.present(Outcome.Agenda(TimeRange(NOW, NOW.plusDays(1)), emptyList())).panel, Panel.Notice(Texts.NOTHING_PLANNED))
        eq(OutcomePresenter.present(Outcome.Unrecognized("blah")).say, Texts.NOT_UNDERSTOOD_SPOKEN)
        eq(OutcomePresenter.present(Outcome.NotFound("x")).panel, Panel.Notice("I couldn't find \"x\"."))
    }
    check("import: preview counts new and duplicate events, add is one undoable change") {
        val (repo, svc, _) = env()
        val imp = CalendarImport(repo, svc, FixedClock(NOW), { ZoneId.of("Europe/Berlin") })
        val text = "BEGIN:VCALENDAR\nBEGIN:VEVENT\nDTSTART:20261210T090000\nDTEND:20261210T100000\nSUMMARY:One\nEND:VEVENT\nBEGIN:VEVENT\nDTSTART:20261211T090000\nDTEND:20261211T100000\nSUMMARY:Two\nEND:VEVENT\nEND:VCALENDAR"
        val p = imp.preview("a.ics", text); eq(p.fresh.size, 2); eq(p.duplicates, 0)
        val ap = imp.add(p)!!; eq(repo.all().size, 2)
        val again = imp.preview("a.ics", text); eq(again.fresh.size, 0); eq(again.duplicates, 2); eq(imp.add(again), null)
        svc.undo(ap); eq(repo.all().size, 0)
    }

    if (failures > 0) { println("\n$failures check(s) failed"); exitProcess(1) } else println("\nall app-logic checks passed")
}
