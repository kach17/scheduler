package sched.app.platform

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import sched.app.MainActivity
import sched.app.R
import sched.app.presentation.Texts
import sched.core.*
import java.time.Duration
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * Arms ONE alarm: the next trigger from [ReminderPlanner]. When it fires we show everything that is due
 * and arm the next one. Any change, reboot, clock or time-zone change simply calls [rearm] again.
 * Dismissing a notification never completes anything; "Done" and "Snooze" are explicit buttons.
 */
class Reminders(
    private val context: Context,
    private val repo: ItemRepository,
    private val clock: Clock,
    private val prefs: Prefs,
    private val settings: () -> Settings,
) {
    private val alarms = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
    private val zone get() = ZoneId.systemDefault()

    init {
        val ch = NotificationChannel(CHANNEL, context.getString(R.string.channel_reminders), NotificationManager.IMPORTANCE_HIGH)
            .apply { description = context.getString(R.string.channel_reminders_description) }
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(ch)
    }

    private fun after(now: LocalDateTime): LocalDateTime {
        // After a long gap (phone off) don't replay old reminders; only the last 10 minutes count.
        val floor = now.minusMinutes(10)
        val last = prefs.lastFired ?: floor
        return if (last.isAfter(floor)) last else floor
    }

    fun rearm() {
        val now = clock.now()
        val next = ReminderPlanner.plan(repo.all(), after(now), now.plusDays(7), settings()).firstOrNull()
        val pi = firePending()
        alarms.cancel(pi)
        if (next != null) setAlarm(next.at, pi)
    }

    /** Called from the alarm. Shows what is due now and arms the next trigger. */
    fun fireDue() {
        val now = clock.now()
        val horizon = now.plusMinutes(1)
        val due = ReminderPlanner.plan(repo.all(), after(now), horizon, settings())
        due.forEach { notify(it, now) }
        prefs.lastFired = horizon
        rearm()
    }

    fun snooze(itemId: Long, minutes: Int) {
        NotificationManagerCompat.from(context).cancel(notificationId(itemId))
        val at = ReminderPlanner.snoozeTime(clock.now(), minutes)
        val i = Intent(context, ReminderReceiver::class.java).setAction(ACTION_SNOOZE_FIRE).putExtra(EXTRA_ITEM, itemId)
        val pi = PendingIntent.getBroadcast(context, 1000 + itemId.toInt(), i, FLAGS)
        setAlarm(at, pi)
    }

    fun showItem(itemId: Long) {
        val item = repo.get(itemId) ?: return
        val start = item.start ?: return
        notify(Trigger(itemId, clock.now(), TriggerKind.REMINDER, start.toLocalDate()), clock.now())
    }

    private fun setAlarm(at: LocalDateTime, pi: PendingIntent) {
        val millis = at.atZone(zone).toInstant().toEpochMilli()
        if (alarms.canScheduleExactAlarms()) alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millis, pi)
        else alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millis, pi)   // may be a few minutes late
    }

    private fun firePending() =
        PendingIntent.getBroadcast(context, 1, Intent(context, ReminderReceiver::class.java).setAction(ACTION_FIRE), FLAGS)

    private fun notify(t: Trigger, now: LocalDateTime) {
        val item = repo.get(t.itemId) ?: return
        val nm = NotificationManagerCompat.from(context)
        if (!nm.areNotificationsEnabled()) return
        val start = item.start?.let { t.occurrence.atTime(it.toLocalTime()) } ?: now
        val text = when {
            t.kind == TriggerKind.DEADLINE_WARNING -> Texts.dueAt(item.deadline)
            !start.isAfter(now.plusMinutes(1)) -> Texts.NOW
            else -> Texts.startsIn(Duration.between(now, start).toMinutes(), start)
        }
        // Tapping it opens that item, the way the widget does, and not just the app. One request code per item so each keeps its own.
        val tap = Intent(context, MainActivity::class.java)
            .putExtra(MainActivity.EXTRA_ITEM, item.id).putExtra(MainActivity.EXTRA_START, start.atZone(zone).toEpochSecond())
        val open = PendingIntent.getActivity(context, 4000 + item.id.toInt(), tap, FLAGS)
        val b = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat)
            .setContentTitle(item.title.ifBlank { Texts.REMINDER })
            .setContentText(text)
            .setContentIntent(open)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
        b.addAction(0, Texts.DONE, action(ACTION_DONE, item.id, 2000))
        b.addAction(0, Texts.snooze(settings().snoozeMinutes.first()), action(ACTION_SNOOZE, item.id, 3000))
        nm.notify(notificationId(item.id), b.build())
    }

    private fun action(act: String, id: Long, base: Int): PendingIntent {
        val i = Intent(context, ReminderReceiver::class.java).setAction(act).putExtra(EXTRA_ITEM, id)
        return PendingIntent.getBroadcast(context, base + id.toInt(), i, FLAGS)
    }

    companion object {
        /** One notification per item, so Done and Snooze dismiss exactly the one that was shown. */
        fun notificationId(itemId: Long): Int = itemId.toInt()
        const val CHANNEL = "reminders"
        const val ACTION_FIRE = "sched.app.FIRE"
        const val ACTION_SNOOZE_FIRE = "sched.app.SNOOZE_FIRE"
        const val ACTION_DONE = "sched.app.DONE"
        const val ACTION_SNOOZE = "sched.app.SNOOZE"
        const val EXTRA_ITEM = "item"
        private const val FLAGS = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    }
}
