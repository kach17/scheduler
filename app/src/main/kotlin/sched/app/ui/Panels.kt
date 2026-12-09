@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package sched.app.ui

import sched.core.Fmt
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.Dp
import sched.app.presentation.*
import sched.app.logic.ContinuousLayout
import sched.core.MissedAction
import sched.core.Occurrence
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime

/** Lists in a sheet scroll past three and a half rows; the half row shows there is more. */
private val LIST_MAX = Measure.Row * 3.5f

/**
 * Every panel is a bottom sheet. Edit and its more-options sheet are modal. The rest are not: they sit behind the
 * floating toolbar, because answering "yes" or "no" means holding the mic.
 */
/** [reserve] is how much of the bottom the toolbar takes: the sheets that sit behind it leave that much free. */
@Composable
fun PanelHost(vm: MainViewModel, panel: Panel, today: LocalDate, reserve: Dp, modifier: Modifier = Modifier) {
    // The form is a sheet without a dimming layer, so the item being edited stays visible and highlighted behind it.
    // Every sheet comes and goes the same way (Appear), and a sheet that changes content eases to its new height.
    AppearWith(panel.takeIf { it !is Panel.None && it !is Panel.EditMore }, modifier) { p ->
        when (p) {
            is Panel.Edit -> AppSheet(p.paneTitle, bottom = Space.L, ime = true) { EventForm(vm, today, p.occ, null) }
            is Panel.New -> AppSheet(p.paneTitle, bottom = Space.L, ime = true) { EventForm(vm, today, null, p.start) }
            else -> AppSheet(p.paneTitle, bottom = if (p is Panel.Typing) Space.L else reserve + Space.S, ime = p is Panel.Typing) {
                Swap(p, kind = { it::class }) { q -> SheetStack { CaptureContent(vm, q) } }
            }
        }
    }
    if (panel is Panel.EditMore) ModalSheet { EditMoreContent(vm, panel.occ) }
}

