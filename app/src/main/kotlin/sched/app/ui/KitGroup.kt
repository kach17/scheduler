@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package sched.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import sched.app.presentation.Labeled

/**
 * How things belong together. Material 3 Expressive has three rules and this file is the only place they are written:
 *
 *  1. Related things share one container, and the gap between them is the relationship: the stock segmented gap inside a group,
 *     [Space.S] between a label and what it names, [Space.L] or more between groups.
 *  2. Corners follow position: the first and last member get the large outer corner, the ones between get the small inner
 *     corner, and a member that is alone is round on every side. Nothing else decides a corner inside a group.
 *  3. A group has one container colour ([Role.Group]); members never bring their own.
 */

/** Where a member sits in its group. */
data class Slot(val index: Int, val count: Int) {
    val first: Boolean get() = index == 0
    val last: Boolean get() = index == count - 1
    companion object { val Alone = Slot(0, 1) }
}

/** The corner rule (2), for a member the stock segmented list item cannot draw (a text field). Matches its outer and inner corners. */
@Composable
fun groupShape(slot: Slot): Shape {
    val outer = MaterialTheme.shapes.large
    val inner = MaterialTheme.shapes.extraSmall
    return RoundedCornerShape(
        topStart = if (slot.first) outer.topStart else inner.topStart, topEnd = if (slot.first) outer.topEnd else inner.topEnd,
        bottomStart = if (slot.last) outer.bottomStart else inner.bottomStart, bottomEnd = if (slot.last) outer.bottomEnd else inner.bottomEnd,
    )
}

/** A group of [count] members, one under another, [ListItemDefaults.SegmentedGap] apart. The caller draws member `index`. */
@Composable
fun AppGroup(count: Int, modifier: Modifier = Modifier, member: @Composable (index: Int, slot: Slot) -> Unit) =
    Column(modifier, verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
        repeat(count) { member(it, Slot(it, count)) }
    }

@Composable
fun <T> AppGroup(items: List<T>, modifier: Modifier = Modifier, row: @Composable (item: T, slot: Slot) -> Unit) =
    AppGroup(items.size, modifier) { i, slot -> row(items[i], slot) }

/** A name for what is under it (the first rule's middle step). With [help], a line of explanation sits between. */
@Composable
fun Section(title: String, modifier: Modifier = Modifier, help: String? = null, content: @Composable ColumnScope.() -> Unit) =
    Column(modifier, verticalArrangement = Arrangement.spacedBy(Space.S)) {
        LabelText(title, Modifier.padding(horizontal = Space.M))
        if (help != null) Footnote(help, Modifier.padding(horizontal = Space.M))
        content()
    }

/** Groups under one another, [gap] apart (the first rule's last step). */
@Composable
fun Sections(modifier: Modifier = Modifier, gap: Dp = Space.Xl, content: @Composable ColumnScope.() -> Unit) =
    Column(modifier, verticalArrangement = Arrangement.spacedBy(gap), content = content)

// ---------------------------------------------------------------------- what goes in a group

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
                contentPadding = PaddingValues(horizontal = Space.Xs),
            ) { Text(option.label, maxLines = 1) }
        }
    }
}

/**
 * A row of a group: Material's own segmented list item, so its corners, press morph, gap, padding and text styles are the
 * theme's. Only the container colour is ours, and it is the group's. A row with no [onClick] is plain information: this
 * Material version has no non-clickable segmented item, so it is drawn disabled in the normal colours and read out as one line
 * (title, [value], supporting text) without a "disabled" announcement. Its end shows [value] or [trailing].
 */
@Composable
fun ListRow(
    title: String, slot: Slot, modifier: Modifier = Modifier,
    supporting: String? = null, value: String? = null, onClick: (() -> Unit)? = null, trailing: @Composable (() -> Unit)? = null,
) {
    val cs = MaterialTheme.colorScheme
    val shapes = ListItemDefaults.segmentedShapes(index = slot.index, count = slot.count)
    val container = Role.Group.container()
    val body: @Composable () -> Unit = { Text(title) }
    val more: (@Composable () -> Unit)? = supporting?.let { { Text(it) } }
    val end: (@Composable () -> Unit)? = trailing ?: value?.let { { TrailingText(it) } }
    val m = modifier.fillMaxWidth()
    if (onClick != null) SegmentedListItem(
        onClick = onClick, shapes = shapes, modifier = m, trailingContent = end, supportingContent = more,
        colors = ListItemDefaults.segmentedColors(containerColor = container), content = body,
    ) else SegmentedListItem(
        onClick = {}, enabled = false, shapes = shapes,
        modifier = m.clearAndSetSemantics { contentDescription = listOfNotNull(title, value, supporting).joinToString(", ") },
        trailingContent = end, supportingContent = more,
        colors = ListItemDefaults.segmentedColors(
            containerColor = container, disabledContainerColor = container, disabledContentColor = cs.onSurface,
            disabledSupportingContentColor = cs.onSurfaceVariant, disabledTrailingContentColor = cs.onSurfaceVariant,
        ),
        content = body,
    )
}

/**
 * A row with a switch: the one place that decides how switches look and behave. The whole row is the one control (Material's
 * checkable list item), and the switch drawn in it only shows the state, so a screen reader meets one switch, not a row and a switch.
 */
@Composable
fun SwitchRow(title: String, checked: Boolean, onChange: (Boolean) -> Unit, slot: Slot, supporting: String? = null) {
    val cs = MaterialTheme.colorScheme
    val shapes = ListItemDefaults.segmentedShapes(index = slot.index, count = slot.count)
    val container = Role.Group.container()
    SegmentedListItem(
        checked = checked, onCheckedChange = onChange, shapes = shapes, modifier = Modifier.fillMaxWidth(),
        trailingContent = { Switch(checked = checked, onCheckedChange = null, thumbContent = if (checked) ({ CheckGlyph(MaterialTheme.colorScheme.primary) }) else null) },
        supportingContent = supporting?.let { { Text(it) } },
        // A switched-on row keeps the group's look: the switch is what says "on", not the row's colour.
        colors = ListItemDefaults.segmentedColors(
            containerColor = container, selectedContainerColor = container, selectedContentColor = cs.onSurface,
            selectedTrailingContentColor = cs.onSurfaceVariant, selectedSupportingContentColor = cs.onSurfaceVariant,
        ),
        content = { Text(title) },
    )
}

/** What a row that opens something shows at its end: an optional value, then the chevron. */
@Composable
fun RowTrailing(value: String? = null, changed: Boolean = false) =
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (value != null) { TrailingText(value, changed); Spacer(Modifier.width(Space.S)) }
        ChevronGlyph(MaterialTheme.colorScheme.onSurfaceVariant)
    }

