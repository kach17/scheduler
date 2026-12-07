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
import sched.app.presentation.GapChoice
import sched.app.presentation.Texts
import java.time.LocalTime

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
            ListRow(Texts.SLEEP, first = true, last = false, onClick = { pendingFrom = st.sleepFrom; sleepStep = 1 },
                trailing = { TrailingText("${fmt(st.sleepFrom)} – ${fmt(st.sleepTo)}") })
            Spacer(Modifier.height(2.dp))
            ListRow(Texts.GAP_TITLE, first = false, last = true, onClick = { sheet = "gap" },
                trailing = { TrailingText(st.gap.label) })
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

    if (sheet == "gap") {
        ModalBottomSheet(onDismissRequest = { sheet = null }) {
            var chosen by remember { mutableStateOf(st.gap) }
            SheetBody {
                SheetTitle(Texts.GAP_TITLE)
                SheetText(Texts.GAP_HELP)
                Spacer(Modifier.height(12.dp))
                ConnectedGroup(GapChoice.entries, chosen, { chosen = it })
                Spacer(Modifier.height(20.dp))
                ActionButton(Texts.DONE, true, { vm.setGap(chosen); sheet = null }, Modifier.fillMaxWidth())
            }
        }
    }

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

    preview?.let { p ->
        ModalBottomSheet(onDismissRequest = vm::cancelImport) {
            SheetBody {
                SheetTitle(Texts.IMPORT_TITLE)
                SheetText(p.fileName)
                Spacer(Modifier.height(8.dp))
                ListRow(Texts.newEvents(p.fresh.size), first = true, last = true, supporting = if (p.duplicates > 0) Texts.alreadyHere(p.duplicates) else null)
                Spacer(Modifier.height(16.dp))
                if (p.fresh.isNotEmpty()) ActionRow(Act(Texts.CANCEL, vm::cancelImport, 2f), Act(Texts.addCount(p.fresh.size), vm::confirmImport, 3f, primary = true))
                else ActionRow(Act(Texts.CANCEL, vm::cancelImport))
            }
        }
    }
}

private fun fmt(t: LocalTime) = "%02d:%02d".format(t.hour, t.minute)
