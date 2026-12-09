@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package sched.app.ui

import sched.core.Fmt
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import sched.app.presentation.*
import sched.app.logic.ContinuousLayout
import sched.core.Kind
import sched.core.MissedAction
import sched.core.Occurrence
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime

/** Height of the floating toolbar zone that capture sheets leave free at the bottom. */
private val TOOLBAR_ZONE = 112.dp
/** Lists in a sheet scroll past three and a half rows; the half row shows there is more. */
private val LIST_MAX = 204.dp
private const val DRAG_CLOSE_PX = 48f

/**
 * Every panel is a bottom sheet. Edit and its more-options sheet are modal. The rest are not: they sit behind the
 * floating toolbar, because answering "yes" or "no" means holding the mic.
 */
@Composable
fun PanelHost(vm: MainViewModel, panel: Panel, today: LocalDate, onFix: (SetupFix) -> Unit, modifier: Modifier = Modifier) {
    when (panel) {
        Panel.None -> {}
        // The form is a sheet without a dimming layer, so the item being edited stays visible and highlighted behind it.
        is Panel.Edit -> CaptureSheet(modifier, 16.dp, true, vm::dismiss) { EventForm(vm, today, panel.occ, null) }
        is Panel.New -> CaptureSheet(modifier, 16.dp, true, vm::dismiss) { EventForm(vm, today, null, panel.start) }
        is Panel.EditMore -> ModalSheet(onDismiss = vm::dismiss) { EditMoreContent(vm, panel.occ) }
        else -> CaptureSheet(modifier, if (panel is Panel.Typing) 16.dp else TOOLBAR_ZONE, panel is Panel.Typing, vm::dismiss) { CaptureContent(vm, panel, onFix) }
    }
}

@Composable
private fun CaptureSheet(modifier: Modifier, bottom: Dp, ime: Boolean, onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Surface(
        modifier.fillMaxWidth().then(if (ime) Modifier.imePadding() else Modifier),
        shape = sheetTopShape(),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shadowElevation = 6.dp,
    ) {
        Column {
            // The handle works like the modal sheets': drag it down to close.
            Box(
                Modifier.fillMaxWidth().pointerInput(Unit) {
                    var dragged = 0f
                    detectVerticalDragGestures(onDragStart = { dragged = 0f }, onDragEnd = { if (dragged > DRAG_CLOSE_PX) onDismiss() }, onVerticalDrag = { _, dy -> dragged += dy })
                },
                contentAlignment = Alignment.Center,
            ) { BottomSheetDefaults.DragHandle(Modifier.semantics { contentDescription = Texts.CLOSE; onClick(Texts.CLOSE) { onDismiss(); true } }) }
            SheetBody(bottom = bottom, content = content)
        }
    }
}

