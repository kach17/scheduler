package sched.app.platform

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationManagerCompat
import sched.app.SchedApp
import sched.app.widget.WidgetRefresh
import sched.core.Command
import kotlin.concurrent.thread

/** Handles the alarm firing and the Done / Snooze buttons on a reminder notification. */
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val graph = (context.applicationContext as SchedApp).graph
        val pending = goAsync()
        thread {
            try {
                val id = intent.getLongExtra(Reminders.EXTRA_ITEM, 0)
                when (intent.action) {
                    WidgetRefresh.ACTION_WIDGET -> graph.widget.update()
                    Reminders.ACTION_FIRE -> { graph.reminders.fireDue(); graph.widget.update() }
                    Reminders.ACTION_SNOOZE_FIRE -> graph.reminders.showItem(id)
                    Reminders.ACTION_SNOOZE -> graph.reminders.snooze(id, graph.settings().snoozeMinutes.first())
                    Reminders.ACTION_DONE -> {
                        graph.repo.get(id)?.let { graph.service.handle(Command.Complete(it.title), chosen = it) }
                        NotificationManagerCompat.from(context).cancel(Reminders.notificationId(id))
                    }
                }
            } finally { pending.finish() }
        }
    }
}
