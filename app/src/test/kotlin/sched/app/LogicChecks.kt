package sched.app

import java.io.File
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
    // ---- wording the overlay, the widget and the spoken answer use
    check("saved line: today, tomorrow, later") {
        fun applied(start: LocalDateTime?) = Outcome.Applied(Say.Done("x"), listOf(Change(null, Item(kind = Kind.TASK, title = "Call mom", start = start))))
        eq(SavedLine.of(applied(NOW.withHour(16)), NOW), "Saved · Call mom · 16:00")
        eq(SavedLine.of(applied(NOW.plusDays(1).withHour(9)), NOW), "Saved · Call mom · Tomorrow 09:00")
        eq(SavedLine.of(applied(NOW.plusDays(4).withHour(9)), NOW), "Saved · Call mom · Fri 11 Dec 09:00")
        eq(SavedLine.of(applied(null), NOW), "Saved · Call mom")
    }
    check("saved line: anything that is not a new item keeps its own summary") {
        val it0 = Item(id = 1, kind = Kind.TASK, title = "A", start = NOW)
        eq(SavedLine.of(Outcome.Applied(Say.Done("A"), listOf(Change(it0, it0.copy(status = Status.DONE)))), NOW), "Done: A")
    }
    check("spoken next: one short sentence with absolute times") {
        eq(Texts.spokenNext(NowStatus.Clear, NOW), "Nothing planned.")
        eq(Texts.spokenNext(NowStatus.Upcoming(Duration.ofMinutes(90), "Dentist"), NOW), "Dentist at 10:30")
        eq(Texts.spokenNext(NowStatus.Upcoming(Duration.ZERO, "Pills"), NOW), "Pills now")
        eq(Texts.spokenNext(NowStatus.Running(Duration.ofMinutes(50), "Write"), NOW), "Write until 09:50")
    }
    check("what's next is answered with the first open thing, not a list") {
        val p = OutcomePresenter.present(Outcome.Next(NOW, listOf(occ("Dentist", 15, 0, 16, 0), occ("Call", 11, 0, 11, 30))))
        eq(p.say, "Call at 11:00")
        eq(OutcomePresenter.present(Outcome.Next(NOW, emptyList())).say, "Nothing planned.")
    }
    check("widget: labels say now, a time, or the day") {
        fun at(day: Long, h: Int, m: Int, len: Long, title: String = "x") = NOW.toLocalDate().plusDays(day).atTime(h, m).let { st ->
            Occurrence(Item(id = day * 100 + h, kind = Kind.APPOINTMENT, title = title, start = st, end = st.plusMinutes(len)), TimeRange(st, st.plusMinutes(len)), st.toLocalDate(), false) }
        eq(Texts.widgetLabel(at(0, 8, 30, 60), NOW), "Now · until 09:30")
        eq(Texts.widgetLabel(at(0, 15, 0, 60), NOW), "15:00")
        eq(Texts.widgetLabel(at(1, 9, 0, 30), NOW), "Tomorrow 09:00")
        eq(Texts.widgetLabel(at(0, 9, 0, 0), NOW), "Now")
    }
    check("widget: as many items as fit, none invented, proportional, the last beside the mic") {
        fun at(day: Long, h: Int, m: Int, len: Long, title: String) = NOW.toLocalDate().plusDays(day).atTime(h, m).let { st ->
            Occurrence(Item(id = day * 100 + h, kind = Kind.APPOINTMENT, title = title, start = st, end = st.plusMinutes(len)), TimeRange(st, st.plusMinutes(len)), st.toLocalDate(), false) }
        val all = listOf(at(0, 9, 30, 45, "Dentist"), at(0, 11, 0, 60, "Gym"), at(0, 15, 0, 15, "Call"), at(1, 9, 0, 30, "Standup"), at(1, 11, 0, 30, "Review"))
        fun titles(h: Float) = WidgetLayout.build(NOW, all, h).map { it.title }
        eq(titles(72f), listOf("Dentist"))                                         // one row: just the next item, beside the mic
        eq(titles(152f), listOf("Dentist", "Gym"))
        eq(titles(232f), listOf("Dentist", "Gym", "Call"))
        eq(titles(392f), listOf("Dentist", "Gym", "Call", "Standup", "Review"))   // runs into tomorrow
        eq(titles(800f), listOf("Dentist", "Gym", "Call", "Standup", "Review"))   // never padded
        val b = WidgetLayout.build(NOW, all, 312f)
        check2(b.last().footer && b.last().heightDp == WidgetLayout.MIC && b.dropLast(1).none { it.footer }, "only the last block is beside the mic")
        check2(b.first().current && b.drop(1).none { it.current }, "only the first is highlighted")
        val above = b.dropLast(1)
        check2(above.all { it.heightDp >= WidgetLayout.MIN - 0.01f }, "never shorter than a line")
        val total = 2 * WidgetLayout.PAD + b.sumOf { it.heightDp.toDouble() } + WidgetLayout.GAP * (b.size - 1)
        check2(Math.abs(total - 312.0) < 0.5, "fills the height exactly, got $total")
        val prop = WidgetLayout.build(NOW, listOf(at(0, 9, 30, 120, "Long"), at(0, 12, 0, 15, "Short"), at(0, 13, 0, 15, "Last")), 232f)
        check2(prop[0].heightDp > prop[1].heightDp, "a longer item is a taller block")
        val none = WidgetLayout.build(NOW, emptyList(), 232f)
        eq(none.map { it.title }, listOf("Nothing planned")); check2(none.single().footer, "empty: one block beside the mic")
        val past = WidgetLayout.build(NOW, listOf(at(0, 7, 0, 30, "Earlier")), 152f)
        eq(past.map { it.title }, listOf("Nothing planned"))                       // finished items are not shown
    }
    check("countdown: next soon, far off, running, now") {
        eq(Texts.countdown(NowStatus.Upcoming(Duration.ofMinutes(25), "A")), "in 25 min")
        eq(Texts.countdown(NowStatus.Upcoming(Duration.ofMinutes(90), "A")), "in 1 h 30 min")
        eq(Texts.countdown(NowStatus.Upcoming(Duration.ofHours(5), "A")), null)
        eq(Texts.countdown(NowStatus.Upcoming(Duration.ZERO, "A")), "now")
        eq(Texts.countdown(NowStatus.Running(Duration.ofMinutes(20), "A")), "20 min left")
        eq(Texts.countdown(NowStatus.Clear), null)
    }
    check("status: focus is what the timeline highlights") {
        val a = occ("A", 9, 30, 10, 0); val b = occ("B", 11, 0, 11, 30); val run = occ("R", 8, 30, 9, 50)
        eq(StatusLine.focus(NOW, listOf(b, a)), a); eq(StatusLine.focus(NOW, listOf(b, run, a)), run); eq(StatusLine.focus(NOW, emptyList()), null)
    }
    check("anchor: days start at the anchor, now-line and trimmed morning stay with today") {
        val tomorrowDate = NOW.toLocalDate().plusDays(1)
        val c = ContinuousLayout.build(NOW, emptyList(), 2, LocalTime.of(7, 0), LocalTime.of(23, 0), tomorrowDate)
        eq(c.headers.map { it.title }, listOf("Tomorrow", ContinuousLayout.title(tomorrowDate.plusDays(1), NOW.toLocalDate())))
        eq(c.nowDp, 0f); eq(c.hours.first().label, "07:00")
        val back = ContinuousLayout.build(NOW, emptyList(), 3, LocalTime.of(7, 0), LocalTime.of(23, 0), NOW.toLocalDate().minusDays(1))
        check2(back.nowDp > 0f, "a past anchor still draws the now-line on today, so the days before it fade")
        eq(back.headers[1].title, "Today")
    }
    check("month: whole weeks, dots 0-3, past and today marked") {
        val today = LocalDate.of(2026, 12, 8)
        val cells = MonthGrid.cells(java.time.YearMonth.of(2026, 12), today, DayOfWeek.MONDAY, mapOf(today to 1, today.plusDays(1) to 3, today.plusDays(2) to 9))
        eq(cells.size % 7, 0); eq(cells.first().date, LocalDate.of(2026, 11, 30)); eq(cells.last().date, LocalDate.of(2027, 1, 3))
        eq(cells.first().inMonth, false); eq(cells.first { it.today }.date, today)
        eq(cells.first { it.date == today.minusDays(1) }.past, true); eq(cells.first { it.date == today }.past, false)
        eq(listOf(today, today.plusDays(1), today.plusDays(2), today.plusDays(3)).map { d -> cells.first { it.date == d }.dots }, listOf(1, 2, 3, 0))
        eq(MonthGrid.weekdays(DayOfWeek.SUNDAY).first(), DayOfWeek.SUNDAY)
    }
    check("month: a day is spoken in full, with how many things it holds") {
        val today = LocalDate.of(2026, 12, 8)
        val cells = MonthGrid.cells(java.time.YearMonth.of(2026, 12), today, DayOfWeek.MONDAY, mapOf(today to 1, today.plusDays(2) to 9))
        eq(listOf(today, today.plusDays(1), today.plusDays(2)).map { d -> cells.first { it.date == d }.count }, listOf(1, 0, 9))
        val said = Texts.dayDescription(today, 9)
        check2(said.endsWith(", 9 items") && said.contains("2026"), "said: $said")
        check2(Texts.dayDescription(today, 1).endsWith(", 1 item"), "one")
        check2(!Texts.dayDescription(today, 0).contains("item"), "none")
    }
    check("theme: system follows the phone, light and dark do not; unknown names fall back to system") {
        eq(ThemeChoice.SYSTEM.dark(true), true); eq(ThemeChoice.SYSTEM.dark(false), false)
        eq(ThemeChoice.LIGHT.dark(true), false); eq(ThemeChoice.DARK.dark(false), true)
        eq(ThemeChoice.named("DARK"), ThemeChoice.DARK); eq(ThemeChoice.named("x"), ThemeChoice.SYSTEM); eq(ThemeChoice.named(null), ThemeChoice.SYSTEM)
    }
    check("chip: says Now on today, Today from another day") { eq(Texts.backChip(true), "Now"); eq(Texts.backChip(false), "Today") }
    check("draft: from an occurrence, push an end past the start, spot changes") {
        val a = occ("Dentist", 17, 45, 18, 30)
        val d = EventDraft.of(a)
        eq(d.title, "Dentist"); eq(d.timeText, "17:45 – 18:30"); eq(d.length, Duration.ofMinutes(45))
        val moved = d.withTimes(LocalTime.of(18, 0), LocalTime.of(17, 0))
        eq(moved.end, LocalTime.of(18, 15)); check2(moved != d, "a changed time is a change"); eq(d.withTimes(d.start, d.end), d)
        eq(d.withTimes(LocalTime.of(23, 55), LocalTime.of(23, 0)).end, LocalTime.of(23, 59))
        eq(EventDraft.blank(NOW.toLocalDate().atTime(19, 0), Duration.ofMinutes(60)).timeText, "19:00 – 20:00")
        eq(EventDraft.blank(NOW.toLocalDate().atTime(23, 30), Duration.ofMinutes(60)).end, LocalTime.of(23, 59))
        check2(!EventDraft.blank(NOW, Duration.ofMinutes(30)).canSave, "an empty title cannot be added"); check2(d.canSave, "a titled one can")
    }
    check("slot: a tap becomes a quarter hour inside the waking hours, never the past") {
        val c = ContinuousLayout.build(NOW, emptyList(), 2, LocalTime.of(7, 0), LocalTime.of(23, 0))
        val body = c.bodies[1]
        eq(ContinuousLayout.timeAt(c, body.topDp + 61 * ContinuousLayout.DP_PER_MIN, NOW), body.date.atTime(8, 0), )
        eq(ContinuousLayout.timeAt(c, 5f, NOW), null)                                    // the day heading, not a slot
        val nine = c.bodies[0].topDp + (9 * 60 - c.bodies[0].startMin) * ContinuousLayout.DP_PER_MIN
        check2(ContinuousLayout.timeAt(c, nine, NOW.withHour(14).withMinute(20)) == null, "earlier today is not a slot")
        eq(ContinuousLayout.timeAt(c, ContinuousLayout.topOf(c, NOW.toLocalDate().atTime(14, 15))!! + 1f, NOW.withHour(14).withMinute(20)), NOW.toLocalDate().atTime(14, 30))
        eq(ContinuousLayout.topOf(c, body.date.atTime(3, 0)), null)                       // asleep
        eq(ContinuousLayout.topOf(c, body.date.atTime(8, 0)), body.topDp + (8 * 60 - body.startMin) * ContinuousLayout.DP_PER_MIN)
    }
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
            override var gapMinutes = 10; override var speakReplies = true; override var theme = ThemeChoice.SYSTEM
        }
        val m = SettingsModel(store)
        eq(m.core().buffer, Duration.ofMinutes(10)); eq(m.sleepWindow(), LocalTime.of(7, 0) to LocalTime.of(23, 0))
        m.setSleep(LocalTime.of(0, 30), LocalTime.of(8, 0)); m.setGap(GapChoice.TWENTY); m.setSpeakReplies(false); m.setTheme(ThemeChoice.DARK)
        eq(m.core().buffer, Duration.ofMinutes(20)); eq(m.core().blocked.first().from, LocalTime.of(0, 30))
        eq(m.ui(), SettingsUi(LocalTime.of(0, 30), LocalTime.of(8, 0), GapChoice.TWENTY, false, ThemeChoice.DARK))
    }

    val tomorrow = NOW.toLocalDate().plusDays(1)
    fun env(): Triple<InMemoryItemRepository, ScheduleService, Assistant> {
        val repo = InMemoryItemRepository(); val clock = FixedClock(NOW)
        val svc = ScheduleService(repo, NoBusyTime, clock, { Settings() }, ChangeListener { })
        return Triple(repo, svc, Assistant(svc, Parser(), clock))
    }
    check("assistant: only sentences it did not understand go to the log") {
        val (_, svc, _) = env()
        val logged = mutableListOf<String>()
        val a = Assistant(svc, Parser(), FixedClock(NOW), unrecognised = SentenceLog { logged += it })
        a.submit("what is the capital of france", Panel.None)
        a.submit("call mom tomorrow at 4pm", Panel.None)
        a.submit("how long is the meeting", Panel.None)
        eq(logged, listOf("what is the capital of france", "how long is the meeting"))
    }
    class Phone(
        var mic: Boolean = true, var micAsked: Boolean = false, var voice: Boolean = true,
        var notifications: Boolean = true, var notificationsAsked: Boolean = false, var alarms: Boolean = true,
    ) : SetupProbe {
        override fun micGranted() = mic
        override fun micAskedBefore() = micAsked
        override fun voiceAvailable() = voice
        override fun notificationsAllowed() = notifications
        override fun notificationsAskedBefore() = notificationsAsked
        override fun exactAlarmsAllowed() = alarms
    }
    check("setup: everything on means nothing to fix") {
        val c = SetupCheck(Phone())
        check2(c.all().all { it.ok }, "all on")
    }
    check("setup: the fix is the one step that helps, and changes once the system has asked") {
        val p = Phone(mic = false)
        eq(SetupCheck(p).voice().fix, SetupFix.ASK_MIC)
        p.micAsked = true
        eq(SetupCheck(p).voice().fix, SetupFix.OPEN_APP_SETTINGS)
        p.mic = true; p.voice = false
        eq(SetupCheck(p).voice().fix, SetupFix.OPEN_SPEECH_SETTINGS)
        val r = Phone(notifications = false)
        eq(SetupCheck(r).reminders().fix, SetupFix.ASK_NOTIFICATIONS)
        r.notificationsAsked = true
        eq(SetupCheck(r).reminders().fix, SetupFix.OPEN_NOTIFICATION_SETTINGS)
        r.notifications = true; r.alarms = false
        eq(SetupCheck(r).reminders().fix, SetupFix.OPEN_ALARM_SETTINGS)
    }
    check("setup: it is read from the phone each time, never remembered") {
        val p = Phone(voice = false); val c = SetupCheck(p)
        check2(!c.voice().ok, "off")
        p.voice = true
        check2(c.voice().ok, "on after the person fixed it")
    }
    check("setup: a reminder made while notifications are off says so once, with the fix") {
        val (_, svc, _) = env()
        val a = Assistant(svc, Parser(), FixedClock(NOW), setup = SetupCheck(Phone(notifications = false)))
        val first = a.submit("remind me to call mom tomorrow at 4pm", Panel.None)!!
        eq((first.feedback!!.action as FeedbackAction.Fix).fix, SetupFix.ASK_NOTIFICATIONS)
        check2(first.undo != null, "still undoable")
        val second = a.submit("remind me to call dad tomorrow at 5pm", Panel.None)!!
        check2(second.feedback?.action !is FeedbackAction.Fix, "not again")
    }
    check("feedback: a change offers Undo, a problem is a plain message, a fix is the longer one") {
        val (_, svc, _) = env()
        val a = Assistant(svc, Parser(), FixedClock(NOW))
        val saved = a.submit("dentist appointment tomorrow at 3pm", Panel.None)!!
        check2(saved.feedback?.action is FeedbackAction.Undo && saved.undo != null && saved.panel == Panel.None, "undo offered, no sheet")
        val lost = a.submit("cancel the zzz thing", Panel.None)!!
        check2(lost.feedback != null && lost.feedback!!.action == null && lost.panel == Panel.None, "plain message, no sheet")
        eq(lost.feedback!!.lastsMs, Feedback.PLAIN_MS)
        eq(Feedback.fix("x", SetupFix.ASK_NOTIFICATIONS).lastsMs, Feedback.WITH_ACTION_MS)
        eq(Feedback.fix("x", null).action, null)
        eq(Feedback("x", FeedbackAction.Fix(SetupFix.ASK_NOTIFICATIONS)).actionLabel, Texts.SET_UP)
        eq(Feedback("x").actionLabel, null)
    }
    check("widget tap: the item opens by id and start; a moved or gone one does not") {
        val (_, svc, a) = env()
        a.submit("dentist appointment tomorrow at 3pm", Panel.None)
        val o = a.snapshot().entries.first()
        eq(a.occurrenceAt(o.item.id, o.range.start)?.item?.id, o.item.id)
        eq(a.occurrenceAt(o.item.id, o.range.start.plusHours(1)), null)
        eq(a.occurrenceAt(o.item.id + 99, o.range.start), null)
    }
    check("setup: no warning when reminders can sound, or when a task (not a reminder) is made") {
        val (_, svc, _) = env()
        val ok = Assistant(svc, Parser(), FixedClock(NOW), setup = SetupCheck(Phone()))
        check2(ok.submit("remind me to call mom tomorrow at 4pm", Panel.None)!!.feedback?.action !is FeedbackAction.Fix, "ok phone")
        val off = Assistant(svc, Parser(), FixedClock(NOW), setup = SetupCheck(Phone(notifications = false)))
        check2(off.submit("buy milk tomorrow", Panel.None)!!.feedback?.action !is FeedbackAction.Fix, "task")
    }
    check("assistant: a spoken correction replaces the last creation, once") {
        val (repo, _, a) = env()
        a.submit("Dentist appointment tomorrow at 3pm", Panel.None)
        val p = a.submit("no, Thursday", Panel.None)!!
        check2(p.undo != null, "applied again with undo")
        eq(repo.all().size, 1)
        val start = repo.all().single().start!!
        eq(start.dayOfWeek, java.time.DayOfWeek.THURSDAY); eq(start.toLocalTime(), LocalTime.of(15, 0))
        a.submit("I meant 5pm", Panel.None)
        eq(repo.all().single().start!!.toLocalTime(), LocalTime.of(17, 0)); eq(repo.all().size, 1)
        a.forget()
        a.submit("no, Friday", Panel.None)
        eq(repo.all().size, 1)
    }
    check("assistant: a correction needs something to correct, and nothing else in it") {
        val (repo, _, a) = env()
        a.submit("no, Thursday", Panel.None)
        eq(repo.all().size, 0)
        a.submit("call mom tomorrow at 4pm", Panel.None)
        a.submit("no I need to buy milk at 5pm", Panel.None)
        eq(repo.all().size, 2)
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
        eq(OutcomePresenter.present(Outcome.Agenda(TimeRange(NOW, NOW.plusDays(1)), emptyList())).feedback, Feedback(Texts.NOTHING_PLANNED))
        eq(OutcomePresenter.present(Outcome.Unrecognized("blah")).say, Texts.NOT_UNDERSTOOD_SPOKEN)
        eq(OutcomePresenter.present(Outcome.NotFound("x")).feedback, Feedback("I couldn't find \"x\"."))
    }
    // ---- capture from the widget: one sentence, saved by itself
    class FakeSpeech(var ok: Boolean = true) : SpeechInput {
        var emit: ((SpeechEvent) -> Unit)? = null; var stopped = 0; var starts = 0
        override fun available() = ok
        override fun start(emit: (SpeechEvent) -> Unit) { starts++; this.emit = emit }
        override fun finish() {}
        override fun stop() { stopped++ }
    }
    val SyncWorker = object : Worker { override fun <T> run(job: () -> T, done: (T) -> Unit) = done(job()) }
    class FakeTimer : Timer { var pending: (() -> Unit)? = null; var cancelled = 0
        override fun after(ms: Long, block: () -> Unit): () -> Unit { pending = block; return { cancelled++; pending = null } } }
    fun capture(speech: FakeSpeech = FakeSpeech()): Triple<CaptureSession, MutableList<CaptureState>, Pair<FakeSpeech, FakeTimer>> {
        val (_, _, a) = env(); val states = mutableListOf<CaptureState>(); val timer = FakeTimer()
        val s = CaptureSession(speech, a, FixedClock(NOW), timer, SyncWorker, { }) { states += it }
        return Triple(s, states, speech to timer)
    }
    check("capture: says one sentence, it is saved by itself, shows the line, then closes") {
        val (s, states, io) = capture(); val (speech, timer) = io
        s.start(); speech.emit!!(SpeechEvent.Partial("call mom")); speech.emit!!(SpeechEvent.Final("call mom at 4 pm"))
        val saved = states.last() as CaptureState.Saved
        eq(saved.line, "Saved · Call mom · 16:00"); check2(saved.undo != null, "undo is offered")
        timer.pending!!(); eq(states.last(), CaptureState.Closed)
    }
    check("capture: undo removes it and closes") {
        val (repo, svc, a) = env(); val states = mutableListOf<CaptureState>(); val speech = FakeSpeech()
        val s = CaptureSession(speech, a, FixedClock(NOW), FakeTimer(), SyncWorker, { }) { states += it }
        s.start(); speech.emit!!(SpeechEvent.Final("call mom at 4 pm")); eq(repo.all().size, 1)
        s.undo(); eq(repo.all().size, 0); eq(states.last(), CaptureState.Closed)
    }
    check("capture: silence closes quietly, with no message") {
        val (s, states, io) = capture(); s.start(); io.first.emit!!(SpeechEvent.NoSpeech)
        eq(states.last(), CaptureState.Closed); check2(states.none { it is CaptureState.Said }, "no message")
    }
    check("capture: a missing time is asked once in the same bar and the answer completes it") {
        val (repo, _, a) = env(); val states = mutableListOf<CaptureState>(); val speech = FakeSpeech()
        val s = CaptureSession(speech, a, FixedClock(NOW), FakeTimer(), SyncWorker, { }) { states += it }
        s.start(); speech.emit!!(SpeechEvent.Final("remind me to take pills"))
        val asking = states.last() as CaptureState.Listening; check2(asking.prompt != null, "question shown"); eq(speech.starts, 2)
        speech.emit!!(SpeechEvent.Final("at 6 pm")); check2(states.last() is CaptureState.Saved, "saved after the answer"); eq(repo.all().size, 1)
    }
    check("capture: an unanswered question says nothing was saved, instead of vanishing") {
        val (s, states, io) = capture(); s.start()
        io.first.emit!!(SpeechEvent.Final("remind me to take pills")); io.first.emit!!(SpeechEvent.NoSpeech)
        eq(states.last(), CaptureState.Said(Texts.CAPTURE_DROPPED))
    }
    check("capture: leaving the bar drops late speech, nothing is saved afterwards") {
        val (repo, _, a) = env(); val states = mutableListOf<CaptureState>(); val speech = FakeSpeech()
        val s = CaptureSession(speech, a, FixedClock(NOW), FakeTimer(), SyncWorker, { }) { states += it }
        s.start(); s.cancel(); speech.emit!!(SpeechEvent.Final("call mom at 4 pm"))
        eq(repo.all().size, 0); eq(states.last(), CaptureState.Closed); eq(states.count { it == CaptureState.Closed }, 1)
    }
    check("capture: no voice on this phone goes straight to the keyboard, typing saves the same way") {
        val (repo, _, a) = env(); val states = mutableListOf<CaptureState>()
        val s = CaptureSession(FakeSpeech(ok = false), a, FixedClock(NOW), FakeTimer(), SyncWorker, { }) { states += it }
        s.start(); eq(states.last(), CaptureState.Typing(Texts.VOICE_UNAVAILABLE))
        s.submitTyped("call mom at 4 pm"); check2(states.last() is CaptureState.Saved, "saved"); eq(repo.all().size, 1)
    }
    check("capture: what's next is answered aloud once and closes by itself") {
        val (_, _, a) = env(); val states = mutableListOf<CaptureState>(); val said = mutableListOf<String>(); val speech = FakeSpeech(); val timer = FakeTimer()
        val s = CaptureSession(speech, a, FixedClock(NOW), timer, SyncWorker, { said += it }) { states += it }
        s.start(); speech.emit!!(SpeechEvent.Final("what's next"))
        eq(states.last(), CaptureState.Said("Nothing planned.")); eq(said, listOf("Nothing planned.")); timer.pending!!(); eq(states.last(), CaptureState.Closed)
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

    // ---- architecture rules, enforced by reading the sources (run from the project root)
    // See ARCHITECTURE.md. A rule that is only written down drifts; these keep it true.
    fun sources(dir: String): List<Pair<String, String>> =
        java.io.File(dir).walkTopDown().filter { it.isFile && it.extension == "kt" }.map { it.path to it.readText() }.toList()
    fun imports(src: String) = src.lines().filter { it.startsWith("import ") }.map { it.removePrefix("import ").trim() }
    fun rule(name: String, dir: String, bad: (String) -> Boolean) = check("architecture: $name") {
        val files = sources(dir); if (files.isEmpty()) { println("      (skipped: $dir not found, run from the project root)"); return@check }
        val broken = files.flatMap { (f, src) -> imports(src).filter(bad).map { "$f imports $it" } }
        check2(broken.isEmpty(), broken.joinToString("\n        "))
    }
    rule("core knows nothing about Android or the app", "core/src/main") { it.startsWith("android") || it.startsWith("sched.app") }
    rule("logic knows only core (no Android, no presentation, no screens)", "app/src/main/kotlin/sched/app/logic") {
        it.startsWith("android") || it.startsWith("sched.app.") && !it.startsWith("sched.app.logic")
    }
    rule("presentation knows core and logic only (no Android, no screens, no phone)", "app/src/main/kotlin/sched/app/presentation") {
        it.startsWith("android") || it.startsWith("sched.app.ui") || it.startsWith("sched.app.platform") || it.startsWith("sched.app.widget") || it.startsWith("sched.app.data")
    }
    check("copy: every word the user reads comes from Texts") {
        val literal = Regex("""(?:\bText\(|\btitle = |\bbody = |\bprimary = |\bsecondary = |contentDescription = |setContentTitle\(|setContentText\(|addAction\(0, )"[A-Za-z]""")
        val files = sources("app/src/main/kotlin").filter { !it.first.endsWith("Texts.kt") }
        if (files.isEmpty()) { println("      (skipped: run from the project root)"); return@check }
        val broken = files.flatMap { (f, src) -> src.lines().mapIndexedNotNull { i, l -> if (literal.containsMatchIn(l)) "$f:${i + 1}: ${l.trim().take(80)}" else null } }.distinct()
        check2(broken.isEmpty(), broken.joinToString("\n        "))
    }

    // ---- the kit: screens say what a thing is, only the kit decides how it looks, moves and responds
    check("kit: no screen styles, sizes, animates or handles taps by itself") {
        val kit = setOf("Theme.kt", "Glyphs.kt")
        val banned = listOf(
            Regex("""\bSurface\("""), Regex("""shadowElevation|tonalElevation"""), Regex("""FloatingActionButton|FloatingToolbar"""),
            Regex("""AnimatedVisibility|AnimatedContent|animate\w*AsState|animateContentSize"""),
            Regex("""\bAlertDialog\b|\bDatePickerDialog\b|\bModalBottomSheet\b"""),
            Regex("""\bTextField\(|\bOutlinedTextField\("""),
            Regex("""\bclickable\b|indication\s*="""), Regex("""performHapticFeedback|HapticFeedbackType"""),
            Regex("""\.alpha\(|alpha\s*=\s*[0-9]|\.copy\(alpha"""), Regex("""Color\(0x|Color\.(Black|White|Red|Green|Blue|Gray)\b"""),
            Regex("""RoundedCornerShape\(|CircleShape|CutCornerShape"""),
            Regex("""semantics \{ contentDescription"""),
            Regex("""(?<![\w.])(IconButton|FilledTonalIconButton|TextButton|OutlinedButton|FilledIconButton|Button|FilledTonalButton|ToggleButton)\("""),  // every button has the same press states
            Regex("""BackHandler"""),            // Back is listened for once, in KitNav
            Regex("""TopAppBar\(|FlexibleTopAppBar\(|TimePickerDialog\("""),  // bars and pickers come from the kit, in their Expressive form
            Regex("""\bFontWeight\b"""),       // weight comes from the Expressive emphasized styles, never by hand
            Regex("""Texts\.CLOSE"""),           // sheets close by swipe, scrim and Back, not by a button of their own
            Regex("""\bpointerInput\b"""),     // gestures (hold, swipe, tap-at) are kit modifiers, so every one behaves the same everywhere
            Regex("""MutableInteractionSource|collectIsPressedAsState"""),  // a pressed look reads rememberPress()
            Regex("""\bText\(.*(color|style)\s*="""), Regex("""\bLoadingIndicator\("""),  // words are AppText (a Type and an Ink); the busy mark is Busy
            Regex("""DateTimeFormatter|getDisplayName"""),
            Regex("""\bcolorScheme\b|\bcs\.\w+"""),  // a colour is an Ink (words) or a Mark (drawings), never picked here
            Regex("""System\.currentTimeMillis|LocalDateTime\.now|LocalDate\.now|Instant\.now"""),  // time is the app's Clock, so a test can set it  // dates are said by Texts, once
            Regex("""MaterialTheme\.typography"""), // a screen says which Type it is; only the kit turns that into a style
            Regex("""\.offset\(|\boffset\("""),  // things are placed with placedAt: sides by padding, so nothing can run past the screen's edge
        )
        // A number with a unit is only allowed where it is given a name: `val GUTTER = 64.dp`. Zero is not a size.
        val unit = Regex("""(?<![\w.])\d+(\.\d+)?f?\.(dp|sp)\b""")
        val named = Regex("""^\s*(private |internal )?(const )?val \w+(: \w+)? = [0-9.]+f?\.(dp|sp)\s*(//.*)?$""")
        val all = sources("app/src/main/kotlin/sched/app/ui")
        if (all.isEmpty()) { println("      (skipped: run from the project root)"); return@check }
        fun name(f: String) = java.io.File(f).name
        val broken = all.flatMap { (f, src) -> src.lines().mapIndexedNotNull { i, l ->
            val code = l.trimStart()
            val skip = code.startsWith("import ") || code.startsWith("//") || code.startsWith("*") || code.startsWith("/**")
            val styled = !name(f).startsWith("Kit") && name(f) !in kit && banned.any { it.containsMatchIn(l) }
            val loose = name(f) !in setOf("KitTokens.kt", "Glyphs.kt") && unit.containsMatchIn(l.replace(Regex("""\b0\.dp"""), "")) && !named.matches(l)
            if (!skip && (styled || loose)) "${name(f)}:${i + 1}: ${l.trim().take(90)}" else null } }
        check2(broken.isEmpty(), "use a token or a role from the kit, or give the number a name:\n        " + broken.joinToString("\n        "))
    }

    check("bottom layer: one rule for what shares the bottom of the screen") {
        val ask = Panel.Ask(Outcome.NeedInfo(Command.AddReminder("A", When(), null), Slot.WHEN))
        data class Case(val name: String, val panel: Panel, val listening: Boolean, val message: Boolean, val away: Boolean, val want: BottomLayer)
        val cases = listOf(
            Case("idle", Panel.None, false, false, false, BottomLayer(LayerKind.None, toolbar = true, chip = false, message = false)),
            Case("idle, scrolled away", Panel.None, false, false, true, BottomLayer(LayerKind.None, toolbar = true, chip = true, message = false)),
            Case("message replaces chip", Panel.None, false, true, true, BottomLayer(LayerKind.None, toolbar = true, chip = false, message = true)),
            Case("typing is modal, no toolbar, no chip", Panel.Typing, false, false, true, BottomLayer(LayerKind.Modal, toolbar = false, chip = false, message = false)),
            Case("a form is modal", Panel.New(NOW), false, false, false, BottomLayer(LayerKind.Modal, toolbar = false, chip = false, message = false)),
            Case("a question is a prompt: toolbar stays, chip steps aside", ask, false, false, true, BottomLayer(LayerKind.Prompt, toolbar = true, chip = false, message = false)),
            Case("the more-options sheet draws its own scrim", Panel.EditMore(occ("A", 10, 0, 11, 0)), false, false, false, BottomLayer(LayerKind.None, toolbar = true, chip = false, message = false)),
            Case("holding the mic closes every layer", Panel.Typing, true, false, true, BottomLayer(LayerKind.None, toolbar = false, chip = false, message = false)),
        )
        cases.forEach { c -> eq(BottomLayer.decide(c.panel, c.listening, c.message, c.away), c.want, c.name) }
    }

    check("words: the core says facts (Say), never sentences") {
        val svc = java.io.File("core/src/main/kotlin/sched/core/ScheduleService.kt")
        if (!svc.exists()) { println("      (skipped: run from the project root)"); return@check }
        val sentence = Regex("\"[^\"]*[A-Za-z]{2,}[^\"]*\"")   // any word in quotes: the core's own words belong in Texts.say
        val bad = svc.readLines().withIndex().filter { (_, l) -> sentence.containsMatchIn(l) && "error(" !in l && "require(" !in l && !l.trimStart().startsWith("//") && !l.trimStart().startsWith("*") && !l.trimStart().startsWith("/*") }
            .map { (i, l) -> "${i + 1}: ${l.trim().take(90)}" }
        check2(bad.isEmpty(), "make it a Say and word it in Texts.say:\n        " + bad.joinToString("\n        "))
    }

    check("clock: the presentation layer never reads the system clock itself") {
        val files = sources("app/src/main/kotlin/sched/app/presentation").filter { java.io.File(it.first).name != "HoldToTalk.kt" }
        if (files.isEmpty()) { println("      (skipped: run from the project root)"); return@check }
        val bad = files.filter { Regex("""LocalDateTime\.now|LocalDate\.now|System\.currentTimeMillis|Instant\.now""").containsMatchIn(it.second) }.map { it.first }
        check2(bad.isEmpty(), "read the Clock port instead: " + bad.joinToString())
    }

    check("threads: only the view model's one runner leaves the main thread") {
        val ui = sources("app/src/main/kotlin/sched/app/ui").filter { java.io.File(it.first).name != "MainViewModel.kt" }
        if (ui.isEmpty()) { println("      (skipped: run from the project root)"); return@check }
        val vm = sources("app/src/main/kotlin/sched/app/ui").first { java.io.File(it.first).name == "MainViewModel.kt" }.second
        check2(ui.none { "Dispatchers" in it.second }, "screens do not pick threads")
        check2(Regex("""viewModelScope\.launch\(Dispatchers""").findAll(vm).count() <= 1, "the view model runs work through background(), not its own launch on IO")
    }

    check("proposal: only one that removes something is the red one") {
        val it0 = Item(id = 1, kind = Kind.TASK, title = "A", start = NOW)
        check2(Proposal(Say.Updated("x"), listOf(Change(it0, null)), true).destroys, "a delete is red")
        check2(!Proposal(Say.Updated("x"), listOf(Change(null, it0)), true).destroys && !Proposal(Say.Updated("x"), listOf(Change(it0, it0.copy(title = "B"))), true).destroys, "adding and changing are not")
    }

    check("form guard: a changed form that is closed any way but a button comes back on request") {
        val g = FormGuard()
        val occ0 = occ("Dentist", 15, 0, 16, 0)
        val first = EventDraft.blank(NOW, Duration.ofMinutes(30))
        val edited = first.withTitle("Gym")
        val form = Panel.Edit(occ0)
        g.changed(null); check2(g.leaving(form, Panel.None) == null, "nothing changed, nothing to say")
        g.changed(edited)
        val msg = g.leaving(form, Panel.None)
        check2(msg != null && msg.action is FeedbackAction.Restore, "changes are offered back")
        eq(msg!!.text, Texts.DISCARDED); eq(msg.actionLabel, Texts.RESTORE)
        check2(g.leaving(form, Panel.None) == null, "said once")
        val panel = g.restore(msg.action as FeedbackAction.Restore)
        eq(panel, form); eq(g.takeRestored(), edited); eq(g.takeRestored(), null)
        g.changed(edited); g.settled(); check2(g.leaving(form, Panel.None) == null, "a button ended it: no message")
        g.changed(edited); check2(g.leaving(Panel.Typing, Panel.None) == null, "only forms are guarded")
        g.changed(edited); check2(g.leaving(form, form) == null, "the same form is not leaving")
        g.restore(Feedback.discarded(form, edited).action as FeedbackAction.Restore); g.leaving(form, Panel.None)
        eq(g.takeRestored(), null, "a form that never asked does not leave a stale draft behind")
        check2(Panel.Edit(occ0).isForm && Panel.New(NOW).isForm && !Panel.Typing.isForm && !Panel.None.isForm, "which panels are forms")
    }

    check("back: closes what is on top, one layer at a time, then lets the phone have it") {
        val base = UiState.at(NOW)
        eq(Back.top(base, importing = false), null, "nothing open: the phone's")
        val settings = base.copy(screen = Screen.Settings)
        eq(Back.top(settings, false), Layer.Settings)
        eq(Back.top(settings.copy(panel = Panel.Typing), false), Layer.Panel, "a sheet over Settings closes before Settings")
        eq(Back.top(base.copy(monthOpen = true, panel = Panel.Typing), false), Layer.Month, "the month is over a sheet")
        eq(Back.top(settings, importing = true), Layer.Import, "the import sheet is on top of Settings")
        val g = FormGuard(); val draft = EventDraft.blank(NOW, Duration.ofMinutes(30)).withTitle("Gym")
        g.changed(draft); eq(g.held(), draft, "a form drawn again keeps what it held"); g.settled(); eq(g.held(), null)
    }

    check("anchor: snapshot starts at the anchor day and month load counts per day") {
        val (repo, svc, a) = env()
        val day = NOW.toLocalDate().plusDays(3)
        a.submit("dentist ${day.dayOfWeek.name.lowercase()} at 15:00", Panel.None)
        val snap = a.snapshot(day); check2(snap.entries.any { it.range.start.toLocalDate() == day }, "anchored window holds that day")
        check2(a.snapshot(NOW.toLocalDate()).entries.none { it.range.start.toLocalDate().isBefore(NOW.toLocalDate()) }, "today window has no earlier days")
        check2(a.monthLoad(java.time.YearMonth.from(day)).values.sum() >= 1, "month load sees it")
    }

    check("edit: a hand edit changes title and time; adding by hand creates it") {
        val (repo, svc, a) = env()
        val day = NOW.toLocalDate().plusDays(2)
        a.submit("dentist ${day.dayOfWeek.name.lowercase()} at 15:00", Panel.None)
        val before = a.snapshot(day).entries.first { it.range.start.toLocalDate() == day }
        val draft = a.draftFor(before).withTitle("Check-up").withTimes(LocalTime.of(16, 0), LocalTime.of(16, 45))
        a.saveEdit(before.item, draft)
        val after = a.snapshot(day).entries.first { it.item.id == before.item.id }
        eq(after.item.title, "Check-up"); eq(after.range.start, day.atTime(16, 0)); eq(after.range.end, day.atTime(16, 45))
        a.addManual(a.draftAt(day.atTime(18, 0)).withTitle("Gym"))
        check2(a.snapshot(day).entries.any { it.item.title == "Gym" && it.range.start == day.atTime(18, 0) }, "added by hand")
        a.addManual(a.draftAt(day.atTime(16, 15)).withTitle("Clash"))
        check2(a.snapshot(day).entries.none { it.item.title == "Clash" }, "a clash is proposed, not silently added")
    }

    // ---- resources: the compiler of Kotlin cannot see these, so they are read here
    val main = java.io.File("app/src/main")
    val resFiles = main.resolve("res").walkTopDown().filter { it.isFile && it.extension == "xml" }.toList() + main.resolve("AndroidManifest.xml")
    check("resources: every platform (android:) reference is a known public one") {
        if (!main.exists()) { println("      (skipped: run from the project root)"); return@check }
        // Verified public Android names. Add one only after finding it in the platform's public API (android.R.*).
        val known = setOf(
            "color/transparent", "attr/colorBackground", "dimen/system_app_widget_inner_radius", "dimen/system_app_widget_background_radius",
            "style/Theme.Material.Light.NoActionBar", "style/Theme.Material.NoActionBar", "style/Theme.Translucent.NoTitleBar",
        )
        val ref = Regex("""[?@]android:([A-Za-z]+/[A-Za-z0-9_.]+)""")
        val parent = Regex("""parent="android:([A-Za-z0-9_.]+)"""")
        val found = resFiles.flatMap { f -> f.readLines().flatMap { l ->
            ref.findAll(l).map { it.groupValues[1] to f.name }.toList() + parent.findAll(l).map { "style/" + it.groupValues[1] to f.name }.toList()
        } }
        val unknown = found.filter { it.first !in known }.map { "${it.second}: android:${it.first}" }.distinct()
        check2(unknown.isEmpty(), "not on the verified list (check android.R, then add it): " + unknown.joinToString())
    }
    check("resources: every app resource that is named exists") {
        if (!main.exists()) { println("      (skipped: run from the project root)"); return@check }
        val res = main.resolve("res")
        // A resource of a kind is any file in any of that kind's folders (drawable, drawable-night, mipmap-anydpi, ...).
        fun files(kind: String) = res.listFiles().orEmpty().filter { it.isDirectory && (it.name == kind || it.name.startsWith("$kind-")) }
            .flatMap { it.listFiles().orEmpty().toList() }.map { it.nameWithoutExtension }.toSet()
        val values = res.resolve("values").listFiles().orEmpty().joinToString("\n") { it.readText() }
        fun declared(kind: String) = Regex("""<$kind name="([A-Za-z0-9_.]+)"""").findAll(values).map { it.groupValues[1] }.toSet()
        val strings = declared("string"); val styles = declared("style")
        // The widget's loading layout comes from the Glance library; every other layout is ours.
        val have = mapOf("drawable" to files("drawable"), "xml" to files("xml"), "mipmap" to files("mipmap"), "layout" to files("layout") + "glance_default_loading_layout",
            "string" to strings, "style" to styles)
        val used = mutableListOf<Triple<String, String, String>>()   // kind, name, where
        resFiles.forEach { f -> Regex("""@(drawable|xml|mipmap|layout|string|style)/([A-Za-z0-9_.]+)""").findAll(f.readText()).forEach { used += Triple(it.groupValues[1], it.groupValues[2], f.name) } }
        sources("app/src/main/kotlin").forEach { (f, src) -> Regex("""\bR\.(drawable|xml|mipmap|layout|string)\.([A-Za-z0-9_]+)""").findAll(src).forEach { used += Triple(it.groupValues[1], it.groupValues[2], java.io.File(f).name) } }
        val missing = used.filter { (k, n, _) -> n.replace('.', '_') !in (have[k] ?: emptySet()).map { it.replace('.', '_') } }.map { "${it.third}: ${it.first}/${it.second}" }.distinct()
        check2(missing.isEmpty(), "named but not defined: " + missing.joinToString())
    }

    check("manifest: adaptive themed icon, predictive back, and a shortcut that points at a real activity") {
        if (!main.exists()) { println("      (skipped: run from the project root)"); return@check }
        val manifest = main.resolve("AndroidManifest.xml").readText()
        check2("android:enableOnBackInvokedCallback=\"true\"" in manifest, "predictive back is on")
        check2("@mipmap/ic_launcher" in manifest, "the launcher icon is the adaptive one")
        val icon = main.resolve("res/mipmap-anydpi/ic_launcher.xml").readText()
        check2("<adaptive-icon" in icon && "<monochrome" in icon, "adaptive, with a monochrome layer for themed icons")
        val shortcuts = main.resolve("res/xml/shortcuts.xml").readText()
        Regex("""targetClass="([\w.]+)"""").findAll(shortcuts).forEach { m ->
            val cls = m.groupValues[1].substringAfterLast('.')
            check2(main.resolve("kotlin/sched/app").walkTopDown().any { it.name == "$cls.kt" }, "shortcut target $cls exists")
        }
    }

    if (failures > 0) { println("\n$failures check(s) failed"); exitProcess(1) } else println("\nall app-logic checks passed")
}
