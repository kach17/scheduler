package sched.app.ui

import androidx.compose.runtime.staticCompositionLocalOf
import sched.app.presentation.SetupFix

/**
 * What the screens ask the phone for: the microphone, a system settings page, a file. Provided once at the root, so no screen
 * has to be handed them and pass them on.
 */
class AppActions(
    val micGranted: () -> Boolean,
    val requestMic: () -> Unit,
    val fix: (SetupFix) -> Unit,
    val pickFile: () -> Unit,
)

val LocalActions = staticCompositionLocalOf<AppActions> { error("AppActions are provided by MainActivity") }
