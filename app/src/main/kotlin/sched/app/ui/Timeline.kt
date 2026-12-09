package sched.app.ui

import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.platform.LocalDensity
import sched.core.Fmt
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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

/** Where things sit across the timeline, from the left edge. */
private val LABEL_W = 60.dp              // wide enough for "10:00 PM" on one line
private val GUTTER = Space.L + LABEL_W + Space.S   // blocks start here; the hour labels sit between the screen margin and this
private val LABEL_LIFT = 8.dp           // an hour label rises by half its height so it centres on its line
private val HEADER_DROP = 16.dp
private val NOW_LINE = 2.dp
private val NOW_DOT = 12.dp
private val NOW_LINE_X = GUTTER - NOW_DOT / 2   // the dot is centred on where the line starts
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
    val note = Texts.countdown(StatusLine.of(now, occs))
    val density = LocalDensity.current.density

    Box(
        modifier.verticalScroll(scroll).fillMaxWidth().height(layout.totalDp.dp)
            .tappedAt(Texts.NEW_EVENT, onAction = { onEmptyTap(now.withSecond(0).withNano(0)) }) { at -> ContinuousLayout.timeAt(layout, at.y / density, now)?.let(onEmptyTap) },
    ) {
        hint?.let {
            val y = maxOf(layout.nowDp, layout.hours.firstOrNull()?.topDp ?: 0f)
            AppText(it, Type.Body, Modifier.placedAt(y.dp + Space.Xl, start = GUTTER, end = Space.L), Ink.Quiet)
        }
        layout.hours.forEach { h ->
            AppText(
                h.label, Type.TinyStrong,
                Modifier.placedAt(h.topDp.dp - LABEL_LIFT, start = Space.L).width(LABEL_W).wrapContentWidth(Alignment.End, unbounded = true).decorative(),
                Ink.Quiet, align = TextAlign.End, maxLines = 1, softWrap = false,
            )
        }
        layout.headers.drop(1).forEach { d ->
            AppText(d.title, Type.Label, Modifier.placedAt(d.topDp.dp + HEADER_DROP, start = Space.L).asHeading(), Ink.Accent)
        }
        layout.nights.forEachIndexed { i, n ->
            val after = layout.headers.getOrNull(i + 1)
            // The night is an ordinary quiet block, in the same family as the others: no gradient, no outline of its own.
            AppSurface(Role.Night, Modifier.placedAt(n.topDp.dp + Space.S, start = GUTTER, end = Space.L).fillMaxWidth().height(n.heightDp.dp - Space.S * 2)) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    val day = after?.date?.dayOfWeek?.let(Texts::weekdayName) ?: ""
                    AppText(Texts.dayBegins(day), Type.Small)
                }
            }
        }
        layout.blocks.forEach { b ->
            val isSelected = selected != null && b.occ.item.id == selected.item.id && b.occ.range.start == selected.range.start
            // Keyed by what it is, so a block that stays keeps its place, and one that is new (another day, a new item) fades in.
            key(b.occ.item.id, b.occ.range.start) {
                Arrive(Modifier.placed(b)) { Block(b, now, isFocal = b.occ === focal, selected = isSelected, note = if (b.occ === focal) note else null, onTap) }
            }
        }
        ghost?.let { Block(it, now, isFocal = false, selected = true, note = null, onTap = {}, modifier = Modifier.placed(it)) }

        // The past fades back; the now-line sits on top of everything.
        if (layout.nowDp > 0f) {
            Box(Modifier.fillMaxWidth().height(layout.nowDp.dp).background(cs.surface.tint(Emphasis.PastVeil)))
            Box(Modifier.placedAt(layout.nowDp.dp - NOW_LINE / 2, start = NOW_LINE_X, end = Space.L).fillMaxWidth().height(NOW_LINE).background(cs.primary))
            Box(Modifier.placedAt(layout.nowDp.dp - NOW_DOT / 2, start = NOW_LINE_X - NOW_DOT / 2).size(NOW_DOT).disc(cs.primary))
        }
    }
}

/** Where a block sits on the timeline: its lane across, its start down, its length tall. */
private fun Modifier.placed(b: PlacedBlock): Modifier =
    // Padding first, so the width left over is measured after the gutter: the right edge always stops at the screen's margin.
    placedAt(b.topDp.dp, start = GUTTER + LANE_STEP * b.lane, end = Space.L + LANE_STEP * b.lane).fillMaxWidth().height(b.heightDp.dp)

@Composable
private fun Block(b: PlacedBlock, now: LocalDateTime, isFocal: Boolean, selected: Boolean, note: String?, onTap: (Occurrence) -> Unit, modifier: Modifier = Modifier.fillMaxSize()) {
    val cs = MaterialTheme.colorScheme
    val o = b.occ
    val role = when { selected -> Role.BlockOpen; isFocal -> Role.BlockNow; else -> Role.Block }
    val running = StatusLine.isRunning(o, now)

    AppSurface(
        role,
        onClick = { onTap(o) },
        modifier = modifier,
    ) {
        Box {
            if (running) {
                val elapsed = Duration.between(o.range.start, now).toMinutes().coerceAtLeast(0)
                Box(Modifier.fillMaxWidth().height((elapsed * ContinuousLayout.DP_PER_MIN).dp.coerceAtMost(b.heightDp.dp)).background(cs.primary.tint(Emphasis.Progress)))
            }
            val titleType = if (isFocal) Type.Title else Type.Heading
            val titleStyle = titleType.style()
            val subStyle = Type.Small.style()
            val title = o.item.title.ifBlank { Texts.REMINDER }
            val t = Fmt.time(o.range.start)
            val span = if (o.item.kind == Kind.REMINDER) t else "$t – ${Fmt.time(o.range.end)}"
            val sub = if (note != null) "$span · $note" else span
            // A block's height is its length, so at a large font two lines may not fit: then the time joins the title's line.
            val pad = Space.M * 2 + if (isFocal) Space.S else 0.dp
            val two = with(LocalDensity.current) { b.heightDp.dp >= pad + titleStyle.lineHeight.toDp() + subStyle.lineHeight.toDp() }
            Column(Modifier.padding(horizontal = Space.L, vertical = Space.M).padding(top = if (isFocal) Space.S else 0.dp)) {
                if (two) {
                    AppText(title, titleType, ink = Ink.Inherit, maxLines = 1)
                    AppText(sub, Type.Small, ink = Ink.InheritSoft, maxLines = 1)
                } else AppText("$title · $t", titleType, ink = Ink.Inherit, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}
