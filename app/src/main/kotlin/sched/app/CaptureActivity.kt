package sched.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.mutableStateOf
import androidx.core.content.ContextCompat
import sched.app.platform.BackgroundWorker
import sched.app.platform.MainThreadTimer
import sched.app.platform.Speaker
import sched.app.platform.SpeechListener
import sched.app.presentation.Assistant
import sched.app.presentation.CaptureSession
import sched.app.presentation.CaptureState
import sched.app.ui.CaptureScreen
import sched.app.ui.SchedTheme
import sched.core.Parser

/**
 * The capture bar, opened from the widget. A see-through activity in its own task (see the manifest), so
 * it never opens, shows or disturbs the app. It listens at once, for one sentence. All behaviour is in
 * [CaptureSession]; this class only connects it to the phone and closes itself when anything else comes up.
 */
class CaptureActivity : ComponentActivity() {
    private var session: CaptureSession? = null
    private var speech: SpeechListener? = null
    private var speaker: Speaker? = null
    private var worker: BackgroundWorker? = null
    private val shown = mutableStateOf<CaptureState>(CaptureState.Listening())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // First ever use: the app's own microphone introduction asks, once. Until then the widget just opens the app.
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            // Not set up yet: the app's introduction asks. Set up before and since lost: the app says what is off.
            val seenFirstRun = (application as SchedApp).graph.prefs.firstRunDone
            startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK).putExtra(MainActivity.EXTRA_MIC_OFF, seenFirstRun))
            finish(); return
        }
        val graph = (application as SchedApp).graph
        val listener = SpeechListener(this, pauseMs = 2000)
        val talker = if (graph.settingsModel.speakReplies) Speaker(this) else null
        val bg = BackgroundWorker()
        speech = listener; speaker = talker; worker = bg
        // Its own Assistant: a half-finished edit in the app must never leak into a capture, or the other way round.
        val s = CaptureSession(
            speech = listener,
            assistant = Assistant(graph.service, Parser(), graph.clock, unrecognised = graph.sentenceLog),
            clock = graph.clock,
            timer = MainThreadTimer(),
            worker = bg,
            speak = { talker?.speak(it) },
        ) { st -> shown.value = st; if (st == CaptureState.Closed) finish() }
        session = s
        setContent {
            SchedTheme(graph.settingsModel.ui().theme) {
                CaptureScreen(
                    state = shown.value,
                    onKeyboard = s::openKeyboard,
                    onUndo = s::undo,
                    onTyped = s::submitTyped,
                    onOutside = s::cancel,
                )
            }
        }
        s.start()
    }

    /** Anything else coming to the front (home, another app, a call) ends the capture; nothing lingers. */
    override fun onStop() { super.onStop(); session?.cancel(); finish() }

    override fun onDestroy() {
        speech?.stop(); speaker?.shutdown(); worker?.shutdown()
        super.onDestroy()
    }
}
