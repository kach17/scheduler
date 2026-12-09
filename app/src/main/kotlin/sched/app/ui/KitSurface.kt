@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package sched.app.ui

import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import sched.app.presentation.Texts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.Role as SemanticsRole
import sched.app.presentation.Feedback
import sched.app.presentation.Labeled

/**
 * Every raised or filled area in the app is one of these roles. A role decides colour, content colour, shape and height
 * together, so a screen says what a thing IS ("a floating thing", "a sheet") and never how it looks. Heights are the
 * Material 3 levels: overlay 3 dp, sheet 1 dp, everything else flat.
 */
enum class Role {
    /** A bottom sheet that sits behind the toolbar. */
    Sheet,
    /** A panel laid over the screen: the month, dialogs. */
    Overlay,
    /** A row inside a group of rows. */
    Group,
    /** A warm pill: something needs attention. */
    Attention,
    /** A problem inside a sheet. */
    Warning,
    /** A solid tile in the main colour. */
    Accent,
    /** An ordinary block on the timeline. */
    Block,
    /** The sleeping hours between two days on the timeline: the theme's calm secondary tone, so it reads as a different kind of time, not another item. */
    Night,
    /** The block that is happening now. */
    BlockNow,
    /** The block the open form belongs to. */
    BlockOpen,
}

object Elevation {
    val Flat: Dp = 0.dp
    val Sheet: Dp = 1.dp
    val Overlay: Dp = 3.dp
}

/** The container colour of a role. Anything that has to be drawn by a stock component (a modal sheet, a dialog, a field) asks here. */
@Composable
fun Role.container(): Color = look().container

private data class Look(val container: Color, val content: Color, val height: Dp)

@Composable
private fun Role.look(): Look {
    val cs = MaterialTheme.colorScheme
    return when (this) {
        Role.Sheet -> Look(cs.surfaceContainerLow, cs.onSurface, Elevation.Sheet)
        Role.Overlay -> Look(cs.surfaceContainerHigh, cs.onSurface, Elevation.Overlay)
        Role.Group -> Look(cs.surfaceContainer, cs.onSurface, Elevation.Flat)
        Role.Attention -> Look(cs.tertiaryContainer, cs.onTertiaryContainer, Elevation.Flat)
        Role.Warning -> Look(cs.errorContainer, cs.onErrorContainer, Elevation.Flat)
        Role.Accent -> Look(cs.primary, cs.onPrimary, Elevation.Flat)
        Role.Block -> Look(cs.surfaceContainerHigh, cs.onSurface, Elevation.Flat)
        Role.Night -> Look(cs.secondaryContainer, cs.onSecondaryContainer, Elevation.Flat)
        Role.BlockNow -> Look(cs.primaryContainer, cs.onPrimaryContainer, Elevation.Flat)
        Role.BlockOpen -> Look(cs.primary, cs.onPrimary, Elevation.Flat)
    }
}

@Composable
private fun Role.defaultShape(): Shape = when (this) {
    Role.Sheet -> sheetTopShape()
    Role.Overlay, Role.Accent, Role.BlockOpen -> MaterialTheme.shapes.extraLarge   // an open block is rounder than a resting one
    else -> MaterialTheme.shapes.large
}

/**
 * The one surface. Colour changes settle instead of snapping (a block turning solid when its form opens, say).
 * With [onClick] it is tappable and gets the theme's ripple.
 */
@Composable
fun AppSurface(
    role: Role,
    modifier: Modifier = Modifier,
    shape: Shape = role.defaultShape(),
    onClick: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    val look = role.look()
    val container = settle(look.container)
    val ink = settle(look.content)
    if (onClick != null) {
        // Expressive: a pressed thing squares up, and a role change (a block opening) rounds it, both as a spring.
        val press = rememberPress()
        val resting = shape as? CornerBasedShape
        val morphed = if (resting != null) settleShape(if (press.pressed) MaterialTheme.shapes.small else resting) else shape
        Surface(onClick = onClick, modifier = modifier, shape = morphed, color = container, contentColor = ink, shadowElevation = look.height, interactionSource = press.source, content = content)
    } else {
        val resting = shape as? CornerBasedShape
        Surface(modifier = modifier, shape = if (resting != null) settleShape(resting) else shape, color = container, contentColor = ink, shadowElevation = look.height, content = content)
    }
}

