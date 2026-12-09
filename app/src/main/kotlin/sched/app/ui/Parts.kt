@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package sched.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import sched.app.presentation.Feedback
import sched.app.presentation.Labeled

/** Shared pieces. Every control takes its corners and colours from the theme, never from a number. */

/** One row of single choice, joined buttons. The selected one turns fully round. `selected = null` means nothing chosen yet. */
@Composable
fun <T : Labeled> ConnectedGroup(options: List<T>, selected: T?, onSelect: (T) -> Unit, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)) {
        options.forEachIndexed { i, option ->
            val shapes = when (i) {
                0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                options.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
            }
            ToggleButton(
                checked = option == selected,
                onCheckedChange = { onSelect(option) },
                shapes = shapes,
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 4.dp),
            ) { Text(option.label, maxLines = 1) }
        }
    }
}

/** A row of a segmented list: separate rows, small inner corners, larger outer corners. */
@Composable
fun ListRow(
    title: String, first: Boolean, last: Boolean, modifier: Modifier = Modifier,
    supporting: String? = null, onClick: (() -> Unit)? = null, trailing: @Composable (() -> Unit)? = null,
) {
    val big = MaterialTheme.shapes.large
    val small = MaterialTheme.shapes.extraSmall
    val shape = RoundedCornerShape(
        topStart = if (first) big.topStart else small.topStart, topEnd = if (first) big.topEnd else small.topEnd,
        bottomStart = if (last) big.bottomStart else small.bottomStart, bottomEnd = if (last) big.bottomEnd else small.bottomEnd,
    )
    val content: @Composable () -> Unit = {
        Row(Modifier.fillMaxWidth().heightIn(min = if (supporting != null) 72.dp else 56.dp).padding(horizontal = 20.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.bodyLarge)
                if (supporting != null) Text(supporting, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            trailing?.invoke()
        }
    }
    if (onClick != null) Surface(onClick = onClick, shape = shape, color = MaterialTheme.colorScheme.surfaceContainer, modifier = modifier.fillMaxWidth(), content = content)
    else Surface(shape = shape, color = MaterialTheme.colorScheme.surfaceContainer, modifier = modifier.fillMaxWidth(), content = content)
}

/** A row with a switch: the one place that decides how switches look and behave. */
@Composable
fun SwitchRow(title: String, checked: Boolean, onChange: (Boolean) -> Unit, first: Boolean, last: Boolean, supporting: String? = null) =
    ListRow(title, first, last, supporting = supporting, onClick = { onChange(!checked) }) {
        Switch(checked = checked, onCheckedChange = onChange,
            thumbContent = if (checked) ({ CheckGlyph(MaterialTheme.colorScheme.primary) }) else null)
    }

@Composable fun SectionLabel(t: String) =
    Text(t, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Medium,
        modifier = Modifier.padding(start = 12.dp, top = 24.dp, bottom = 8.dp))

@Composable fun SheetTitle(t: String) = Text(t, color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.headlineSmall)
@Composable fun SheetText(t: String) = Text(t, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyLarge)
@Composable fun SheetLabel(t: String) = Text(t, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Medium)

/** Full-size action button (56 dp), using Material 3 Expressive pill shapes and theme colours. */
@Composable
fun ActionButton(
    label: String,
    primary: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    destructive: Boolean = false,
    enabled: Boolean = true,
) {
    val m = modifier.heightIn(min = 56.dp)
    val shapes = ButtonDefaults.shapes()
    when {
        primary -> Button(onClick = onClick, modifier = m, enabled = enabled, shapes = shapes) { Text(label, maxLines = 1) }
        destructive -> FilledTonalButton(
            onClick = onClick,
            modifier = m,
            enabled = enabled,
            shapes = shapes,
            colors = ButtonDefaults.filledTonalButtonColors(
                containerColor = MaterialTheme.colorScheme.errorContainer,
                contentColor = MaterialTheme.colorScheme.onErrorContainer,
            ),
        ) { Text(label, maxLines = 1) }
        else -> FilledTonalButton(onClick = onClick, modifier = m, enabled = enabled, shapes = shapes) { Text(label, maxLines = 1) }
    }
}

/**
 * The only way to put a button on screen besides [ActionButton]: every one gets the Expressive shape morph and press state from here,
 * so no screen can ship a static one by reaching for the raw Material component.
 */
@Composable
fun AppIconButton(onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, content: @Composable () -> Unit) =
    IconButton(onClick = onClick, modifier = modifier, enabled = enabled, shapes = IconButtonDefaults.shapes(), content = content)

@Composable
fun AppTonalIconButton(onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, content: @Composable () -> Unit) =
    FilledTonalIconButton(onClick = onClick, modifier = modifier, enabled = enabled, shapes = IconButtonDefaults.shapes(), content = content)

@Composable
fun AppTextButton(onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, content: @Composable RowScope.() -> Unit) =
    TextButton(onClick = onClick, modifier = modifier, enabled = enabled, shapes = ButtonDefaults.shapes(), content = content)

@Composable
fun CheckGlyph(color: Color, size: Dp = 16.dp) = Canvas(Modifier.size(size)) {
    val w = this.size.width; val h = this.size.height; val sw = w * 0.14f
    drawLine(color, Offset(w * 0.18f, h * 0.52f), Offset(w * 0.42f, h * 0.76f), sw, StrokeCap.Round)
    drawLine(color, Offset(w * 0.42f, h * 0.76f), Offset(w * 0.84f, h * 0.26f), sw, StrokeCap.Round)
}

@Composable
fun BackGlyph(color: Color, size: Dp = 24.dp) = Canvas(Modifier.size(size)) {
    val w = this.size.width; val h = this.size.height; val sw = w * 0.09f
    drawLine(color, Offset(w * 0.64f, h * 0.2f), Offset(w * 0.34f, h * 0.5f), sw, StrokeCap.Round)
    drawLine(color, Offset(w * 0.34f, h * 0.5f), Offset(w * 0.64f, h * 0.8f), sw, StrokeCap.Round)
}

@Composable
fun ChevronGlyph(color: Color, size: Dp = 24.dp) = Canvas(Modifier.size(size)) {
    val w = this.size.width; val h = this.size.height; val sw = w * 0.09f
    drawLine(color, Offset(w * 0.38f, h * 0.2f), Offset(w * 0.68f, h * 0.5f), sw, StrokeCap.Round)
    drawLine(color, Offset(w * 0.68f, h * 0.5f), Offset(w * 0.38f, h * 0.8f), sw, StrokeCap.Round)
}

@Composable
fun BellGlyph(color: Color, size: Dp = 24.dp) = Canvas(Modifier.size(size)) {
    val w = this.size.width; val h = this.size.height; val sw = w * 0.08f
    drawArc(color, 180f, 180f, false, Offset(w * 0.25f, h * 0.15f), androidx.compose.ui.geometry.Size(w * 0.5f, h * 0.5f), style = androidx.compose.ui.graphics.drawscope.Stroke(sw, cap = StrokeCap.Round))
    drawLine(color, Offset(w * 0.25f, h * 0.4f), Offset(w * 0.25f, h * 0.68f), sw, StrokeCap.Round)
    drawLine(color, Offset(w * 0.75f, h * 0.4f), Offset(w * 0.75f, h * 0.68f), sw, StrokeCap.Round)
    drawLine(color, Offset(w * 0.16f, h * 0.7f), Offset(w * 0.84f, h * 0.7f), sw, StrokeCap.Round)
    drawLine(color, Offset(w * 0.42f, h * 0.86f), Offset(w * 0.58f, h * 0.86f), sw, StrokeCap.Round)
}

/** Top-rounded sheet shape shared by modal and capture sheets. */
@Composable
fun sheetTopShape(): Shape {
    val big = MaterialTheme.shapes.extraLarge
    return RoundedCornerShape(
        topStart = big.topStart,
        topEnd = big.topEnd,
        bottomStart = CornerSize(0.dp),
        bottomEnd = CornerSize(0.dp),
    )
}

/** The padded, spaced column every sheet body uses, so spacing is decided once. */
@Composable
fun SheetBody(bottom: Dp = 24.dp, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) =
    Column(modifier.padding(start = 24.dp, end = 24.dp, bottom = bottom), verticalArrangement = Arrangement.spacedBy(8.dp), content = content)

/** Shared modal bottom sheet so EditMore and Import match Capture sheets identically. */
@Composable
fun ModalSheet(onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        shape = sheetTopShape(),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        dragHandle = { BottomSheetDefaults.DragHandle() },
    ) {
        SheetBody(content = content)
    }
}

