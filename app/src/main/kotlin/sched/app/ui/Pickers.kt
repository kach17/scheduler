@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package sched.app.ui

import androidx.compose.material3.*
import androidx.compose.runtime.*
import sched.app.presentation.Texts
import sched.core.Fmt
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset

/**
 * One or more time pickers in a row: each step says Next, the last says Done. Sleep uses two (bedtime, wake-up),
 * an event uses two (starts, ends) or one (a reminder). `initial` may look at what was already picked, so an end time
 * can start from the new start plus the old length. Follows the phone's 12/24-hour setting.
 */
@Composable
fun TimeStepsDialog(titles: List<String>, initial: (step: Int, picked: List<LocalTime>) -> LocalTime, onDone: (List<LocalTime>) -> Unit, onDismiss: () -> Unit) {
    val picked = remember { mutableStateListOf<LocalTime>() }
    var mode by remember { mutableStateOf(TimePickerDisplayMode.Picker) }
    val step = picked.size.coerceAtMost(titles.lastIndex)     // after the last pick the dialog is about to go; never index past the end
    key(step) {
        val from = initial(step, picked.toList())
        val state = rememberTimePickerState(from.hour, from.minute, is24Hour = Fmt.use24Hour())
        val last = step == titles.lastIndex
        AppTimeDialog(
            title = titles[step],
            mode = mode, onMode = { mode = it },
            onDismiss = onDismiss,
            content = { m -> if (m == TimePickerDisplayMode.Picker) TimePicker(state = state) else TimeInput(state = state) },
            confirm = {
                DialogButton(if (last) Texts.DONE else Texts.NEXT) {
                    picked.add(LocalTime.of(state.hour, state.minute))
                    if (last) onDone(picked.toList())
                }
            },
            // After the first step the left button goes back a step; Cancel is still the dialog's own Back and a tap outside.
            cancel = {
                if (step > 0) DialogButton(Texts.BACK) { picked.removeAt(picked.lastIndex) } else DialogButton(Texts.CANCEL, onDismiss)
            },
        )
    }
}

/** The phone's own date picker. Its dates are UTC midnights, so they are converted both ways without the local zone. */
@Composable
fun DatePickDialog(initial: LocalDate, onPick: (LocalDate) -> Unit, onDismiss: () -> Unit) {
    val state = rememberDatePickerState(initialSelectedDateMillis = initial.atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli())
    AppDatePickerDialog(
        onDismiss = onDismiss,
        confirm = {
            DialogButton(Texts.DONE) { state.selectedDateMillis?.let { onPick(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()) } }
        },
        cancel = { DialogButton(Texts.CANCEL, onDismiss) },
    ) { DatePicker(state = state) }
}
