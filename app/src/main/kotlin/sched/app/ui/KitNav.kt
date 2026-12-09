package sched.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf

/**
 * How things are closed. The app has one Back ([sched.app.presentation.Back] decides what it closes); this is the only
 * place that listens for the phone's Back, and every sheet, overlay and screen bar reads it from here. A screen never
 * wires a close button, a scrim tap or a Back handler: being a layer is enough.
 */

/** Closes whatever is on top. Sheets and overlays close through this. */
val LocalBack = staticCompositionLocalOf<() -> Unit> { {} }

/** Set only inside a screen that has somewhere to go back to: its [ScreenBar] then shows the back arrow by itself. */
val LocalScreenBack = staticCompositionLocalOf<(() -> Unit)?> { null }

/** The root of the app: the phone's Back is taken only while something is open that it should close. */
@Composable
fun BackRoot(canGoBack: Boolean, onBack: () -> Unit, content: @Composable () -> Unit) {
    BackHandler(enabled = canGoBack, onBack = onBack)
    CompositionLocalProvider(LocalBack provides onBack, content = content)
}

/** Marks the screen inside as one that can be left by going back. */
@Composable
fun ScreenBackScope(canLeave: Boolean, content: @Composable () -> Unit) =
    CompositionLocalProvider(LocalScreenBack provides if (canLeave) LocalBack.current else null, content = content)
