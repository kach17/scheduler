@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package sched.app.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection

/**
 * Everything that moves takes its timing from the theme's motion scheme, so the whole app has one feel: springs that
 * settle, never linear tweens and never a thing that appears in a single frame. Screens do not animate by themselves;
 * they ask for one of these.
 */

/** Something that comes and goes (a pill, a chip, a sheet): it fades and slides a short way, in and out. */
@Composable
fun Appear(visible: Boolean, modifier: Modifier = Modifier, slide: Boolean = true, content: @Composable AnimatedVisibilityScope.() -> Unit) {
    val motion = MaterialTheme.motionScheme
    AnimatedVisibility(
        visible = visible, modifier = modifier,
        // A panel that covers the whole screen only fades: sliding something that big across the screen is too much movement.
        enter = fadeIn(motion.defaultEffectsSpec()) + if (slide) slideInVertically(motion.defaultSpatialSpec<IntOffset>()) { it / 6 } else EnterTransition.None,
        exit = fadeOut(motion.fastEffectsSpec()) + if (slide) slideOutVertically(motion.fastSpatialSpec<IntOffset>()) { it / 6 } else ExitTransition.None,
        content = content,
    )
}

/** Something that was not there a moment ago fades in instead of popping. What is already there when its screen first draws shows at once. */
@Composable
fun Arrive(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val shown = remember { MutableTransitionState(false).apply { targetState = true } }
    AnimatedVisibility(shown, modifier, enter = fadeIn(MaterialTheme.motionScheme.defaultEffectsSpec()), exit = ExitTransition.None) { content() }
}

/**
 * A panel that turns into another kind of panel (a question into a proposal) crossfades; one that only gets new content of
 * the same [kind] updates in place. Its height is left to the container around it to ease.
 */
@Composable
fun <S : Any> Swap(target: S, kind: (S) -> Any, content: @Composable (S) -> Unit) {
    val motion = MaterialTheme.motionScheme
    AnimatedContent(
        targetState = target, contentKey = kind, label = "swap",
        transitionSpec = { (fadeIn(motion.defaultEffectsSpec()) togetherWith fadeOut(motion.fastEffectsSpec())).using(SizeTransform(clip = false) { _, _ -> snap() }) },
    ) { content(it) }
}

private class Held<T>(var value: T?)

/** [Appear] for something that may be null: it keeps drawing the last value while it leaves, so it does not vanish mid-fade. */
@Composable
fun <T : Any> AppearWith(value: T?, modifier: Modifier = Modifier, content: @Composable (T) -> Unit) {
    val held = remember { Held<T>(null) }
    if (value != null) held.value = value
    Appear(value != null, modifier) { held.value?.let { content(it) } }
}

/**
 * Moving between whole screens: the new one slides in from the side it is "ahead" on and the old one leaves the other way, so
 * going back reverses it. [depth] says how far along a screen is; right-to-left layouts mirror it.
 */
@Composable
fun <S> ScreenSwitch(target: S, depth: (S) -> Int, content: @Composable (S) -> Unit) {
    val motion = MaterialTheme.motionScheme
    val flip = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1 else 1
    AnimatedContent(
        targetState = target,
        transitionSpec = {
            val way = (if (depth(targetState) >= depth(initialState)) 1 else -1) * flip
            (fadeIn(motion.defaultEffectsSpec()) + slideInHorizontally(motion.defaultSpatialSpec<IntOffset>()) { way * it / 4 }) togetherWith
                (fadeOut(motion.fastEffectsSpec()) + slideOutHorizontally(motion.fastSpatialSpec<IntOffset>()) { -way * it / 4 })
        },
        label = "screen",
    ) { content(it) }
}

/** A colour that changed settles to the new one. */
@Composable
fun settle(target: Color): Color = animateColorAsState(target, MaterialTheme.motionScheme.defaultEffectsSpec(), label = "colour").value

