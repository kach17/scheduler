package sched.app.ui

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role as SemanticsRole
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

/**
 * How things respond to a finger. A screen never builds its own click handling: a tappable thing is [tappable]
 * (ripple in its own shape, at least 48 dp), the empty area behind a panel is [scrim], and what sits on the panel
 * is [absorbTaps]. Disabled and past things are dimmed by [Dim], never by a number.
 */

@Composable
fun Modifier.tappable(
    onClick: () -> Unit, shape: Shape = MaterialTheme.shapes.medium, label: String? = null, minTouch: Boolean = true,
    source: MutableInteractionSource? = null,
): Modifier =
    (if (minTouch) defaultMinSize(minHeight = Measure.Touch) else this)
        .clip(shape)
        .clickable(interactionSource = source, indication = LocalIndication.current, role = SemanticsRole.Button, onClickLabel = label, onClick = onClick)

/** The empty area behind a panel: a tap closes the panel. No ripple, no role: it is not a control. */
@Composable
fun Modifier.scrim(onDismiss: () -> Unit): Modifier =
    clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onDismiss)

/** Taps on a panel are the panel's own: they do not fall through to the scrim behind it. */
@Composable
fun Modifier.absorbTaps(): Modifier =
    clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = {})

/** Read as a title by screen readers, so people can jump from one to the next. */
fun Modifier.asHeading(): Modifier = semantics { heading() }

/** Decoration only: a screen reader skips it (the hour labels down the timeline, say). */
fun Modifier.decorative(): Modifier = clearAndSetSemantics {}

/** What is behind a panel that takes over the screen: out of reach of a screen reader while the panel is open. */
fun Modifier.inert(on: Boolean): Modifier = if (on) clearAndSetSemantics {} else this

/** One spoken sentence for a thing made of several parts, with whether it is the chosen one. */
fun Modifier.spoken(text: String, chosen: Boolean? = null): Modifier =
    semantics(mergeDescendants = true) { contentDescription = text; if (chosen != null) selected = chosen }

/** The few strengths of "less there". */
enum class Dim(val level: Float) { None(1f), Past(0.55f), Off(0.38f) }

/** Dims by the strength given, easing there with the theme's spring when the state changes (a button going off, a block becoming past). */
@Composable
fun Modifier.dimmed(dim: Dim): Modifier {
    val level = settleFloat(dim.level)
    return graphicsLayer { alpha = level.value }
}

/** Fixed strengths for tints drawn from a colour, so no screen picks its own opacity. */
object Emphasis {
    const val Secondary = 0.8f
    const val Progress = 0.16f
    const val PastVeil = 0.62f
    const val ListeningVeil = 0.82f
}

fun Color.tint(strength: Float): Color = copy(alpha = strength)

/**
 * The few moments that tick: the hold begins, the hold ends and sends, and something is committed (Save, Mark done, Undo).
 * One place decides which, so every screen feels the same.
 */
class Haptics(private val out: HapticFeedback) {
    fun holdStarted() = out.performHapticFeedback(HapticFeedbackType.LongPress)
    fun sent() = out.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    fun cancelled() = out.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    fun committed() = out.performHapticFeedback(HapticFeedbackType.TextHandleMove)
}

@Composable
fun rememberHaptics(): Haptics {
    val out = LocalHapticFeedback.current
    return remember(out) { Haptics(out) }
}
