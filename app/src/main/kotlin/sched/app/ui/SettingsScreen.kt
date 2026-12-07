@file:OptIn(ExperimentalMaterial3Api::class)

package sched.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import sched.app.presentation.Texts
import java.time.LocalTime

private enum class DayRow { SLEEP, GAP }

/** Four rows, on purpose: every extra setting is another decision. */
@Composable
fun SettingsScreen(vm: MainViewModel, onBack: () -> Unit, onPickFile: () -> Unit) {
    val st by vm.settings.collectAsState()
    val preview by vm.importPreview.collectAsState()
    val cs = MaterialTheme.colorScheme
    var sheet by remember { mutableStateOf<String?>(null) }       // "gap"
    var sleepStep by remember { mutableIntStateOf(0) }            // 0 closed, 1 bedtime, 2 wake-up
    var pendingFrom by remember { mutableStateOf(st.sleepFrom) }
    BackHandler(onBack = onBack)

    Box(Modifier.fillMaxSize().background(cs.surface).systemBarsPadding()) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            Row(Modifier.padding(top = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                FilledTonalIconButton(onClick = onBack, modifier = Modifier.size(48.dp).semantics { contentDescription = Texts.BACK }, shape = MaterialTheme.shapes.large) { BackGlyph(cs.onSecondaryContainer) }
                Spacer(Modifier.width(16.dp))
                Text(Texts.SETTINGS, style = MaterialTheme.typography.headlineSmall)
            }
            SectionLabel(Texts.SECTION_DAY)
            SegmentedList(DayRow.entries) { row, first, last ->
                when (row) {
                    DayRow.SLEEP -> ListRow(
                        Texts.SLEEP, first, last,
                        onClick = { pendingFrom = st.sleepFrom; sleepStep = 1 },
                        trailing = { TrailingText("${fmt(st.sleepFrom)} – ${fmt(st.sleepTo)}") },
                    )
                    DayRow.GAP -> ListRow(
                        Texts.GAP_TITLE, first, last,
                        onClick = { sheet = "gap" },
                        trailing = { TrailingText(st.gap.label) },
                    )
                }
            }
            SectionLabel(Texts.SECTION_VOICE)
            ListRow(Texts.SPOKEN_REPLIES, first = true, last = true, supporting = Texts.SPOKEN_REPLIES_HELP,
                trailing = {
                    Switch(checked = st.speakReplies, onCheckedChange = vm::setSpeakReplies,
                        thumbContent = if (st.speakReplies) ({ CheckGlyph(cs.primary) }) else null)
                })
            SectionLabel(Texts.SECTION_CALENDAR)
            ListRow(Texts.IMPORT_ROW, first = true, last = true, supporting = Texts.IMPORT_ROW_HELP, onClick = onPickFile,
                trailing = { ChevronGlyph(cs.onSurfaceVariant) })
            Text(Texts.ON_THIS_PHONE, color = cs.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = 48.dp, bottom = 32.dp))
        }
    }

    if (sheet == "gap") GapSheet(st.gap, onSelect = vm::setGap, onDismiss = { sheet = null })

    if (sleepStep > 0) {
        val initial = if (sleepStep == 1) st.sleepFrom else st.sleepTo
        val timeState = rememberTimePickerState(initial.hour, initial.minute, is24Hour = true)
        AlertDialog(
            onDismissRequest = { sleepStep = 0 },
            title = { Text(if (sleepStep == 1) Texts.BEDTIME else Texts.WAKE_UP) },
            text = { TimePicker(state = timeState) },
            confirmButton = {
                TextButton(onClick = {
                    val t = LocalTime.of(timeState.hour, timeState.minute)
                    if (sleepStep == 1) { pendingFrom = t; sleepStep = 2 } else { vm.setSleep(pendingFrom, t); sleepStep = 0 }
                }) { Text(if (sleepStep == 1) Texts.NEXT else Texts.DONE) }
            },
            dismissButton = { TextButton(onClick = { sleepStep = 0 }) { Text(Texts.CANCEL) } },
        )
    }

    preview?.let { p -> ImportSheet(p, onConfirm = vm::confirmImport, onDismiss = vm::cancelImport) }
}

private fun fmt(t: LocalTime) = "%02d:%02d".format(t.hour, t.minute)
