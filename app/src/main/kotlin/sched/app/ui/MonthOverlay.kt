package sched.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import sched.app.logic.MonthCell
import sched.app.logic.MonthGrid
import sched.app.presentation.Texts
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.time.temporal.WeekFields
import java.util.Locale

private val monthFmt = DateTimeFormatter.ofPattern("LLLL yyyy", Locale.getDefault())

/**
 * The month under the date title. Pick a day and the timeline starts from it. Past days are dimmed,
 * busier days carry one to three dots. Tapping outside closes it.
 */
@Composable
fun MonthOverlay(
    shown: LocalDate, today: LocalDate, counts: Map<LocalDate, Int>, onMonth: (YearMonth) -> Unit,
    onPick: (LocalDate) -> Unit, onDismiss: () -> Unit, modifier: Modifier = Modifier,
) {
    val cs = MaterialTheme.colorScheme
    var month by remember { mutableStateOf(YearMonth.from(shown)) }
    LaunchedEffect(month) { onMonth(month) }
    val first = WeekFields.of(Locale.getDefault()).firstDayOfWeek
    val cells = MonthGrid.cells(month, today, first, counts)

    Box(modifier.fillMaxSize().clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onDismiss)) {
        Surface(
            shape = MaterialTheme.shapes.extraLarge, color = cs.surfaceContainerHigh, shadowElevation = 6.dp,
            modifier = Modifier.align(Alignment.TopCenter).padding(top = 104.dp, start = 16.dp, end = 16.dp).fillMaxWidth()
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = {}),
        ) {
            Column(Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    AppIconButton(onClick = { month = month.minusMonths(1) }, modifier = Modifier.semantics { contentDescription = Texts.PREVIOUS_MONTH }) { BackGlyph(cs.onSurface) }
                    Text(monthFmt.format(month).replaceFirstChar { it.uppercase() }, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
                    AppIconButton(onClick = { month = month.plusMonths(1) }, modifier = Modifier.semantics { contentDescription = Texts.NEXT_MONTH }) { ChevronGlyph(cs.onSurface) }
                }
                Row(Modifier.fillMaxWidth().padding(top = 8.dp)) {
                    MonthGrid.weekdays(first).forEach {
                        Text(it.getDisplayName(TextStyle.NARROW, Locale.getDefault()), style = MaterialTheme.typography.labelMedium,
                            color = cs.onSurfaceVariant, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
                    }
                }
                cells.chunked(7).forEach { week ->
                    Row(Modifier.fillMaxWidth()) { week.forEach { c -> DayCell(c, selected = c.date == shown, onClick = { onPick(c.date) }, modifier = Modifier.weight(1f)) } }
                }
                Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.End) {
                    AppTextButton(onClick = { onPick(today) }) { Text(Texts.TODAY) }
                }
            }
        }
    }
}

@Composable
private fun DayCell(c: MonthCell, selected: Boolean, onClick: () -> Unit, modifier: Modifier) {
    val cs = MaterialTheme.colorScheme
    val fill = if (selected) cs.primary else if (c.today) cs.primaryContainer else cs.surfaceContainerHigh
    val ink = if (selected) cs.onPrimary else if (c.today) cs.onPrimaryContainer else cs.onSurface
    Column(modifier.height(48.dp).alpha(if (!c.inMonth) 0.38f else if (c.past && !selected) 0.55f else 1f).clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Box(Modifier.size(32.dp).background(fill, CircleShape), contentAlignment = Alignment.Center) {
            Text(c.date.dayOfMonth.toString(), color = ink, style = MaterialTheme.typography.bodyMedium)
        }
        Row(Modifier.height(6.dp).padding(top = 2.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            repeat(c.dots) { Box(Modifier.size(3.dp).background(cs.primary, CircleShape)) }
        }
    }
}