/** A row of action buttons sized by weight, with a gap above it. */
data class Act(val label: String, val onClick: () -> Unit, val weight: Float = 1f, val primary: Boolean = false, val destructive: Boolean = false, val enabled: Boolean = true)

@Composable
fun ActionRow(vararg acts: Act, modifier: Modifier = Modifier) {
    Spacer(Modifier.height(8.dp))
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        // The main action always sits on the right, where Android people look for it.
        acts.sortedBy { it.primary }.forEach { ActionButton(it.label, it.primary, it.onClick, Modifier.weight(it.weight), destructive = it.destructive, enabled = it.enabled) }
    }
}

/** A list of segmented rows; the caller says what each row looks like. */
@Composable
fun <T> SegmentedList(items: List<T>, row: @Composable (item: T, first: Boolean, last: Boolean) -> Unit) =
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) { items.forEachIndexed { i, it -> row(it, i == 0, i == items.lastIndex) } }

/** "Needs attention": a warm pill, so a problem reads at a glance without turning red. */
@Composable fun AttentionPill(t: String) =
    Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.tertiaryContainer, contentColor = MaterialTheme.colorScheme.onTertiaryContainer) {
        Text(t, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp), maxLines = 1)
    }

/** "On": a quiet check and the word, for something that needs nothing from the person. */
@Composable fun OnMark(t: String) =
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        CheckGlyph(MaterialTheme.colorScheme.onSurfaceVariant, size = 18.dp)
        Text(t, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }

/** The quiet value that sits at the end of a row: a time, a length, a current setting. */
@Composable fun TrailingText(t: String, changed: Boolean = false) =
    Text(t, style = MaterialTheme.typography.labelLarge, color = if (changed) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        fontWeight = if (changed) FontWeight.Medium else null)

/**
 * The one short message, in the app and in the capture bar: the toolbar's own colours and pill shape, a line of text
 * (two at most) and, when the message has one, a single button. It never needs dismissing by hand.
 */
@Composable
fun FeedbackPill(feedback: Feedback, onAction: () -> Unit, modifier: Modifier = Modifier) {
    val cs = MaterialTheme.colorScheme
    Surface(
        modifier = modifier.fillMaxWidth().heightIn(min = 56.dp).semantics { liveRegion = LiveRegionMode.Polite },
        shape = CircleShape, color = cs.primaryContainer, contentColor = cs.onPrimaryContainer, shadowElevation = 3.dp,
    ) {
        Row(Modifier.padding(start = 24.dp, end = if (feedback.action != null) 12.dp else 24.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(feedback.text, style = MaterialTheme.typography.bodyLarge, maxLines = 2, modifier = Modifier.weight(1f))
            feedback.actionLabel?.let { AppTextButton(onClick = onAction) { Text(it) } }
        }
    }
}
