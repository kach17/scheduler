@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package sched.app.ui

import androidx.compose.ui.semantics.onClick
import androidx.compose.foundation.layout.RowScope
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FloatingToolbarDefaults
import androidx.compose.material3.HorizontalFloatingToolbar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SmallExtendedFloatingActionButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics

/**
 * The floating things, built once. The toolbar is the same in the app (with the mic) and in the capture bar (with the
 * words), and the chip above it wears the toolbar's colours, so what floats always looks like one family.
 */

/** The floating toolbar. Give it [fab] for the mic version, or [leading] and [trailing] for the bar with words in it. */
@Composable
fun FloatingBar(
    modifier: Modifier = Modifier,
    fab: (@Composable () -> Unit)? = null,
    leading: (@Composable RowScope.() -> Unit)? = null,
    trailing: (@Composable RowScope.() -> Unit)? = null,
    content: @Composable RowScope.() -> Unit,
) {
    val colors = FloatingToolbarDefaults.vibrantFloatingToolbarColors()
    if (fab != null) HorizontalFloatingToolbar(expanded = true, floatingActionButton = fab, modifier = modifier, colors = colors, content = content)
    else HorizontalFloatingToolbar(expanded = true, modifier = modifier, colors = colors, leadingContent = leading, trailingContent = trailing, content = content)
}

/** The round button inside the toolbar. */
@Composable
fun FloatingBarButton(label: String, onScreenReaderActivate: () -> Unit, modifier: Modifier = Modifier, content: @Composable () -> Unit) =
    // A finger holds this button; a screen reader's plain activation is answered with how to use it, never with nothing.
    FloatingToolbarDefaults.VibrantFloatingActionButton(
        onClick = {}, content = content,
        modifier = modifier.semantics { contentDescription = label; onClick(null) { onScreenReaderActivate(); true } },
    )

/** A small floating pill with a label: the toolbar's colours and height. */
@Composable
fun FloatingChip(onClick: () -> Unit, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val cs = MaterialTheme.colorScheme
    SmallExtendedFloatingActionButton(
        onClick = onClick, modifier = modifier,
        containerColor = cs.primaryContainer, contentColor = cs.onPrimaryContainer,
        content = { content() },
    )
}
