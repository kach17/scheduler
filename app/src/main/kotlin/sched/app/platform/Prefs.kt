package sched.app.platform

import android.content.Context
import java.time.LocalDateTime
import java.time.LocalTime
import sched.app.presentation.SettingsStore
import sched.app.presentation.ThemeChoice

/** Tiny key-value store for the few things that are not schedule data. */
class Prefs(context: Context) : SettingsStore {
    private val p = context.getSharedPreferences("sched", Context.MODE_PRIVATE)

    /** Spoken replies after spoken commands. On by default, can be muted. */
    override var speakReplies: Boolean
        get() = p.getBoolean("speakReplies", true)
        set(v) = p.edit().putBoolean("speakReplies", v).apply()

    override var theme: ThemeChoice
        get() = ThemeChoice.named(p.getString("theme", null))
        set(v) = p.edit().putString("theme", v.name).apply()

    override var countdown: Boolean
        get() = p.getBoolean("countdown", true)
        set(v) = p.edit().putBoolean("countdown", v).apply()

    var firstRunDone: Boolean
        get() = p.getBoolean("firstRunDone", false)
        set(v) = p.edit().putBoolean("firstRunDone", v).apply()

    /** Whether the system's own prompt has been shown: after that, the fix is the settings page, because the system will not ask again. */
    var micAsked: Boolean
        get() = p.getBoolean("micAsked", false)
        set(v) = p.edit().putBoolean("micAsked", v).apply()
    var notificationsAsked: Boolean
        get() = p.getBoolean("notificationsAsked", false)
        set(v) = p.edit().putBoolean("notificationsAsked", v).apply()

    /** Sleep window, stored as minutes after midnight. Sleep from 23:00 to 07:00 unless changed. */
    override var sleepFrom: LocalTime
        get() = LocalTime.of(0, 0).plusMinutes(p.getInt("sleepFrom", 23 * 60).toLong())
        set(v) = p.edit().putInt("sleepFrom", v.hour * 60 + v.minute).apply()
    override var sleepTo: LocalTime
        get() = LocalTime.of(0, 0).plusMinutes(p.getInt("sleepTo", 7 * 60).toLong())
        set(v) = p.edit().putInt("sleepTo", v.hour * 60 + v.minute).apply()

    /** Free gap kept around items when placing tasks. */
    override var gapMinutes: Int
        get() = p.getInt("gapMinutes", 10)
        set(v) = p.edit().putInt("gapMinutes", v).apply()

    /** Reminders at or before this moment have already been shown. */
    var lastFired: LocalDateTime?
        get() = p.getString("lastFired", null)?.let(LocalDateTime::parse)
        set(v) = p.edit().putString("lastFired", v?.toString()).apply()
}
