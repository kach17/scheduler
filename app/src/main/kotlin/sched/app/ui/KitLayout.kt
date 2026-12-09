package sched.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import sched.app.presentation.Texts

/**
 * How things are placed. A screen is an [AppScreen]; its top is a [ScreenBar]; what floats at the bottom is measured
 * ([reportHeight]) so other things can stay clear of it, instead of everyone knowing everyone's height.
 */

/** The ground every screen stands on: the surface colour, clear of the system bars. */
@Composable
fun AppScreen(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) =
    Box(modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface).systemBarsPadding(), content = content)

/** The top of a screen: a back arrow when the screen can be left by going back (see [LocalScreenBack]), or the button given, the title block, an optional button after. */
@Composable
fun ScreenBar(
    modifier: Modifier = Modifier,
    align: Alignment.Vertical = Alignment.CenterVertically,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val back = LocalScreenBack.current
    val lead: (@Composable () -> Unit)? = leading ?: back?.let { go -> { AppTonalIconButton(onClick = go, label = Texts.BACK, modifier = Modifier.size(Measure.Touch)) { BackGlyph() } } }
    Row(
        modifier.fillMaxWidth().padding(start = if (lead != null) Space.L else Space.Xl, end = Space.L, top = Space.L, bottom = Space.S),
        verticalAlignment = align,
    ) {
        if (lead != null) { lead(); Spacer(Modifier.width(Space.L)) }
        Column(Modifier.weight(1f), content = content)
        trailing?.invoke()
    }
}

/** Tells the caller how tall this has grown, in pixels, whenever that changes. */
fun Modifier.reportHeight(onChange: (Int) -> Unit): Modifier = onSizeChanged { onChange(it.height) }

/** A filled round dot or cell. */
fun Modifier.disc(color: Color): Modifier = background(color, CircleShape)
