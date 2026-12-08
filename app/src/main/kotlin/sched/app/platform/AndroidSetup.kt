package sched.app.platform

import android.app.AlarmManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import sched.app.presentation.SetupFix
import sched.app.presentation.SetupProbe

/** Asks the phone, every time. Nothing is remembered here except whether we have already shown the system's own prompt. */
class AndroidSetupProbe(private val context: Context, private val prefs: Prefs) : SetupProbe {
    override fun micGranted() =
        ContextCompat.checkSelfPermission(context, android.Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
    override fun micAskedBefore() = prefs.micAsked
    override fun voiceAvailable() = SpeechListener.isAvailable(context)
    override fun notificationsAllowed() = NotificationManagerCompat.from(context).areNotificationsEnabled()
    override fun notificationsAskedBefore() = prefs.notificationsAsked
    override fun exactAlarmsAllowed() = (context.getSystemService(Context.ALARM_SERVICE) as AlarmManager).canScheduleExactAlarms()
}

/**
 * Does the step a [SetupFix] names: shows the system prompt, or opens the page where the person can switch it on.
 * First run, Settings and the notices all come here. `askMic` and `askNotifications` launch the system prompts (they need an Activity).
 */
class SetupActions(
    private val context: Context,
    private val prefs: Prefs,
    private val askMic: () -> Unit,
    private val askNotifications: () -> Unit,
) {
    fun run(fix: SetupFix) {
        when (fix) {
            SetupFix.ASK_MIC -> { prefs.micAsked = true; askMic() }
            SetupFix.ASK_NOTIFICATIONS -> { prefs.notificationsAsked = true; askNotifications() }
            SetupFix.OPEN_APP_SETTINGS -> open(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}")))
            SetupFix.OPEN_NOTIFICATION_SETTINGS -> open(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
            SetupFix.OPEN_ALARM_SETTINGS -> open(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${context.packageName}")))
            SetupFix.OPEN_SPEECH_SETTINGS -> open(Intent(Settings.ACTION_VOICE_INPUT_SETTINGS), fallback = Intent(Settings.ACTION_SETTINGS))
        }
    }

    private fun open(intent: Intent, fallback: Intent? = null) {
        val go = { i: Intent -> context.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        runCatching { go(intent) }.onFailure { if (fallback != null) runCatching { go(fallback) } }
    }
}
