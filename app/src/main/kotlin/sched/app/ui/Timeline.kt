package sched.app.ui

import sched.core.Fmt
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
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
) {
    val cs = MaterialTheme.colorScheme
    val occs = layout.blocks.map { it.occ }
    val focal = StatusLine.focus(now, occs)
    val note = if (countdown) Texts.countdown(StatusLine.of(now, occs)) else null

    Box(modifier.verticalScroll(scroll).fillMaxWidth().height(layout.totalDp.dp)) {
        layout.hours.forEach { h ->
            Text(
                h.label, color = cs.onSurfaceVariant, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Medium,
                textAlign = TextAlign.End, modifier = Modifier.offset(y = (h.topDp - 8f).dp).width(52.dp),
            )
        }
        layout.headers.drop(1).forEach { d ->
            Text(
                d.title, color = cs.primary, style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.offset(x = 24.dp, y = (d.topDp + 28f).dp),
            )
        }
        layout.nights.forEachIndexed { i, n ->
            val after = layout.headers.getOrNull(i + 1)
            Box(
                Modifier.offset(x = 64.dp, y = (n.topDp + 8f).dp).padding(end = 16.dp).fillMaxWidth().height((n.heightDp - 16f).dp)
                    .background(Brush.verticalGradient(listOf(cs.primary.copy(alpha = 0.14f), cs.primary.copy(alpha = 0.02f))), MaterialTheme.shapes.large)
                    .border(1.5.dp, cs.outline, MaterialTheme.shapes.large),
                contentAlignment = Alignment.Center,
            ) {
                val day = after?.date?.dayOfWeek?.getDisplayName(TextStyle.FULL, Locale.getDefault()) ?: ""
                Text(Texts.dayBegins(day), color = cs.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
            }
        }
        layout.blocks.forEach { b -> Block(b, now, isFocal = b.occ === focal, note = if (b.occ === focal) note else null, onTap) }

        // The past fades back; the now-line sits on top of everything.
        if (layout.nowDp > 0f) {
            Box(Modifier.fillMaxWidth().height(layout.nowDp.dp).background(cs.surface.copy(alpha = 0.62f)))
            Box(Modifier.offset(x = 58.dp, y = (layout.nowDp - 1f).dp).padding(end = 16.dp).fillMaxWidth().height(2.dp).background(cs.primary))
            Box(Modifier.offset(x = 52.dp, y = (layout.nowDp - 6f).dp).size(12.dp).background(cs.primary, CircleShape))
        }
    }
}

@Composable
private fun Block(b: PlacedBlock, now: LocalDateTime, isFocal: Boolean, note: String?, onTap: (Occurrence) -> Unit) {
    val cs = MaterialTheme.colorScheme
    val o = b.occ
    val container = if (isFocal) cs.primaryContainer else cs.surfaceContainerHigh
    val content = if (isFocal) cs.onPrimaryContainer else cs.onSurface
    val running = StatusLine.isRunning(o, now)

    Surface(
        onClick = { onTap(o) },
        shape = MaterialTheme.shapes.large,
        color = container,
        contentColor = content,
        modifier = Modifier.offset(x = (64 + b.lane * 20).dp, y = b.topDp.dp).padding(end = (16 + b.lane * 20).dp).fillMaxWidth().height(b.heightDp.dp),
    ) {
        Box {
            if (running) {
                val elapsed = Duration.between(o.range.start, now).toMinutes().coerceAtLeast(0)
                Box(Modifier.fillMaxWidth().height((elapsed * ContinuousLayout.DP_PER_MIN).dp.coerceAtMost(b.heightDp.dp)).background(cs.primary.copy(alpha = 0.16f)))
            }
            Column(Modifier.padding(start = 20.dp, end = 20.dp, top = if (isFocal) 26.dp else 12.dp, bottom = 12.dp)) {
                Text(
                    o.item.title.ifBlank { Texts.REMINDER },
                    style = if (isFocal) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Medium, maxLines = 1,
                )
                val t = Fmt.time(o.range.start)
                val span = if (o.item.kind == Kind.REMINDER) t else "$t – ${Fmt.time(o.range.end)}"
                val sub = if (note != null) "$span · $note" else span
                Text(sub, style = MaterialTheme.typography.bodyMedium, color = content.copy(alpha = 0.8f), maxLines = 1)
            }
        }
    }
}
