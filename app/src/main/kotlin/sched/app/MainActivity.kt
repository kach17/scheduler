package sched.app

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.*
import androidx.core.content.ContextCompat
import sched.app.platform.SetupActions
import sched.app.presentation.SetupFix
import sched.app.presentation.Texts
import sched.app.ui.*

private enum class Screen { FirstMic, FirstPack, FirstReminders, Now, Settings }

class MainActivity : ComponentActivity() {
    private val vm: MainViewModel by viewModels()
    private val askMicLater = registerForActivityResult(ActivityResultContracts.RequestPermission()) { }
    private val askNotificationsLater = registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = (application as SchedApp).graph.prefs
        val actions = SetupActions(this, prefs,
            askMic = { askMicLater.launch(Manifest.permission.RECORD_AUDIO) },
            askNotifications = { if (Build.VERSION.SDK_INT >= 33) askNotificationsLater.launch(Manifest.permission.POST_NOTIFICATIONS) })
        setContent {
            val look by vm.settings.collectAsState()
            SchedTheme(look.theme) {
                var screen by remember { mutableStateOf(if (prefs.firstRunDone) Screen.Now else Screen.FirstMic) }
                fun finishFirstRun() { prefs.firstRunDone = true; screen = Screen.Now; vm.refresh() }
                /** Exact alarms are a separate system page, so it is offered once, right after the notification prompt. */
                fun alarmsThenFinish() {
                    if (vm.setup.reminders().fix == SetupFix.OPEN_ALARM_SETTINGS) actions.run(SetupFix.OPEN_ALARM_SETTINGS)
                    finishFirstRun()
                }
                fun micGranted() = ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

                // First run: the answer to the microphone prompt decides whether we also need the language-pack screen.
                val micFirst = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { _ ->
                    screen = if (vm.voiceAvailable) Screen.FirstReminders else Screen.FirstPack
                }
                // Later: the prompt comes the first time the mic is held. That press is dropped; the next one works.
                val micLater = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
                val notifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { _ ->
                    alarmsThenFinish()
                }
                val pickFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
                    if (uri != null) vm.previewImport(contentResolver, uri)
                }

                when (screen) {
                    Screen.FirstMic -> FirstRunScreen(
                        title = Texts.FIRST_MIC.title,
                        body = Texts.FIRST_MIC.body,
                        primary = Texts.FIRST_MIC.primary,
                        onPrimary = { if (micGranted()) screen = if (vm.voiceAvailable) Screen.FirstReminders else Screen.FirstPack else { prefs.micAsked = true; micFirst.launch(Manifest.permission.RECORD_AUDIO) } },
                    )
                    Screen.FirstPack -> FirstRunScreen(
                        title = Texts.FIRST_PACK.title,
                        body = Texts.FIRST_PACK.body,
                        primary = Texts.FIRST_PACK.primary,
                        onPrimary = { if (vm.voiceAvailable) screen = Screen.FirstReminders else actions.run(SetupFix.OPEN_SPEECH_SETTINGS) },
                        secondary = Texts.FIRST_PACK.secondary,
                        onSecondary = { screen = Screen.FirstReminders },
                    )
                    Screen.FirstReminders -> FirstRunScreen(
                        title = Texts.FIRST_REMINDERS.title,
                        body = Texts.FIRST_REMINDERS.body,
                        primary = Texts.FIRST_REMINDERS.primary,
                        onPrimary = { prefs.notificationsAsked = true; if (Build.VERSION.SDK_INT >= 33) notifications.launch(Manifest.permission.POST_NOTIFICATIONS) else alarmsThenFinish() },
                        secondary = Texts.FIRST_REMINDERS.secondary,
                        onSecondary = { finishFirstRun() },
                        bell = true,
                    )
                    Screen.Now -> NowScreen(
                        vm,
                        micGranted = { micGranted() },
                        requestMic = { micLater.launch(Manifest.permission.RECORD_AUDIO) },
                        onSettings = { screen = Screen.Settings },
                        onFix = actions::run,
                    )
                    Screen.Settings -> SettingsScreen(
                        vm,
                        resumes = resumes.intValue,
                        onFix = actions::run,
                        onBack = { screen = Screen.Now },
                        onPickFile = { pickFile.launch(arrayOf("text/calendar", "application/ics", "application/octet-stream", "*/*")) },
                    )
                }
            }
        }
    }

    /** Counts returns to the app, so Settings re-reads the phone after the person comes back from a system page. */
    private val resumes = mutableIntStateOf(0)

    override fun onResume() { super.onResume(); resumes.intValue++; vm.refresh() }
}
