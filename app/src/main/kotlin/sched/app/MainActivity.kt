package sched.app

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.core.content.ContextCompat
import sched.app.platform.SetupActions
import sched.app.presentation.SetupFix
import sched.app.presentation.Texts
import sched.app.presentation.Screen
import sched.app.ui.*

/** Every screen the activity can show, in the order a person meets them. */
private enum class Step { FirstMic, FirstPack, FirstReminders, Now, Settings }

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
        if (savedInstanceState == null) openFromWidget(intent)
        setContent {
            val look by vm.settings.collectAsState()
            // Bars follow the app's own light/dark choice, which can differ from the phone's.
            val dark = look.theme.dark(isSystemInDarkTheme())
            DisposableEffect(dark) {
                val bar = SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT) { dark }
                enableEdgeToEdge(statusBarStyle = bar, navigationBarStyle = bar)
                onDispose { }
            }
            SchedTheme(look.theme) {
                // First run is a short line of steps kept here; once it is over, Now and Settings are the ViewModel's.
                var first by rememberSaveable { mutableStateOf<Step?>(if (prefs.firstRunDone) null else Step.FirstMic) }
                val app by vm.state.collectAsState()
                val importing by vm.importPreview.collectAsState()
                val screen = first ?: if (app.screen == Screen.Settings) Step.Settings else Step.Now
                fun finishFirstRun() { prefs.firstRunDone = true; first = null; vm.refresh() }
                /** Exact alarms are a separate system page, so it is offered once, right after the notification prompt. */
                fun alarmsThenFinish() {
                    if (vm.setup.reminders().fix == SetupFix.OPEN_ALARM_SETTINGS) actions.run(SetupFix.OPEN_ALARM_SETTINGS)
                    finishFirstRun()
                }
                fun micGranted() = ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

                // First run: the answer to the microphone prompt decides whether we also need the language-pack screen.
                val micFirst = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { _ ->
                    first = if (vm.voiceAvailable) Step.FirstReminders else Step.FirstPack
                }
                // Later: the prompt comes the first time the mic is held. That press is dropped; the next one works.
                val micLater = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted -> if (!granted) vm.voiceProblem() }
                val notifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { _ ->
                    alarmsThenFinish()
                }
                val pickFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
                    if (uri != null) vm.previewImport(contentResolver, uri)
                }

                val phone = remember {
                    AppActions(
                        micGranted = { micGranted() },
                        requestMic = { micLater.launch(Manifest.permission.RECORD_AUDIO) },
                        fix = actions::run,
                        pickFile = { pickFile.launch(arrayOf("text/calendar", "application/ics", "application/octet-stream", "*/*")) },
                    )
                }
                CompositionLocalProvider(LocalActions provides phone) {
                    BackRoot(canGoBack = first == null && vm.canGoBack(importing != null), onBack = vm::back) {
                        ScreenSwitch(screen, depth = { it.ordinal }) { shown -> ScreenBackScope(canLeave = shown == Step.Settings) { when (shown) {
                            Step.FirstMic -> FirstRunScreen(
                                title = Texts.FIRST_MIC.title,
                                body = Texts.FIRST_MIC.body,
                                primary = Texts.FIRST_MIC.primary,
                                onPrimary = { if (micGranted()) first = if (vm.voiceAvailable) Step.FirstReminders else Step.FirstPack else { prefs.micAsked = true; micFirst.launch(Manifest.permission.RECORD_AUDIO) } },
                            )
                            Step.FirstPack -> FirstRunScreen(
                                title = Texts.FIRST_PACK.title,
                                body = Texts.FIRST_PACK.body,
                                primary = Texts.FIRST_PACK.primary,
                                onPrimary = { if (vm.voiceAvailable) first = Step.FirstReminders else actions.run(SetupFix.OPEN_SPEECH_SETTINGS) },
                                secondary = Texts.FIRST_PACK.secondary,
                                onSecondary = { first = Step.FirstReminders },
                            )
                            Step.FirstReminders -> FirstRunScreen(
                                title = Texts.FIRST_REMINDERS.title,
                                body = Texts.FIRST_REMINDERS.body,
                                primary = Texts.FIRST_REMINDERS.primary,
                                onPrimary = { prefs.notificationsAsked = true; if (Build.VERSION.SDK_INT >= 33) notifications.launch(Manifest.permission.POST_NOTIFICATIONS) else alarmsThenFinish() },
                                secondary = Texts.FIRST_REMINDERS.secondary,
                                onSecondary = { finishFirstRun() },
                                bell = true,
                            )
                            Step.Now -> NowScreen(vm)
                            Step.Settings -> SettingsScreen(vm, resumes = resumes.intValue)
                        } } }
                    }
                }
            }
        }
    }

    /** A widget item opens the app at that item's edit form. */
    private fun openFromWidget(i: Intent?) {
        i ?: return
        if (i.getBooleanExtra(EXTRA_MIC_OFF, false)) { i.removeExtra(EXTRA_MIC_OFF); vm.voiceProblem() }   // the widget's mic had no permission
        val id = i.getLongExtra(EXTRA_ITEM, -1L)
        if (id < 0) return
        val secs = i.getLongExtra(EXTRA_START, 0L)
        i.removeExtra(EXTRA_ITEM)                       // a rotation must not open it again
        vm.openFromWidget(id, java.time.LocalDateTime.ofInstant(java.time.Instant.ofEpochSecond(secs), java.time.ZoneId.systemDefault()))
    }

    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); setIntent(intent); openFromWidget(intent) }

    companion object {
        const val EXTRA_ITEM = "sched.app.ITEM"
        const val EXTRA_START = "sched.app.START"
        const val EXTRA_MIC_OFF = "sched.app.MIC_OFF"
    }

    /** Counts returns to the app, so Settings re-reads the phone after the person comes back from a system page. */
    private val resumes = mutableIntStateOf(0)

    override fun onResume() { super.onResume(); resumes.intValue++; vm.refresh() }
}
