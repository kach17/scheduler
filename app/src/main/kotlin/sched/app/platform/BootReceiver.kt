package sched.app.platform

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import sched.app.SchedApp
import kotlin.concurrent.thread

/** Re-arm after reboot, app update, or a clock / time-zone change. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val graph = (context.applicationContext as SchedApp).graph
        val pending = goAsync()
        thread { try { graph.reminders.rearm(); graph.widget.update() } finally { pending.finish() } }
    }
}
