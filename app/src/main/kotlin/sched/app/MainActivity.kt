package sched.app

import android.Manifest
import android.app.AlarmManager
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.*
import androidx.core.content.ContextCompat
import sched.app.presentation.Texts
import sched.app.ui.*

private enum class Screen { FirstMic, FirstPack, FirstReminders, Now, Settings }

class MainActivity : ComponentActivity() {
    private val vm: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = (application as SchedApp).graph.prefs
        setContent {
            SchedTheme {
                var screen by remember { mutableStateOf(if (prefs.firstRunDone) Screen.Now else Screen.FirstMic) }
                fun finishFirstRun() { prefs.firstRunDone = true; screen = Screen.Now; vm.refresh() }
                fun micGranted() = ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

                // First run: the answer to the microphone prompt decides whether we also need the language-pack screen.
                val micFirst = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { _ ->
                    screen = if (vm.voiceAvailable) Screen.FirstReminders else Screen.FirstPack
                }
                // Later: the prompt comes the first time the mic is held. That press is dropped; the next one works.
                val micLater = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
                val notifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { _ ->
                    askExactAlarms()
                    finishFirstRun()
                }
                val pickFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
                    if (uri != null) vm.previewImport(contentResolver, uri)
                }

                when (screen) {
                    Screen.FirstMic -> FirstRunScreen(
                        title = Texts.FIRST_MIC.title,
                        body = Texts.FIRST_MIC.body,
                        primary = Texts.FIRST_MIC.primary,
                        onPrimary = { if (micGranted()) screen = if (vm.voiceAvailable) Screen.FirstReminders else Screen.FirstPack else micFirst.launch(Manifest.permission.RECORD_AUDIO) },
                    )
                    Screen.FirstPack -> FirstRunScreen(
                        title = Texts.FIRST_PACK.title,
                        body = Texts.FIRST_PACK.body,
                        primary = Texts.FIRST_PACK.primary,
                        onPrimary = { if (vm.voiceAvailable) screen = Screen.FirstReminders else openVoiceSettings() },
                        secondary = Texts.FIRST_PACK.secondary,
                        onSecondary = { screen = Screen.FirstReminders },
                    )
                    Screen.FirstReminders -> FirstRunScreen(
                        title = Texts.FIRST_REMINDERS.title,
                        body = Texts.FIRST_REMINDERS.body,
                        primary = Texts.FIRST_REMINDERS.primary,
                        onPrimary = { if (Build.VERSION.SDK_INT >= 33) notifications.launch(Manifest.permission.POST_NOTIFICATIONS) else { askExactAlarms(); finishFirstRun() } },
                        secondary = Texts.FIRST_REMINDERS.secondary,
                        onSecondary = { finishFirstRun() },
                        bell = true,
                    )
                    Screen.Now -> NowScreen(
                        vm,
                        micGranted = { micGranted() },
                        requestMic = { micLater.launch(Manifest.permission.RECORD_AUDIO) },
                        onSettings = { screen = Screen.Settings },
                    )
                    Screen.Settings -> SettingsScreen(
                        vm,
                        onBack = { screen = Screen.Now },
                        onPickFile = { pickFile.launch(arrayOf("text/calendar", "application/ics", "application/octet-stream", "*/*")) },
                    )
                }
            }
        }
    }

    private fun askExactAlarms() {
        val am = getSystemService(ALARM_SERVICE) as AlarmManager
        if (Build.VERSION.SDK_INT >= 31 && !am.canScheduleExactAlarms()) {
            runCatching { startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:$packageName"))) }
        }
    }

    private fun openVoiceSettings() {
        runCatching { startActivity(Intent(Settings.ACTION_VOICE_INPUT_SETTINGS)) }
            .onFailure { runCatching { startActivity(Intent(Settings.ACTION_SETTINGS)) } }
    }

    override fun onResume() { super.onResume(); vm.refresh() }
}
