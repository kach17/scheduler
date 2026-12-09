package sched.app.ui

import sched.core.Fmt
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import sched.app.logic.Continuous
import sched.app.logic.ContinuousLayout
import sched.app.logic.PlacedBlock
import sched.app.presentation.Texts
import sched.app.logic.StatusLine
import sched.core.Kind
import sched.core.Occurrence
import java.time.Duration
import java.time.LocalDateTime
import java.time.format.TextStyle
import java.util.Locale

/** Where things sit across the timeline, from the left edge. */
private val GUTTER = 64.dp              // blocks start here; the hour labels sit in the space before
private val LABEL_W = 52.dp
private val LABEL_LIFT = 8.dp           // an hour label rises by half its height so it centres on its line
private val HEADER_DROP = 28.dp
private val NOW_LINE = 2.dp
private val NOW_LINE_X = 58.dp
private val NOW_DOT = 12.dp
private val OUTLINE = 1.5.dp
private val LANE_STEP = 20.dp           // overlapping blocks step in by this much

/**
 * Days are one continuous scroll: scrolling down is simply later. Each day shows only its waking hours;
 * the sleeping hours are a quiet outlined card. Everything above "now" fades back.
 */
@Composable
fun Timeline(
    layout: Continuous,
    now: LocalDateTime,
    scroll: ScrollState,
    onTap: (Occurrence) -> Unit,
    modifier: Modifier = Modifier,
    countdown: Boolean = false,
    /** The item the edit form is open for: drawn solid so it stays findable behind the sheet. */
    selected: Occurrence? = null,
    /** A block for the slot the person tapped while the add form is open. */
    ghost: PlacedBlock? = null,
    onEmptyTap: (LocalDateTime) -> Unit = {},
    /** Shown just under the now-line (or the first hour, on another day) when there is nothing to show. */
    hint: String? = null,
) {
    val cs = MaterialTheme.colorScheme
    val occs = layout.blocks.map { it.occ }
    val focal = StatusLine.focus(now, occs)
    val note = if (countdown) Texts.countdown(StatusLine.of(now, occs)) else null

    Box(
        modifier.verticalScroll(scroll).fillMaxWidth().height(layout.totalDp.dp)
            .pointerInput(layout, now) { detectTapGestures { at -> ContinuousLayout.timeAt(layout, at.y / density, now)?.let(onEmptyTap) } },
    ) {
        hint?.let {
            val y = maxOf(layout.nowDp, layout.hours.firstOrNull()?.topDp ?: 0f)
            Text(it, color = cs.onSurfaceVariant, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.offset(x = GUTTER, y = y.dp + Space.Xl).padding(end = Space.Xl))
        }
        layout.hours.forEach { h ->
            Text(
                h.label, color = cs.onSurfaceVariant, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Medium,
                textAlign = TextAlign.End, modifier = Modifier.offset(y = h.topDp.dp - LABEL_LIFT).width(LABEL_W),
            )
        }
        layout.headers.drop(1).forEach { d ->
            Text(
                d.title, color = cs.primary, style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.offset(x = Space.Xl, y = d.topDp.dp + HEADER_DROP),
            )
        }
        layout.nights.forEachIndexed { i, n ->
            val after = layout.headers.getOrNull(i + 1)
            Box(
                Modifier.offset(x = GUTTER, y = n.topDp.dp + Space.S).padding(end = Space.L).fillMaxWidth().height(n.heightDp.dp - Space.S * 2)
                    .background(Brush.verticalGradient(listOf(cs.primary.tint(Emphasis.NightTop), cs.primary.tint(Emphasis.NightBottom))), MaterialTheme.shapes.large)
                    .border(OUTLINE, cs.outline, MaterialTheme.shapes.large),
                contentAlignment = Alignment.Center,
            ) {
                val day = after?.date?.dayOfWeek?.getDisplayName(TextStyle.FULL, Locale.getDefault()) ?: ""
                Text(Texts.dayBegins(day), color = cs.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
            }
        }
        layout.blocks.forEach { b ->
            val isSelected = selected != null && b.occ.item.id == selected.item.id && b.occ.range.start == selected.range.start
            Block(b, now, isFocal = b.occ === focal, selected = isSelected, note = if (b.occ === focal) note else null, onTap)
        }
        ghost?.let { Block(it, now, isFocal = false, selected = true, note = null, onTap = {}) }

        // The past fades back; the now-line sits on top of everything.
        if (layout.nowDp > 0f) {
            Box(Modifier.fillMaxWidth().height(layout.nowDp.dp).background(cs.surface.tint(Emphasis.PastVeil)))
            Box(Modifier.offset(x = NOW_LINE_X, y = layout.nowDp.dp - NOW_LINE / 2).padding(end = Space.L).fillMaxWidth().height(NOW_LINE).background(cs.primary))
            Box(Modifier.offset(x = LABEL_W, y = layout.nowDp.dp - NOW_DOT / 2).size(NOW_DOT).disc(cs.primary))
        }
    }
}

@Composable
private fun Block(b: PlacedBlock, now: LocalDateTime, isFocal: Boolean, selected: Boolean, note: String?, onTap: (Occurrence) -> Unit) {
    val cs = MaterialTheme.colorScheme
    val o = b.occ
    val role = when { selected -> Role.BlockOpen; isFocal -> Role.BlockNow; else -> Role.Block }
    val running = StatusLine.isRunning(o, now)

    AppSurface(
        role,
        onClick = { onTap(o) },
        modifier = Modifier.offset(x = GUTTER + LANE_STEP * b.lane, y = b.topDp.dp).padding(end = Space.L + LANE_STEP * b.lane).fillMaxWidth().height(b.heightDp.dp),
    ) {
        Box {
            if (running) {
                val elapsed = Duration.between(o.range.start, now).toMinutes().coerceAtLeast(0)
                Box(Modifier.fillMaxWidth().height((elapsed * ContinuousLayout.DP_PER_MIN).dp.coerceAtMost(b.heightDp.dp)).background(cs.primary.tint(Emphasis.Progress)))
            }
            Column(Modifier.padding(horizontal = Space.L, vertical = Space.M).padding(top = if (isFocal) Space.S else 0.dp)) {
                Text(
                    o.item.title.ifBlank { Texts.REMINDER },
                    style = if (isFocal) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Medium, maxLines = 1,
                )
                val t = Fmt.time(o.range.start)
                val span = if (o.item.kind == Kind.REMINDER) t else "$t – ${Fmt.time(o.range.end)}"
                val sub = if (note != null) "$span · $note" else span
                Text(sub, style = MaterialTheme.typography.bodyMedium, color = LocalContentColor.current.tint(Emphasis.Secondary), maxLines = 1)
            }
        }
    }
}
