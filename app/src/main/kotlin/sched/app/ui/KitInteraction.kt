package sched.app.ui

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.State
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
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
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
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
    onClick: () -> Unit, shape: Shape = MaterialTheme.shapes.medium, label: String? = null,
    source: MutableInteractionSource? = null,
): Modifier =
    defaultMinSize(minHeight = Measure.Touch)
        .clip(shape)
        .clickable(interactionSource = source, indication = LocalIndication.current, role = SemanticsRole.Button, onClickLabel = label, onClick = onClick)

/**
 * The empty area behind a layer: a tap closes the layer. It is not a control, so it has no ripple and no semantics at all:
 * a screen reader never meets it, and Back is how it closes there.
 */
@Composable
fun Modifier.scrim(onDismiss: () -> Unit): Modifier {
    val close by rememberUpdatedState(onDismiss)
    return pointerInput(Unit) { detectTapGestures { close() } }
}

/** Taps on a layer are the layer's own: they do not fall through to the scrim behind it. */
fun Modifier.absorbTaps(): Modifier = pointerInput(Unit) { detectTapGestures { } }

/** A tap on a blank part of a sheet lets go of the text field and its keyboard, the way every form does. */
@Composable
fun Modifier.dropsFocusOnTap(): Modifier {
    val focus = LocalFocusManager.current
    return pointerInput(Unit) { detectTapGestures { focus.clearFocus() } }
}

/**
 * A tap on open space that reports where it landed. A screen reader cannot aim, so the same space also offers [label] as an
 * action in its actions menu, which calls [onAction].
 */
@Composable
fun Modifier.tappedAt(label: String, onAction: () -> Unit, onTap: (Offset) -> Unit): Modifier {
    val tap by rememberUpdatedState(onTap)
    val act by rememberUpdatedState(onAction)
    return pointerInput(Unit) { detectTapGestures { at -> tap(at) } }
        .semantics { customActions = listOf(CustomAccessibilityAction(label) { act(); true }) }
}

/** One sideways drag past a short distance is one step: left = +1 (later), right = -1 (earlier). */
@Composable
fun Modifier.swipedSideways(onStep: (Int) -> Unit): Modifier {
    val step by rememberUpdatedState(onStep)
    return pointerInput(Unit) {
        var travelled = 0f
        detectHorizontalDragGestures(
            onDragStart = { travelled = 0f },
            onDragEnd = { if (travelled < -SWIPE_PX) step(1) else if (travelled > SWIPE_PX) step(-1) },
            onHorizontalDrag = { _, dx -> travelled += dx },
        )
    }
}

private const val SWIPE_PX = 80f
private val CANCEL_SLIDE = 96.dp

/**
 * Press = start, lift = send, slide away = cancel (the WhatsApp way). Seen in the Initial pass so a button's own click handling
 * does not swallow it. A hold that is taken away from us (a call, the system gesture, the pointer lost) is a cancel, never a send:
 * only a real lift sends.
 */
@Composable
fun Modifier.holdToTalk(onDown: () -> Unit, onUp: () -> Unit, onCancel: () -> Unit): Modifier {
    val down by rememberUpdatedState(onDown)
    val up by rememberUpdatedState(onUp)
    val cancel by rememberUpdatedState(onCancel)
    return pointerInput(Unit) {
        val slack = CANCEL_SLIDE.toPx()
        awaitEachGesture {
            val first = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            down()
            var cancelled = false
            var sent = false
            try {
                while (true) {
                    val change = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == first.id } ?: break
                    if (!cancelled && (change.position - first.position).getDistance() > slack) { cancelled = true; cancel() }
                    if (!change.pressed) { if (!cancelled) { sent = true; up() }; break }
                }
            } finally {
                // The system took the gesture away, or the pointer was lost: that is a cancel, so listening never gets stuck on.
                if (!cancelled && !sent) cancel()
            }
        }
    }
}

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

/** Whether a thing is being pressed, and the source to hand to its click handling so it can tell. Every pressed look reads this. */
class Press internal constructor(val source: MutableInteractionSource, private val state: State<Boolean>) {
    val pressed: Boolean get() = state.value
}

@Composable
fun rememberPress(): Press {
    val source = remember { MutableInteractionSource() }
    val state = source.collectIsPressedAsState()
    return remember(source) { Press(source, state) }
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
