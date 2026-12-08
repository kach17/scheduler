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
import sched.app.presentation.SetupFix
import sched.app.presentation.ThemeChoice
import sched.app.presentation.Texts
import sched.core.Fmt
import java.time.LocalTime

private enum class DayRow { SLEEP, GAP }

/** Few rows, on purpose: every extra setting is another decision. */
@Composable
fun SettingsScreen(vm: MainViewModel, resumes: Int, onFix: (SetupFix) -> Unit, onBack: () -> Unit, onPickFile: () -> Unit) {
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
                AppTonalIconButton(onClick = onBack, modifier = Modifier.size(48.dp).semantics { contentDescription = Texts.BACK }) { BackGlyph(cs.onSecondaryContainer) }
                Spacer(Modifier.width(16.dp))
                Text(Texts.SETTINGS, style = MaterialTheme.typography.headlineSmall)
            }
            // Read from the phone again each time the person comes back from a system page, so "On" is always true.
            val setup = remember(resumes) { vm.setup.all() }
            SectionLabel(Texts.SECTION_SETUP)
            SegmentedList(setup) { item, first, last ->
                val fix = item.fix
                ListRow(
                    item.title, first, last, supporting = item.problem,
                    onClick = fix?.let { f -> { onFix(f) } },
                    trailing = { if (fix == null) OnMark(Texts.SETUP_ON) else AttentionPill(Texts.NEEDS_ATTENTION) },
                )
            }
            SectionLabel(Texts.SECTION_DAY)
            SegmentedList(DayRow.entries) { row, first, last ->
                when (row) {
                    DayRow.SLEEP -> ListRow(
                        Texts.SLEEP, first, last,
                        onClick = { pendingFrom = st.sleepFrom; sleepStep = 1 },
                        trailing = { TrailingText("${Fmt.time(st.sleepFrom)} – ${Fmt.time(st.sleepTo)}") },
                    )
                    DayRow.GAP -> ListRow(
                        Texts.GAP_TITLE, first, last,
                        onClick = { sheet = "gap" },
                        trailing = { TrailingText(st.gap.label) },
                    )
                }
            }
            SectionLabel(Texts.SECTION_LOOK)
            Text(Texts.THEME_TITLE, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(start = 4.dp, bottom = 8.dp))
            ConnectedGroup(ThemeChoice.entries, st.theme, vm::setTheme)
            Spacer(Modifier.height(8.dp))
            SwitchRow(Texts.COUNTDOWN_TITLE, st.countdown, vm::setCountdown, first = true, last = true, supporting = Texts.COUNTDOWN_HELP)
            SectionLabel(Texts.SECTION_VOICE)
            SwitchRow(Texts.SPOKEN_REPLIES, st.speakReplies, vm::setSpeakReplies, first = true, last = true, supporting = Texts.SPOKEN_REPLIES_HELP)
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
                AppTextButton(onClick = {
                    val t = LocalTime.of(timeState.hour, timeState.minute)
                    if (sleepStep == 1) { pendingFrom = t; sleepStep = 2 } else { vm.setSleep(pendingFrom, t); sleepStep = 0 }
                }) { Text(if (sleepStep == 1) Texts.NEXT else Texts.DONE) }
            },
            dismissButton = { AppTextButton(onClick = { sleepStep = 0 }) { Text(Texts.CANCEL) } },
        )
    }

    preview?.let { p -> ImportSheet(p, onConfirm = vm::confirmImport, onDismiss = vm::cancelImport) }
}
