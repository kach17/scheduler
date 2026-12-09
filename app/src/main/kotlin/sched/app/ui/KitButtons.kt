@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package sched.app.ui

import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics

/** Buttons: the only way to put one on screen. Shape morph, press state, spoken label and dimming are decided here. */

/**
 * Full-size action button. The tone decides the colours (see [Tone]); the shape and press morph are Material 3 Expressive's.
 * Anything that commits ticks.
 */
@Composable
fun ActionButton(
    label: String,
    tone: Tone,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    source: MutableInteractionSource? = null,
) {
    val m = modifier.heightIn(min = ButtonDefaults.MediumContainerHeight)
    val pad = ButtonDefaults.contentPaddingFor(ButtonDefaults.MediumContainerHeight)
    val shapes = ButtonDefaults.shapes()
    val cs = MaterialTheme.colorScheme
    val haptics = rememberHaptics()
    val press: () -> Unit = if (tone.commits) ({ haptics.committed(); onClick() }) else onClick
    when (tone) {
        Tone.Main -> Button(onClick = press, modifier = m, enabled = enabled, shapes = shapes, contentPadding = pad, interactionSource = source) { ActionLabel(label) }
        Tone.Quiet -> FilledTonalButton(onClick = press, modifier = m, enabled = enabled, shapes = shapes, contentPadding = pad, interactionSource = source) { ActionLabel(label) }
        Tone.Danger -> FilledTonalButton(
            onClick = press, modifier = m, enabled = enabled, shapes = shapes, contentPadding = pad, interactionSource = source,
            colors = ButtonDefaults.filledTonalButtonColors(containerColor = cs.errorContainer, contentColor = cs.onErrorContainer),
        ) { ActionLabel(label) }
        Tone.DangerStrong -> Button(
            onClick = press, modifier = m, enabled = enabled, shapes = shapes, contentPadding = pad, interactionSource = source,
            colors = ButtonDefaults.buttonColors(containerColor = cs.error, contentColor = cs.onError),
        ) { ActionLabel(label) }
    }
}

/** The label of a full-size (Medium) button: Expressive gives that size the title style. */
@Composable
private fun ActionLabel(label: String) = Text(label, style = MaterialTheme.typography.titleMedium, maxLines = 1)

/**
 * The only way to put an icon button on screen: every one gets the Expressive shape morph and press state, a spoken label,
 * and the dimmed look when it is off. Its icon takes the button's colour.
 */
@Composable
fun AppIconButton(onClick: () -> Unit, label: String, modifier: Modifier = Modifier, enabled: Boolean = true, content: @Composable () -> Unit) =
    IconButton(onClick = onClick, modifier = modifier.iconLabel(label), enabled = enabled, shapes = IconButtonDefaults.shapes()) { IconContent(enabled, content) }

@Composable
fun AppTonalIconButton(onClick: () -> Unit, label: String, modifier: Modifier = Modifier, enabled: Boolean = true, content: @Composable () -> Unit) =
    FilledTonalIconButton(onClick = onClick, modifier = modifier.iconLabel(label), enabled = enabled, shapes = IconButtonDefaults.shapes()) { IconContent(enabled, content) }

private fun Modifier.iconLabel(label: String) = semantics { contentDescription = label }

@Composable
private fun IconContent(enabled: Boolean, content: @Composable () -> Unit) = Box(Modifier.dimmed(if (enabled) Dim.None else Dim.Off)) { content() }

@Composable
fun AppTextButton(onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, content: @Composable RowScope.() -> Unit) =
    TextButton(onClick = onClick, modifier = modifier, enabled = enabled, shapes = ButtonDefaults.shapes(), content = content)

/** A button at the foot of a dialog: every dialog's Cancel, Done and Next are this one. */
@Composable
fun DialogButton(label: String, onClick: () -> Unit) = AppTextButton(onClick = onClick) { Text(label) }

/** A row of action buttons sized by weight, with a gap above it. */
data class Act(val label: String, val onClick: () -> Unit, val weight: Float = 1f, val tone: Tone = Tone.Quiet, val enabled: Boolean = true)

/** From this font size up, a row of actions becomes a column. */
private const val STACK_FROM_SCALE = 1.3f

/** How much wider a pressed button gets than its neighbours, and the least a weight may spring to. */
private const val PRESSED_GROWTH = 1.2f
private const val MIN_WEIGHT = 0.05f

@Composable
fun ActionRow(vararg acts: Act, modifier: Modifier = Modifier) {
    Spacer(Modifier.height(Space.S))
    if (acts.size > 1 && LocalDensity.current.fontScale > STACK_FROM_SCALE) {
        // Big text: one button per line, the main action first, so no label is squeezed.
        Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.S)) {
            acts.sortedByDescending { it.tone.commits }.forEach { ActionButton(it.label, it.tone, it.onClick, Modifier.fillMaxWidth(), enabled = it.enabled) }
        }
    } else Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.S)) {
        // The main action always sits on the right, where Android people look for it.
        // A button group: the one being pressed grows a little and its neighbours give way, as a spring.
        acts.sortedBy { it.tone.commits }.forEach { a ->
            val press = rememberPress()
            val grow by settleSpatial(if (press.pressed) PRESSED_GROWTH else 1f)
            ActionButton(a.label, a.tone, a.onClick, Modifier.weight((a.weight * grow).coerceAtLeast(MIN_WEIGHT)), enabled = a.enabled, source = press.source)
        }
    }
}
