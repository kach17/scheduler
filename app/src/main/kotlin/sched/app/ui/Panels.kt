@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package sched.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import sched.app.presentation.*
import sched.core.MissedAction
import sched.core.Occurrence
import sched.core.Slot

/** Height of the floating toolbar zone that capture sheets leave free at the bottom. */
private val TOOLBAR_ZONE = 112.dp
private const val MAX_ROWS = 6

/**
 * Every panel is a bottom sheet. Edit and its more-options sheet are modal. The rest are not: they sit behind the
 * floating toolbar, because answering "yes" or "no" means holding the mic.
 */
@Composable
fun PanelHost(vm: MainViewModel, panel: Panel, modifier: Modifier = Modifier) {
    when (panel) {
        Panel.None -> {}
        is Panel.Edit -> ModalBottomSheet(onDismissRequest = vm::dismiss) { EditContent(vm, panel.occ) }
        is Panel.EditMore -> ModalBottomSheet(onDismissRequest = vm::dismiss) { EditMoreContent(vm, panel.occ) }
        else -> CaptureSheet(modifier, bottom = if (panel is Panel.Typing) 16.dp else TOOLBAR_ZONE, ime = panel is Panel.Typing) { CaptureContent(vm, panel) }
    }
}

@Composable
private fun CaptureSheet(modifier: Modifier, bottom: Dp, ime: Boolean, content: @Composable ColumnScope.() -> Unit) {
    val big = MaterialTheme.shapes.extraLarge
    Surface(
        modifier.fillMaxWidth().then(if (ime) Modifier.imePadding() else Modifier),
        shape = RoundedCornerShape(topStart = big.topStart, topEnd = big.topEnd, bottomStart = CornerSize(0.dp), bottomEnd = CornerSize(0.dp)),
        color = MaterialTheme.colorScheme.surfaceContainerLow, shadowElevation = 6.dp,
    ) {
        Column(Modifier.padding(start = 24.dp, end = 24.dp, bottom = bottom)) {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { BottomSheetDefaults.DragHandle() }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
        }
    }
}

@Composable
private fun ColumnScope.CaptureContent(vm: MainViewModel, panel: Panel) {
    when (panel) {
        Panel.Typing -> TypingBox(vm)
        is Panel.Ask -> {
            SheetTitle(panel.pending.question)
            if (panel.pending.slot == Slot.DURATION) {
                Spacer(Modifier.height(8.dp))
                ConnectedGroup(DurationChoice.entries, selected = null, onSelect = { vm.submit(it.label) })
            }
        }
        is Panel.Propose -> {
            SheetTitle(panel.proposal.summary)
            panel.proposal.notes.forEach { SheetText(it) }
            panel.proposal.warnings.forEach { Warning(it) }
            ActionRow(Act(Texts.CONFIRM, vm::confirm, 3f, primary = true), Act(Texts.NOT_NOW, vm::dismiss, 2f))
        }
        is Panel.Choose -> {
            SheetTitle(Texts.WHICH_ONE)
            Spacer(Modifier.height(8.dp))
            SegmentedList(panel.ambiguous.candidates) { item, first, last ->
                ListRow(item.title, first, last, onClick = { vm.pick(item) }, trailing = item.start?.let { { TrailingText(it.toLocalTime().toString().take(5)) } })
            }
        }
        is Panel.Info -> {
            SheetTitle(panel.title)
            Spacer(Modifier.height(8.dp))
            SegmentedList(panel.rows.take(MAX_ROWS)) { r, first, last ->
                ListRow(r.text, first, last, trailing = r.time?.let { { TrailingText(it) } })
            }
            ActionRow(Act(Texts.CLOSE, vm::dismiss))
        }
        is Panel.NoSlot -> {
            SheetTitle(Texts.NO_SLOT_TITLE)
            SheetText(panel.reason)
            if (panel.canExtend) ActionRow(Act(Texts.LOOK_FURTHER, vm::extendSearch, 3f, primary = true), Act(Texts.CLOSE, vm::dismiss, 2f))
            else ActionRow(Act(Texts.CLOSE, vm::dismiss))
        }
        is Panel.Notice -> {
            SheetTitle(panel.text)
            ActionRow(Act(Texts.OK, vm::dismiss))
        }
        is Panel.Missed -> {
            SheetTitle(Texts.MISSED_TITLE)
            Spacer(Modifier.height(8.dp))
            SegmentedList(panel.items.take(5)) { item, first, last -> ListRow(item.title, first, last, onClick = { vm.openMissedOne(item) }) }
        }
        is Panel.MissedOne -> {
            val item = panel.item
            SheetTitle(item.title)
            SheetText(Texts.MISSED_BODY)
            ActionRow(
                Act(Texts.NEW_TIME, { vm.resolveMissed(item, MissedAction.RESCHEDULE) }, 38f, primary = true),
                Act(Texts.LET_IT_GO, { vm.resolveMissed(item, MissedAction.SKIP) }, 34f),
                Act(Texts.KEEP, { vm.resolveMissed(item, MissedAction.LEAVE_PENDING) }, 28f),
            )
        }
        else -> {}
    }
}

@Composable
private fun Warning(text: String) {
    Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.errorContainer, contentColor = MaterialTheme.colorScheme.onErrorContainer, modifier = Modifier.fillMaxWidth()) {
        Text(text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp))
    }
}

// ---------------------------------------------------------------------- edit (modal sheets)

@Composable
private fun EditContent(vm: MainViewModel, occ: Occurrence) = SheetBody {
    SheetTitle(occ.item.title.ifBlank { Texts.UNTITLED })
    SheetText(occ.range.start.toLocalTime().toString().take(5))
    ActionRow(Act(Texts.DONE, { vm.editDone(occ.item) }, primary = true), Act(Texts.MOVE, { vm.editMove(occ.item) }))
    ActionButton(Texts.MORE_OPTIONS, false, { vm.openEditMore(occ) }, Modifier.fillMaxWidth())
}

@Composable
private fun EditMoreContent(vm: MainViewModel, occ: Occurrence) {
    val item = occ.item
    var repeat by remember { mutableStateOf(RepeatChoice.of(item)) }
    var remind by remember { mutableStateOf(RemindChoice.of(item)) }
    SheetBody {
        SheetTitle(item.title.ifBlank { Texts.UNTITLED })
        Spacer(Modifier.height(8.dp))
        SheetLabel(Texts.REPEAT)
        ConnectedGroup(RepeatChoice.entries, repeat, { repeat = it })
        Spacer(Modifier.height(8.dp))
        SheetLabel(Texts.REMIND_ME)
        ConnectedGroup(RemindChoice.entries, remind, { remind = it })
        Spacer(Modifier.height(16.dp))
        ActionButton(Texts.SAVE, true, { vm.saveDetails(item, repeat, remind) }, Modifier.fillMaxWidth())
        TextButton(onClick = { vm.editDelete(item) }, modifier = Modifier.align(Alignment.CenterHorizontally)) {
            Text(Texts.DELETE, color = MaterialTheme.colorScheme.error)
        }
    }
}

// ---------------------------------------------------------------------- typing

@Composable
private fun TypingBox(vm: MainViewModel) {
    var text by remember { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    TextField(
        value = text,
        onValueChange = { text = it },
        placeholder = { Text(Texts.TYPE_HINT) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
        keyboardActions = KeyboardActions(onSend = { vm.submit(text); text = "" }),
        shape = MaterialTheme.shapes.large,
        colors = TextFieldDefaults.colors(
            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest, unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
        ),
        modifier = Modifier.fillMaxWidth().focusRequester(focus),
    )
}