@Composable
private fun ColumnScope.CaptureContent(vm: MainViewModel, panel: Panel, onFix: (SetupFix) -> Unit) {
    when (panel) {
        Panel.Typing -> TypingBox(vm)
        is Panel.Ask -> {
            SheetTitle(panel.pending.question)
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
            ScrollingRows {
                SegmentedList(panel.ambiguous.candidates) { item, first, last ->
                    ListRow(item.title, first, last, onClick = { vm.pick(item) }, trailing = item.start?.let { { TrailingText(Fmt.time(it)) } })
                }
            }
        }
        is Panel.Info -> {
            SheetTitle(panel.title)
            Spacer(Modifier.height(8.dp))
            ScrollingRows {
                SegmentedList(panel.rows) { r, first, last ->
                    ListRow(r.text, first, last, trailing = r.time?.let { { TrailingText(it) } })
                }
            }
            ActionRow(Act(Texts.CLOSE, vm::dismiss))
        }
        is Panel.NoSlot -> {
            SheetTitle(Texts.NO_SLOT_TITLE)
            SheetText(panel.reason)
            if (panel.canExtend) ActionRow(Act(Texts.LOOK_FURTHER, vm::extendSearch, 3f, primary = true), Act(Texts.CLOSE, vm::dismiss, 2f))
            else ActionRow(Act(Texts.CLOSE, vm::dismiss))
        }
        is Panel.Missed -> {
            SheetTitle(Texts.MISSED_TITLE)
            Spacer(Modifier.height(8.dp))
            ScrollingRows { SegmentedList(panel.items) { item, first, last -> ListRow(item.title, first, last, onClick = { vm.openMissedOne(item) }) } }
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
private fun ScrollingRows(content: @Composable () -> Unit) =
    Box(Modifier.heightIn(max = LIST_MAX).verticalScroll(rememberScrollState())) { content() }

@Composable
private fun Warning(text: String) {
    Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.errorContainer, contentColor = MaterialTheme.colorScheme.onErrorContainer, modifier = Modifier.fillMaxWidth()) {
        Text(text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp))
    }
}

// ---------------------------------------------------------------------- modal sheets (EditMore, Import)

private enum class Picker { DATE, TIME }

/**
 * One form for changing an item and for adding one. Title, then Date and Time rows that open the phone's own pickers.
 * Nothing is saved until the button: it says Mark done while nothing is changed and Save once something is. Close sits on the left in every state.
 */
@Composable
private fun EventForm(vm: MainViewModel, today: LocalDate, occ: Occurrence?, newStart: LocalDateTime?) {
    val first = remember(occ, newStart) { if (occ != null) vm.draftFor(occ) else vm.draftAt(newStart!!) }
    var draft by remember(first) { mutableStateOf(first) }
    var picker by remember { mutableStateOf<Picker?>(null) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(first) { if (occ == null) focus.requestFocus() }
    val item = occ?.item
    val repeating = item?.recurrence != null          // a repeating item keeps its first day: only the time of day can change here
    val dateChanged = draft.date != first.date
    val timeChanged = draft.start != first.start || draft.end != first.end
    val changed = draft != first
    fun submit() { if (item != null) vm.saveEdit(item, draft) else if (draft.canSave) vm.addNew(draft) }

    OutlinedTextField(
        value = draft.title, onValueChange = { draft = draft.withTitle(it) },
        label = { Text(Texts.TITLE_FIELD) }, singleLine = true, shape = MaterialTheme.shapes.large,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done), keyboardActions = KeyboardActions(onDone = { submit() }),
        modifier = Modifier.fillMaxWidth().focusRequester(focus),
    )
    val rows: List<Picker?> = buildList { if (!repeating) add(Picker.DATE); add(Picker.TIME); if (item != null) add(null) }
    SegmentedList(rows) { row, isFirst, isLast ->
        when (row) {
            Picker.DATE -> ListRow(Texts.DATE_ROW, isFirst, isLast, onClick = { picker = Picker.DATE },
                trailing = { Row(verticalAlignment = Alignment.CenterVertically) { TrailingText(ContinuousLayout.title(draft.date, today), dateChanged); Spacer(Modifier.width(8.dp)); ChevronGlyph(MaterialTheme.colorScheme.onSurfaceVariant) } })
            Picker.TIME -> ListRow(Texts.TIME_ROW, isFirst, isLast, onClick = { picker = Picker.TIME },
                trailing = { Row(verticalAlignment = Alignment.CenterVertically) { TrailingText(draft.timeText, timeChanged); Spacer(Modifier.width(8.dp)); ChevronGlyph(MaterialTheme.colorScheme.onSurfaceVariant) } })
            null -> ListRow(Texts.MORE_OPTIONS, isFirst, isLast, onClick = { vm.openEditMore(occ!!) },
                trailing = { ChevronGlyph(MaterialTheme.colorScheme.onSurfaceVariant) })
        }
    }
    when {
        item == null -> ActionRow(Act(Texts.CANCEL, vm::dismiss, 2f), Act(Texts.ADD, ::submit, 3f, primary = true, enabled = draft.canSave))
        changed -> ActionRow(Act(Texts.CANCEL, vm::dismiss, 2f), Act(Texts.SAVE, ::submit, 3f, primary = true))
        else -> ActionRow(Act(Texts.CLOSE, vm::dismiss, 2f), Act(Texts.MARK_DONE, { vm.editDone(item) }, 3f, primary = true))
    }

    when (picker) {
        Picker.DATE -> DatePickDialog(draft.date, onPick = { draft = draft.withDate(it); picker = null }, onDismiss = { picker = null })
        Picker.TIME -> TimeStepsDialog(
            titles = if (draft.end == null) listOf(Texts.START_TIME) else listOf(Texts.START_TIME, Texts.END_TIME),
            initial = { step, picked -> if (step == 0) draft.start else picked[0].plus(draft.length ?: Duration.ZERO) },
            onDone = { t -> draft = draft.withTimes(t[0], t.getOrNull(1)); picker = null },
            onDismiss = { picker = null },
        )
        null -> {}
    }
}

@Composable
private fun EditMoreContent(vm: MainViewModel, occ: Occurrence) {
    val item = occ.item
    var repeat by remember { mutableStateOf(RepeatChoice.of(item)) }
    var remind by remember { mutableStateOf(RemindChoice.of(item)) }
    SheetTitle(item.title.ifBlank { Texts.UNTITLED })
    Spacer(Modifier.height(8.dp))
    SheetLabel(Texts.REPEAT)
    ConnectedGroup(RepeatChoice.entries, repeat, { repeat = it })
    Spacer(Modifier.height(8.dp))
    SheetLabel(Texts.REMIND_ME)
    ConnectedGroup(RemindChoice.entries, remind, { remind = it })
    ActionRow(
        Act(Texts.DELETE, { vm.editDelete(item) }, weight = 2f, destructive = true),
        Act(Texts.SAVE, { vm.saveDetails(item, repeat, remind) }, weight = 3f, primary = true),
    )
}

@Composable
fun ImportSheet(preview: ImportPreview, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    ModalSheet(onDismiss = onDismiss) {
        SheetTitle(Texts.IMPORT_TITLE)
        SheetText(preview.fileName)
        Spacer(Modifier.height(8.dp))
        ListRow(Texts.newEvents(preview.fresh.size), first = true, last = true, supporting = if (preview.duplicates > 0) Texts.alreadyHere(preview.duplicates) else null)
        if (preview.fresh.isNotEmpty()) ActionRow(Act(Texts.CANCEL, onDismiss, 2f), Act(Texts.addCount(preview.fresh.size), onConfirm, 3f, primary = true))
        else ActionRow(Act(Texts.CANCEL, onDismiss))
    }
}

// ---------------------------------------------------------------------- typing

@Composable
private fun TypingBox(vm: MainViewModel) {
    var text by remember { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    fun send() { if (text.isNotBlank()) { vm.submit(text); text = "" } }
    TextField(
        value = text,
        onValueChange = { text = it },
        placeholder = { Text(Texts.TYPE_HINT) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
        keyboardActions = KeyboardActions(onSend = { send() }),
        shape = MaterialTheme.shapes.large,
        trailingIcon = {
            AppTonalIconButton(onClick = { send() }, enabled = text.isNotBlank(), modifier = Modifier.semantics { contentDescription = Texts.SEND }) {
                ArrowUpGlyph(MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = if (text.isNotBlank()) 1f else 0.38f))
            }
        },
        colors = TextFieldDefaults.colors(
            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest, unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
        ),
        modifier = Modifier.fillMaxWidth().focusRequester(focus),
    )
}
