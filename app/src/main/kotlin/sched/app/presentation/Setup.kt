package sched.app.presentation

import sched.core.Kind
import sched.core.Outcome

/** What a person can do about a missing thing. One list, so first run, Settings and the notices all offer the same fix. */
enum class SetupFix {
    ASK_MIC, ASK_NOTIFICATIONS,
    /** The system will not ask a second time, so the page where the person can switch it on. */
    OPEN_APP_SETTINGS, OPEN_NOTIFICATION_SETTINGS, OPEN_SPEECH_SETTINGS, OPEN_ALARM_SETTINGS,
}

/** What the phone can tell us. Implemented on Android by AndroidSetupProbe and by a fake in the checks. */
interface SetupProbe {
    fun micGranted(): Boolean
    fun micAskedBefore(): Boolean
    fun voiceAvailable(): Boolean
    fun notificationsAllowed(): Boolean
    fun notificationsAskedBefore(): Boolean
    fun exactAlarmsAllowed(): Boolean
}

/** One thing the app needs. `fix == null` means it is on. */
data class SetupItem(val title: String, val problem: String?, val fix: SetupFix?) { val ok: Boolean get() = fix == null }

/**
 * Whether voice and reminders can work right now, and the one step that would make them. Always read from the phone, never
 * remembered, so it cannot go stale: the answer in Settings is the answer.
 */
class SetupCheck(private val p: SetupProbe) {
    fun voice(): SetupItem = when {
        !p.micGranted() -> SetupItem(Texts.SETUP_VOICE, Texts.SETUP_MIC_OFF, if (p.micAskedBefore()) SetupFix.OPEN_APP_SETTINGS else SetupFix.ASK_MIC)
        !p.voiceAvailable() -> SetupItem(Texts.SETUP_VOICE, Texts.SETUP_SPEECH_OFF, SetupFix.OPEN_SPEECH_SETTINGS)
        else -> SetupItem(Texts.SETUP_VOICE, null, null)
    }

    fun reminders(): SetupItem = when {
        !p.notificationsAllowed() -> SetupItem(Texts.SETUP_REMINDERS, Texts.SETUP_NOTIFICATIONS_OFF,
            if (p.notificationsAskedBefore()) SetupFix.OPEN_NOTIFICATION_SETTINGS else SetupFix.ASK_NOTIFICATIONS)
        !p.exactAlarmsAllowed() -> SetupItem(Texts.SETUP_REMINDERS, Texts.SETUP_ALARMS_OFF, SetupFix.OPEN_ALARM_SETTINGS)
        else -> SetupItem(Texts.SETUP_REMINDERS, null, null)
    }

    fun all(): List<SetupItem> = listOf(voice(), reminders())
}

/** True when the outcome created a reminder: the one thing that silently fails if notifications are off. */
internal fun Outcome.createdReminder(): Boolean =
    this is Outcome.Applied && changes.any { it.before == null && it.after?.kind == Kind.REMINDER }
