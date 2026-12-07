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
                        title = "Hold to talk",
                        body = "Hold the mic, say it, let go. Your voice is understood on this phone and never leaves it.",
                        primary = "Allow microphone",
                        onPrimary = { if (micGranted()) screen = if (vm.voiceAvailable) Screen.FirstReminders else Screen.FirstPack else micFirst.launch(Manifest.permission.RECORD_AUDIO) },
                    )
                    Screen.FirstPack -> FirstRunScreen(
                        title = "Voice needs a language pack",
                        body = "This phone has no offline speech pack, so voice is off. You can still type everything. Adding the pack turns voice on.",
                        primary = "Add the language pack",
                        onPrimary = { if (vm.voiceAvailable) screen = Screen.FirstReminders else openVoiceSettings() },
                        secondary = "Type instead",
                        onSecondary = { screen = Screen.FirstReminders },
                    )
                    Screen.FirstReminders -> FirstRunScreen(
                        title = "Reminders on time",
                        body = "Allow notifications and exact alarms so a reminder arrives when it should, even in Airplane Mode.",
                        primary = "Allow reminders",
                        onPrimary = { if (Build.VERSION.SDK_INT >= 33) notifications.launch(Manifest.permission.POST_NOTIFICATIONS) else { askExactAlarms(); finishFirstRun() } },
                        secondary = "Not now",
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