/**
 * The colours of things drawn (a line, a dot, a fill), named by what they mean. Screens never pick a colour: a theme change or a
 * contrast fix happens here, once. Words have [Ink] instead.
 */
enum class Mark {
    /** The main colour: the now-line and its dot, a chosen day, progress, the dots under a day. */ Accent,
    /** The screen's own colour: what covers the past. */ Ground,
    /** The soft tint of the main colour: today in the month, the veil while the mic is held. */ Tint,
    /** A quiet fill: a day with nothing special. */ Quiet;

    @Composable
    fun color(): Color {
        val cs = MaterialTheme.colorScheme
        return when (this) {
            Mark.Accent -> cs.primary
            Mark.Ground -> cs.surface
            Mark.Tint -> cs.primaryContainer
            Mark.Quiet -> cs.surfaceContainerHigh
        }
    }
}

/** The bar at the top of a sheet: drag it down to close (the sheet follows the finger), or use its action. Same handle the modal sheets have. */
@Composable
private fun SheetHandle(drag: SheetDrag, onDismiss: () -> Unit) {
    Box(
        Modifier.fillMaxWidth().pointerInput(drag) {
            detectVerticalDragGestures(
                onDragStart = { drag.start() }, onDragEnd = { drag.release() }, onDragCancel = { drag.release() },
                onVerticalDrag = { change, dy -> change.consume(); drag.by(dy) },
            )
        },
        contentAlignment = Alignment.Center,
    ) { BottomSheetDefaults.DragHandle(Modifier.semantics { contentDescription = Texts.CLOSE; onClick(Texts.CLOSE) { onDismiss(); true } }) }
}

/**
 * A sheet that sits over the screen. What a sheet does is decided here for all of them: a screen reader is told its [title] when it
 * opens and reads it as one group, the handle follows a finger and closes it, a tap on a blank part lets go of the keyboard, and
 * its height eases when its content changes. Whether the screen behind it is reachable is the caller's layer rule, not the sheet's.
 */
@Composable
fun AppSheet(title: String, modifier: Modifier = Modifier, bottom: Dp = Space.Xl, ime: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    val back = LocalBack.current
    val drag = rememberSheetDrag(back)
    AppSurface(
        Role.Sheet,
        modifier.fillMaxWidth().then(if (ime) Modifier.imePadding() else Modifier)
            .graphicsLayer { translationY = drag.offset }
            .semantics { paneTitle = title; isTraversalGroup = true },
    ) {
        Box {
            Box(Modifier.matchParentSize().dropsFocusOnTap())
            Column(Modifier.settleSize()) {
                SheetHandle(drag, back)
                SheetBody(bottom = bottom, content = content)
            }
        }
    }
}

/** A panel laid over the screen under its top bar (the month): the scrim behind it, a tap on the scrim or Back closes it. */
@Composable
fun AppOverlay(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Box(modifier.fillMaxSize().scrim(LocalBack.current)) {
        AppSurface(
            Role.Overlay,
            modifier = Modifier.align(Alignment.TopCenter).padding(top = Space.S, start = Space.L, end = Space.L).fillMaxWidth().absorbTaps(),
            content = content,
        )
    }
}

/** Dialogs take the overlay role's colour, so they match the month and every other panel laid over the screen. */
@Composable
fun AppDialog(title: String, onDismiss: () -> Unit, confirm: @Composable () -> Unit, cancel: @Composable () -> Unit, content: @Composable () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss, title = { Text(title) }, text = content, confirmButton = confirm, dismissButton = cancel,
        containerColor = Role.Overlay.container(),
    )
}

/** A short list of choices in a dialog: tapping one picks it and closes. The current one is marked. */
@Composable
fun <T : Labeled> AppChoiceDialog(title: String, options: List<T>, selected: T, onSelect: (T) -> Unit, onDismiss: () -> Unit) =
    AppDialog(title, onDismiss, confirm = {}, cancel = { DialogButton(Texts.CANCEL, onDismiss) }) {
        Column(Modifier.selectableGroup()) {
            options.forEach { option ->
                Row(
                    Modifier.fillMaxWidth().heightIn(min = Measure.Touch)
                        .selectable(selected = option == selected, role = SemanticsRole.RadioButton, onClick = { onSelect(option) }),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(selected = option == selected, onClick = null)
                    Spacer(Modifier.width(Space.M))
                    Text(option.label)
                }
            }
        }
    }

