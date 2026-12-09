package sched.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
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
import java.time.temporal.WeekFields
import java.util.Locale

private val DAY_DISC = 32.dp
private val DOT = 3.dp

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
        // Months turn like days do: a sideways swipe is one month, left = later.
        Column(Modifier.padding(Space.L).swipedSideways { by -> month = month.plusMonths(by.toLong()) }) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AppIconButton(onClick = { month = month.minusMonths(1) }, label = Texts.PREVIOUS_MONTH) { BackGlyph() }
                AppText(Texts.monthTitle(month), Type.Subtitle, Modifier.weight(1f).asHeading(), align = TextAlign.Center)
                AppIconButton(onClick = { month = month.plusMonths(1) }, label = Texts.NEXT_MONTH) { ChevronGlyph() }
            }
            Row(Modifier.fillMaxWidth().padding(top = Space.S)) {
                MonthGrid.weekdays(first).forEach {
                    AppText(Texts.weekdayInitial(it), Type.Tiny, Modifier.weight(1f), Ink.Quiet, align = TextAlign.Center)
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
    val ink = if (selected) Ink.OnStrong else if (c.today) Ink.OnContainer else Ink.Normal
    val dim = if (!c.inMonth) Dim.Off else if (c.past && !selected) Dim.Past else Dim.None
    val press = rememberPress()
    Column(modifier.heightIn(min = Measure.Touch).dimmed(dim).tappable(onClick, source = press.source).spoken(Texts.dayDescription(c.date, c.count), chosen = selected),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Box(Modifier.size(DAY_DISC).pressDisc(fill, press.pressed), contentAlignment = Alignment.Center) {
            CappedFontScale { AppText(c.date.dayOfMonth.toString(), Type.Small, ink = ink) }
        }
        Row(Modifier.height(DOT * 2).padding(top = Space.Xxs), horizontalArrangement = Arrangement.spacedBy(Space.Xxs)) {
            repeat(c.dots) { Box(Modifier.size(DOT).disc(cs.primary)) }
        }
    }
}
