package sched.app.presentation

import sched.core.Settings
import sched.core.WeeklyBlock
import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalTime

/** The few things a person can change. Implemented by SharedPreferences on the phone and by a fake in the checks. */
interface SettingsStore {
    var sleepFrom: LocalTime
    var sleepTo: LocalTime
    var gapMinutes: Int
    var speakReplies: Boolean
    var theme: ThemeChoice
    var countdown: Boolean
}

/** What the Settings screen shows. */
data class SettingsUi(val sleepFrom: LocalTime, val sleepTo: LocalTime, val gap: GapChoice, val speakReplies: Boolean,
                      val theme: ThemeChoice, val countdown: Boolean)

/** One owner for the settings: builds the core's Settings, the sleep window for the timeline, and the UI view. */
class SettingsModel(private val store: SettingsStore) {
    /** Read fresh every time, so a change applies to the very next command. */
    fun core(): Settings = Settings(
        blocked = listOf(WeeklyBlock(DayOfWeek.values().toSet(), store.sleepFrom, store.sleepTo, "Sleep")),
        buffer = Duration.ofMinutes(store.gapMinutes.toLong()),
    )

    /** wake to sleep, as the timeline wants them. */
    fun sleepWindow(): Pair<LocalTime, LocalTime> = store.sleepTo to store.sleepFrom

    fun ui() = SettingsUi(store.sleepFrom, store.sleepTo, GapChoice.of(store.gapMinutes), store.speakReplies, store.theme, store.countdown)
    val speakReplies: Boolean get() = store.speakReplies

    fun setSleep(from: LocalTime, to: LocalTime) { store.sleepFrom = from; store.sleepTo = to }
    fun setGap(g: GapChoice) { store.gapMinutes = g.minutes }
    fun setSpeakReplies(on: Boolean) { store.speakReplies = on }
    fun setTheme(t: ThemeChoice) { store.theme = t }
    fun setCountdown(on: Boolean) { store.countdown = on }
}