@Composable
fun AppDatePickerDialog(onDismiss: () -> Unit, confirm: @Composable () -> Unit, cancel: @Composable () -> Unit, content: @Composable () -> Unit) {
    DatePickerDialog(onDismissRequest = onDismiss, confirmButton = confirm, dismissButton = cancel, colors = DatePickerDefaults.colors(containerColor = Role.Overlay.container())) { content() }
}

/** The one decorative shape: a soft nine-sided cookie, Expressive's shape library, used once, on the tile of a first-run screen. */
@Composable
fun heroShape(): Shape = MaterialShapes.Cookie9Sided.toShape()

/**
 * The time picker dialog: the title, the dial or the keyboard (the toggle every Android time picker has, so a time can be typed
 * and a screen reader can use it), and the two buttons every dialog has. Which of the two shows is the caller's [mode], so it
 * survives from one step to the next.
 */
@Composable
fun AppTimeDialog(
    title: String, mode: TimePickerDisplayMode, onMode: (TimePickerDisplayMode) -> Unit, onDismiss: () -> Unit,
    confirm: @Composable () -> Unit, cancel: @Composable () -> Unit, content: @Composable (TimePickerDisplayMode) -> Unit,
) {
    TimePickerDialog(
        onDismissRequest = onDismiss, confirmButton = confirm, dismissButton = cancel,
        modeToggleButton = {
            TimePickerDialogDefaults.DisplayModeToggle(
                onDisplayModeChange = { onMode(if (mode == TimePickerDisplayMode.Picker) TimePickerDisplayMode.Input else TimePickerDisplayMode.Picker) },
                displayMode = mode,
            )
        },
        title = { Text(title, style = Type.Title.style(), modifier = Modifier.asHeading()) },
    ) { content(mode) }
}

// ---------------------------------------------------------------------- sheets and messages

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
fun SheetBody(bottom: Dp = Space.Xl, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) =
    SheetStack(modifier.padding(start = Space.Xl, end = Space.Xl, bottom = bottom), content)

/** What goes inside a sheet, one thing under another with the one gap. */
@Composable
fun SheetStack(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) =
    Column(modifier, verticalArrangement = Arrangement.spacedBy(Space.S), content = content)

/** Shared modal bottom sheet so EditMore and Import match Capture sheets identically. */
@Composable
fun ModalSheet(content: @Composable ColumnScope.() -> Unit) {
    ModalBottomSheet(
        onDismissRequest = LocalBack.current,
        shape = sheetTopShape(),
        containerColor = Role.Sheet.container(),
        dragHandle = { BottomSheetDefaults.DragHandle() },
    ) {
        SheetBody(content = content)
    }
}

// ---------------------------------------------------------------------- pills

/** "Needs attention": a warm pill, so a problem reads at a glance without turning red. */
@Composable fun AttentionPill(t: String, onClick: (() -> Unit)? = null) =
    AppSurface(Role.Attention, Modifier.heightIn(min = if (onClick != null) Measure.Touch else 0.dp), onClick = onClick) {
        Box(Modifier.padding(horizontal = Space.L, vertical = Space.S), contentAlignment = Alignment.Center) {
            Text(t, style = MaterialTheme.typography.labelLarge, maxLines = 1)
        }
    }

/** A problem shown inside a sheet. */
@Composable fun WarningBox(t: String) =
    AppSurface(Role.Warning, Modifier.fillMaxWidth()) {
        Text(t, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(horizontal = Space.L, vertical = Space.M))
    }

/**
 * The one short message, in the app and in the capture bar: Material's own snackbar (its colours, shape and elevation), a line
 * of text and, when the message has one, a single action. Timing and coming and going belong to the caller.
 */
@Composable
fun FeedbackPill(feedback: Feedback, onAction: () -> Unit, modifier: Modifier = Modifier) {
    val haptics = rememberHaptics()
    Snackbar(
        modifier = modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
        action = feedback.actionLabel?.let { label -> { AppTextButton(onClick = { haptics.committed(); onAction() }) { Text(label) } } },
    ) { Text(feedback.text, maxLines = 2) }
}
