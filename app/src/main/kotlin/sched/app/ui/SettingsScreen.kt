@file:OptIn(ExperimentalMaterial3Api::class)

package sched.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import sched.app.presentation.GapChoice
import sched.app.presentation.ThemeChoice
import sched.app.presentation.Texts
import sched.core.Fmt

/** Few rows, on purpose: every extra setting is another decision. */
@Composable
fun SettingsScreen(vm: MainViewModel, resumes: Int) {
    val actions = LocalActions.current
    val st by vm.settings.collectAsState()
    val preview by vm.importPreview.collectAsState()
    var sleepOpen by rememberSaveable { mutableStateOf(false) }
    var spacingOpen by rememberSaveable { mutableStateOf(false) }
    var themeOpen by rememberSaveable { mutableStateOf(false) }

    AppScreen {
        CollapsingScreen(Texts.SETTINGS) { scrolls ->
            Sections(scrolls.verticalScroll(rememberScrollState()).padding(horizontal = Space.L)) {
                // Only what still needs doing, read from the phone again each time the person comes back from a system page.
                // When everything works there is nothing to show, so the section is not there at all.
                val setup = remember(resumes) { vm.setup.all().filter { !it.ok } }
                if (setup.isNotEmpty()) Section(Texts.SECTION_SETUP) {
                    AppGroup(setup) { item, slot ->
                        val fix = item.fix
                        ListRow(
                            item.title, slot, supporting = item.problem,
                            onClick = fix?.let { f -> { actions.fix(f) } },
                            trailing = { AttentionPill(Texts.NEEDS_ATTENTION) },
                        )
                    }
                }
                Section(Texts.SECTION_PLANNING) {
                    AppGroup(2) { i, slot ->
                        if (i == 0) ListRow(
                            Texts.SLEEP, slot, onClick = { sleepOpen = true },
                            trailing = { RowTrailing("${Fmt.time(st.sleepFrom)} – ${Fmt.time(st.sleepTo)}") },
                        ) else ListRow(
                            Texts.SPACING, slot, supporting = Texts.SPACING_HELP, onClick = { spacingOpen = true },
                            trailing = { RowTrailing(st.gap.label) },
                        )
                    }
                }
                Section(Texts.SECTION_LOOK) {
                    ListRow(Texts.THEME_TITLE, Slot.Alone, onClick = { themeOpen = true }, trailing = { RowTrailing(st.theme.label) })
                }
                Section(Texts.SECTION_VOICE) {
                    SwitchRow(Texts.SPOKEN_REPLIES, st.speakReplies, vm::setSpeakReplies, Slot.Alone, supporting = Texts.SPOKEN_REPLIES_HELP)
                }
                Section(Texts.SECTION_CALENDAR) {
                    ListRow(Texts.IMPORT_ROW, Slot.Alone, supporting = Texts.IMPORT_ROW_HELP, onClick = actions.pickFile,
                        trailing = { RowTrailing() })
                }
                Footnote(Texts.ON_THIS_PHONE, Modifier.align(Alignment.CenterHorizontally).padding(vertical = Space.Xxl))
            }
        }
    }

    if (sleepOpen) TimeStepsDialog(
        titles = listOf(Texts.BEDTIME, Texts.WAKE_UP),
        initial = { step, _ -> if (step == 0) st.sleepFrom else st.sleepTo },
        onDone = { (from, to) -> vm.setSleep(from, to); sleepOpen = false },
        onDismiss = { sleepOpen = false },
    )

    if (spacingOpen) AppChoiceDialog(Texts.SPACING, GapChoice.entries, st.gap, onSelect = { vm.setGap(it); spacingOpen = false }, onDismiss = { spacingOpen = false })

    if (themeOpen) AppChoiceDialog(Texts.THEME_TITLE, ThemeChoice.entries, st.theme, onSelect = { vm.setTheme(it); themeOpen = false }, onDismiss = { themeOpen = false })

    preview?.let { p -> ImportSheet(p, onConfirm = vm::confirmImport) }
}