@Composable
private fun ColumnScope.CaptureContent(vm: MainViewModel, panel: Panel) {
    when (panel) {
        Panel.Typing -> TypingBox(vm)
        is Panel.Ask -> {
            ScreenTitle(Texts.question(panel.pending.slot))
        }
        is Panel.Propose -> {
            ScreenTitle(Texts.say(panel.proposal.summary))
            panel.proposal.notes.forEach { SheetText(Texts.say(it)) }
            panel.proposal.warnings.forEach { WarningBox(Texts.say(it)) }
            ActionRow(
                if (panel.proposal.destroys) Act(Texts.DELETE, vm::confirm, 3f, Tone.DangerStrong) else Act(Texts.CONFIRM, vm::confirm, 3f, Tone.Main),
                Act(Texts.NOT_NOW, vm::dismiss, 2f),
            )
        }
        is Panel.Choose -> {
            ScreenTitle(Texts.WHICH_ONE)
            ScrollingRows {
                AppGroup(panel.ambiguous.candidates) { item, slot ->
                    ListRow(item.title, slot, onClick = { vm.pick(item) }, trailing = item.start?.let { { TrailingText(Fmt.time(it)) } })
                }
            }
        }
        is Panel.Info -> {
            ScreenTitle(panel.title)
            ScrollingRows {
                AppGroup(panel.rows) { r, slot ->
                    ListRow(r.text, slot, value = r.time)
                }
            }
        }
        is Panel.NoSlot -> {
            ScreenTitle(Texts.NO_SLOT_TITLE)
            SheetText(panel.reason)
            if (panel.canExtend) ActionRow(Act(Texts.LOOK_FURTHER, vm::extendSearch, tone = Tone.Main))
        }
        is Panel.Missed -> {
            ScreenTitle(Texts.MISSED_TITLE)
            ScrollingRows { AppGroup(panel.items) { item, slot -> ListRow(item.title, slot, onClick = { vm.openMissedOne(item) }) } }
        }
        is Panel.MissedOne -> {
            val item = panel.item
            ScreenTitle(item.title)
            SheetText(Texts.MISSED_BODY)
            ActionRow(
                Act(Texts.NEW_TIME, { vm.resolveMissed(item, MissedAction.RESCHEDULE) }, 38f, tone = Tone.Main),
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


// ---------------------------------------------------------------------- modal sheets (EditMore, Import)

private enum class Picker { DATE, TIME }

/**
 * One form for changing an item and for adding one. Title, then Date and Time rows that open the phone's own pickers.
 * Nothing is saved until the button: it says Mark done while nothing is changed and Save once something is. Close sits on the left in every state.
 */
@Composable
private fun EventForm(vm: MainViewModel, today: LocalDate, occ: Occurrence?, newStart: LocalDateTime?) {
    val first = remember(occ, newStart) { if (occ != null) vm.draftFor(occ) else vm.draftAt(newStart!!) }
    var draft by remember(first) { mutableStateOf(vm.takeRestored() ?: vm.heldDraft() ?: first) }
    var picker by rememberSaveable { mutableStateOf<Picker?>(null) }
    val item = occ?.item
    val repeating = item?.recurrence != null          // a repeating item keeps its first day: only the time of day can change here
    val dateChanged = draft.date != first.date
    val timeChanged = draft.start != first.start || draft.end != first.end
    val changed = draft != first
    // The host is told what the form holds, so closing it any way but a button can offer to bring the changes back.
    LaunchedEffect(draft) { vm.formChanged(if (draft != first) draft else null) }
    fun submit() { if (item != null) vm.saveEdit(item, draft) else if (draft.canSave) vm.addNew(draft) }

    val rows: List<Picker?> = buildList { if (!repeating) add(Picker.DATE); add(Picker.TIME); if (item != null) add(null) }
    // The title and the rows under it are one group: one container colour, small gaps, corners by position.
    AppGroup(rows.size + 1) { i, slot ->
        if (i == 0) AppTextField(
            value = draft.title, onValueChange = { draft = draft.withTitle(it) }, field = Field.Grouped, label = Texts.TITLE_FIELD,
            onImeAction = ::submit, autoFocus = occ == null, shape = groupShape(slot), modifier = Modifier.fillMaxWidth(),
        ) else when (rows[i - 1]) {
            Picker.DATE -> ListRow(Texts.DATE_ROW, slot, onClick = { picker = Picker.DATE },
                trailing = { RowTrailing(ContinuousLayout.title(draft.date, today), dateChanged) })
            Picker.TIME -> ListRow(Texts.TIME_ROW, slot, onClick = { picker = Picker.TIME },
                trailing = { RowTrailing(draft.timeText, timeChanged) })
            null -> ListRow(Texts.MORE_OPTIONS, slot, onClick = { vm.openEditMore(occ!!) },
                trailing = { RowTrailing() })
        }
    }
    when {
        item == null -> ActionRow(Act(Texts.CANCEL, vm::cancelForm, 2f), Act(Texts.ADD, ::submit, 3f, tone = Tone.Main, enabled = draft.canSave))
        changed -> ActionRow(Act(Texts.CANCEL, vm::cancelForm, 2f), Act(Texts.SAVE, ::submit, 3f, tone = Tone.Main))
        else -> ActionRow(Act(Texts.MARK_DONE, { vm.editDone(item) }, tone = Tone.Main))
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
    ScreenTitle(item.title.ifBlank { Texts.UNTITLED })
    Sections(gap = Space.L) {
        Section(Texts.REPEAT) { ConnectedGroup(RepeatChoice.entries, repeat, { repeat = it }) }
        Section(Texts.REMIND_ME) { ConnectedGroup(RemindChoice.entries, remind, { remind = it }) }
    }
    ActionRow(
        Act(Texts.DELETE, { vm.editDelete(item) }, weight = 2f, tone = Tone.Danger),
        Act(Texts.SAVE, { vm.saveDetails(item, repeat, remind) }, weight = 3f, tone = Tone.Main),
    )
}

@Composable
fun ImportSheet(preview: ImportPreview, onConfirm: () -> Unit) {
    val back = LocalBack.current
    ModalSheet {
        ScreenTitle(Texts.IMPORT_TITLE)
        SheetText(preview.fileName)
        ListRow(Texts.newEvents(preview.fresh.size), Slot.Alone, supporting = if (preview.duplicates > 0) Texts.alreadyHere(preview.duplicates) else null)
        if (preview.fresh.isNotEmpty()) ActionRow(Act(Texts.CANCEL, back, 2f), Act(Texts.addCount(preview.fresh.size), onConfirm, 3f, tone = Tone.Main))
    }
}

// ---------------------------------------------------------------------- typing

@Composable
private fun TypingBox(vm: MainViewModel) {
    var text by rememberSaveable { mutableStateOf("") }
    fun send() { if (text.isNotBlank()) { vm.submit(text); text = "" } }
    AppTextField(
        value = text, onValueChange = { text = it }, placeholder = Texts.TYPE_HINT, ime = ImeAction.Send, onImeAction = ::send, autoFocus = true,
        trailing = { AppTonalIconButton(onClick = { send() }, label = Texts.SEND, enabled = text.isNotBlank()) { ArrowUpGlyph() } },
        modifier = Modifier.fillMaxWidth(),
    )
}
