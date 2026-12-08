package sched.app.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.glance.appwidget.updateAll
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import sched.app.platform.ReminderReceiver
import sched.core.Clock
import sched.core.Outcome
import sched.core.ScheduleService
import java.time.ZoneId

/**
 * Keeps the widget honest without polling. It is redrawn when the schedule changes (the service's change
 * listener calls [update]) and once at the next moment its text would change: the next start or end today,
 * or midnight. One inexact alarm, re-armed every time; if the phone is late by a few minutes the widget
 * is late by a few minutes, which is fine for a glance and costs no exact-alarm permission.
 */
class WidgetRefresh(private val context: Context, private val service: ScheduleService, private val clock: Clock) {
    private val alarms = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager

    fun update() {
        CoroutineScope(Dispatchers.IO).launch {
            ScheduleWidget().updateAll(context)
            armNext()
        }
    }

    private fun armNext() {
        val next = service.say("what's next") as? Outcome.Next ?: return
        val midnight = next.now.toLocalDate().plusDays(1).atStartOfDay()
        val at = (next.entries.flatMap { listOf(it.range.start, it.range.end) } + midnight)
            .filter { it.isAfter(next.now) }.minOrNull() ?: return
        val pi = PendingIntent.getBroadcast(
            context, 7, Intent(context, ReminderReceiver::class.java).setAction(ACTION_WIDGET),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        alarms.cancel(pi)
        alarms.set(AlarmManager.RTC, at.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(), pi)
    }

    companion object { const val ACTION_WIDGET = "sched.app.WIDGET_TICK" }
}
