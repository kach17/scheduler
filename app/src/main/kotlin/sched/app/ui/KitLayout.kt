package sched.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.getValue
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Density
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import sched.app.presentation.Texts

/**
 * How things are placed. A screen is an [AppScreen]; its top is an [AppTopBar] or a [CollapsingScreen]; what floats at the bottom is measured
 * ([reportHeight]) so other things can stay clear of it, instead of everyone knowing everyone's height.
 */

/** The back button every bar has when there is somewhere to go back to, on the screen margin. */
@Composable
private fun BarBack(go: (() -> Unit)?) {
    if (go != null) Box(Modifier.padding(start = BAR_EDGE)) { AppTonalIconButton(onClick = go, label = Texts.BACK, modifier = Modifier.size(Measure.Touch)) { BackGlyph() } }
}

/** One thing in the stack above the toolbar (the message, the chip): it carries the one gap under it, so it takes that room only while it shows. */
@Composable
fun StackItem(content: @Composable BoxScope.() -> Unit) = Box(Modifier.padding(bottom = Space.S), content = content)

/** The ground every screen stands on: the surface colour, clear of the system bars. */
@Composable
fun AppScreen(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) =
    Box(modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface).systemBarsPadding(), content = content)

/** A top bar keeps 4 dp at its ends; this brings its buttons in to the 16 dp screen margin. */
private val BAR_EDGE = Space.M

/**
 * The top of a screen that does not scroll: Material 3 Expressive's small top bar with a title and a line under it.
 * A back arrow when the screen can be left by going back (see [LocalScreenBack]), or the button given; `actions` sit at the end.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun AppTopBar(
    title: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: (@Composable () -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
) {
    val back = LocalScreenBack.current
    val lead: @Composable () -> Unit = { BarBack(back) }
    // The bar keeps 4 dp at its ends; the buttons are pushed in to the screen margin so every screen has one left and right edge.
    val end: @Composable RowScope.() -> Unit = { Row(Modifier.padding(end = BAR_EDGE)) { actions() } }
    val colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface, scrolledContainerColor = MaterialTheme.colorScheme.surface)
    if (subtitle != null) TopAppBar(title = title, subtitle = subtitle, modifier = modifier, navigationIcon = lead, actions = end, windowInsets = WindowInsets(0.dp), colors = colors)
    else TopAppBar(title = title, modifier = modifier, navigationIcon = lead, actions = end, windowInsets = WindowInsets(0.dp), colors = colors)
}

/**
 * A screen that scrolls: Material 3 Expressive's large flexible top bar, big while the content is at its top and
 * collapsing as it scrolls. `content` gets the modifier that makes it scroll with the bar, and puts it on whatever scrolls.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun CollapsingScreen(title: String, content: @Composable (scrolls: Modifier) -> Unit) {
    val behavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val back = LocalScreenBack.current
    Column(Modifier.fillMaxSize().nestedScroll(behavior.nestedScrollConnection)) {
        LargeFlexibleTopAppBar(
            title = { Text(title, modifier = Modifier.asHeading()) },
            navigationIcon = { BarBack(back) },
            windowInsets = WindowInsets(0.dp),
            colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface, scrolledContainerColor = MaterialTheme.colorScheme.surface),
            scrollBehavior = behavior,
        )
        content(Modifier.weight(1f))
    }
}

/** For text inside a fixed-size shape (the number in a day's circle): it grows with the phone's font size, but only so far. */
@Composable
fun CappedFontScale(max: Float = FONT_SCALE_CAP, content: @Composable () -> Unit) {
    val d = LocalDensity.current
    CompositionLocalProvider(LocalDensity provides Density(d.density, minOf(d.fontScale, max)), content = content)
}

private const val FONT_SCALE_CAP = 1.3f

/** A small dot on the corner of what is inside, when there is something to look at there. */
@Composable
fun Badged(show: Boolean, content: @Composable () -> Unit) {
    if (show) BadgedBox(badge = { Badge() }) { content() } else content()
}

/** Tells the caller how tall this has grown, in pixels, whenever that changes. */
fun Modifier.reportHeight(onChange: (Int) -> Unit): Modifier = onSizeChanged { onChange(it.height) }

/**
 * Where something sits inside a surface that is laid out by hand (the timeline): the sides by padding, the top by an offset.
 * The sides must be padding, never an offset: padding is taken off the width before the thing fills it, so its right edge
 * can never end up past the screen. Every screen places things this way, and only this way.
 */
fun Modifier.placedAt(y: Dp, start: Dp = 0.dp, end: Dp = 0.dp): Modifier = padding(start = start, end = end).offset(y = y)

/** A filled round dot or cell. */
fun Modifier.disc(color: Color): Modifier = background(color, CircleShape)

/** A round cell that squares up while it is pressed, and springs back round (Expressive's press morph for a circle). */
@Composable
fun Modifier.pressDisc(color: Color, pressed: Boolean): Modifier {
    val f by settleSpatial(if (pressed) 1f else 0f)
    return background(color, SquaringDisc(f))
}

/** How square a pressed cell gets: the corner it shrinks to. */
private val PRESSED_CORNER = 10.dp

private class SquaringDisc(private val squared: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val round = size.minDimension / 2f
        val r = (round + (with(density) { PRESSED_CORNER.toPx() } - round) * squared).coerceAtLeast(0f)
        return Outline.Rounded(RoundRect(Rect(0f, 0f, size.width, size.height), CornerRadius(r)))
    }
}
