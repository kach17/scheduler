package sched.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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

private val DAY_DISC = 32.dp
private val DOT = 3.dp
private val monthFmt = DateTimeFormatter.ofPattern("LLLL yyyy", Locale.getDefault())

/**
 * The month under the date title. Pick a day and the timeline starts from it. Past days are dimmed,
 * busier days carry one to three dots. Tapping outside closes it.
 */
@Composable
fun MonthOverlay(
    shown: LocalDate, today: LocalDate, counts: Map<LocalDate, Int>, onMonth: (YearMonth) -> Unit,
    onPick: (LocalDate) -> Unit, modifier: Modifier = Modifier,
) {
    val cs = MaterialTheme.colorScheme
    var month by rememberSaveable { mutableStateOf(YearMonth.from(shown)) }
    LaunchedEffect(month) { onMonth(month) }
    val first = WeekFields.of(Locale.getDefault()).firstDayOfWeek
    val cells = MonthGrid.cells(month, today, first, counts)

    AppOverlay(modifier) {
        Column(Modifier.padding(Space.L)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AppIconButton(onClick = { month = month.minusMonths(1) }, label = Texts.PREVIOUS_MONTH) { BackGlyph() }
                Text(monthFmt.format(month).replaceFirstChar { it.uppercase() }, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
                AppIconButton(onClick = { month = month.plusMonths(1) }, label = Texts.NEXT_MONTH) { ChevronGlyph() }
            }
            Row(Modifier.fillMaxWidth().padding(top = Space.S)) {
                MonthGrid.weekdays(first).forEach {
                    Text(it.getDisplayName(TextStyle.NARROW, Locale.getDefault()), style = MaterialTheme.typography.labelMedium,
                        color = cs.onSurfaceVariant, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
                }
            }
            cells.chunked(7).forEach { week ->
                Row(Modifier.fillMaxWidth()) { week.forEach { c -> DayCell(c, selected = c.date == shown, onClick = { onPick(c.date) }, modifier = Modifier.weight(1f)) } }
            }
            Row(Modifier.fillMaxWidth().padding(top = Space.Xs), horizontalArrangement = Arrangement.End) {
                AppTextButton(onClick = { onPick(today) }) { Text(Texts.TODAY) }
            }
        }
    }
}

@Composable
private fun DayCell(c: MonthCell, selected: Boolean, onClick: () -> Unit, modifier: Modifier) {
    val cs = MaterialTheme.colorScheme
    val fill = settle(if (selected) cs.primary else if (c.today) cs.primaryContainer else cs.surfaceContainerHigh)
    val ink = settle(if (selected) cs.onPrimary else if (c.today) cs.onPrimaryContainer else cs.onSurface)
    val dim = if (!c.inMonth) Dim.Off else if (c.past && !selected) Dim.Past else Dim.None
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    Column(modifier.heightIn(min = Measure.Touch).dimmed(dim).tappable(onClick, minTouch = false, source = source).spoken(Texts.dayDescription(c.date, c.count), chosen = selected),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Box(Modifier.size(DAY_DISC).pressDisc(fill, pressed), contentAlignment = Alignment.Center) {
            CappedFontScale { Text(c.date.dayOfMonth.toString(), color = ink, style = MaterialTheme.typography.bodyMedium) }
        }
        Row(Modifier.height(DOT * 2).padding(top = Space.Xxs), horizontalArrangement = Arrangement.spacedBy(Space.Xxs)) {
            repeat(c.dots) { Box(Modifier.size(DOT).disc(cs.primary)) }
        }
    }
}