/** A number that follows its target. Returns the State so a draw block can read it without recomposing anything. */
@Composable
fun settleFloat(target: Float): State<Float> = animateFloatAsState(target, MaterialTheme.motionScheme.defaultEffectsSpec(), label = "float")

/** A number that follows its target the way things move in space (size, width, shape): a spring that may overshoot a little. */
@Composable
fun settleSpatial(target: Float): State<Float> = animateFloatAsState(target, MaterialTheme.motionScheme.defaultSpatialSpec<Float>(), label = "spatial")

/** The corners of a shape, eased to the shape given whenever it changes (pressed, selected). Theme corners are fixed sizes, so they are read without a shape size. */
@Composable
fun settleShape(target: CornerBasedShape): Shape {
    val d = LocalDensity.current
    val s = Size.Zero
    val spec = MaterialTheme.motionScheme.defaultSpatialSpec<Float>()
    val a = animateFloatAsState(target.topStart.toPx(s, d), spec, label = "corner").value
    val b = animateFloatAsState(target.topEnd.toPx(s, d), spec, label = "corner").value
    val c = animateFloatAsState(target.bottomEnd.toPx(s, d), spec, label = "corner").value
    val e = animateFloatAsState(target.bottomStart.toPx(s, d), spec, label = "corner").value
    // A spring can overshoot below zero; a corner cannot.
    return RoundedCornerShape(CornerSize(a.coerceAtLeast(0f)), CornerSize(b.coerceAtLeast(0f)), CornerSize(c.coerceAtLeast(0f)), CornerSize(e.coerceAtLeast(0f)))
}

/** A container whose size changes (a sheet changing its content) eases to the new size instead of jumping. */
@Composable
fun Modifier.settleSize(): Modifier = animateContentSize(MaterialTheme.motionScheme.defaultSpatialSpec())

/**
 * Fades this layer with a bottom-up gradient, so a blurred copy can cross over it without a hard edge.
 * [progress] is read only while drawing: the fade costs no recomposition.
 */
fun Modifier.veilFade(progress: () -> Float, inverse: Boolean): Modifier = this
    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    .drawWithContent {
        drawContent()
        val brush = Brush.verticalGradient(0.18f to Color.Transparent, 0.62f to Color.Black.copy(alpha = progress()))
        drawRect(brush, blendMode = if (inverse) BlendMode.DstOut else BlendMode.DstIn)
    }


/**
 * A sheet pulled down by a finger: it follows the finger exactly, and on letting go either closes (pulled far enough) or springs
 * back. One rule for every sheet that can be dragged.
 */
class SheetDrag internal constructor(
    private val scope: CoroutineScope, private val spec: FiniteAnimationSpec<Float>, private val closeAt: Float, private val onClose: () -> Unit,
) {
    private val spring = Animatable(0f)
    private var finger by mutableFloatStateOf(0f)
    private var held by mutableStateOf(false)

    /** How far down the sheet is drawn right now. Read while drawing. */
    val offset: Float get() = if (held) finger else spring.value

    fun start() { finger = spring.value; held = true }
    fun by(dy: Float) { finger = (finger + dy).coerceAtLeast(0f) }
    fun release() {
        val shouldClose = finger > closeAt
        val from = finger
        scope.launch {
            spring.snapTo(from)
            held = false
            if (shouldClose) onClose()
            spring.animateTo(0f, spec)
        }
    }
}

@Composable
fun rememberSheetDrag(onClose: () -> Unit): SheetDrag {
    val scope = rememberCoroutineScope()
    val spec = MaterialTheme.motionScheme.fastSpatialSpec<Float>()
    val close by rememberUpdatedState(onClose)
    val closeAt = with(LocalDensity.current) { SHEET_CLOSE_DRAG.toPx() }
    return remember(scope, closeAt) { SheetDrag(scope, spec, closeAt) { close() } }
}

/** How far a sheet is pulled down before letting go closes it. */
private val SHEET_CLOSE_DRAG = 64.dp
