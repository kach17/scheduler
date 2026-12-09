package sched.app.ui

import android.app.Application
import android.content.ContentResolver
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import sched.app.SchedApp
import sched.app.platform.Speaker
import sched.app.platform.SpeechListener
import sched.app.presentation.*
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import sched.core.*
import java.time.LocalTime

/**
 * Thin on purpose. It owns threads, the hold gesture and the screen state; every decision is made by
 * [Assistant], [SettingsModel], [CalendarImport] and [OutcomePresenter], which have no Android in them.
 */
class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val graph = (app as SchedApp).graph
    private val assistant = graph.assistant
    private val settingsModel = graph.settingsModel
    private val calendarImport = graph.calendarImport
    private val speech: SpeechInput = SpeechListener(app)
    private val speaker: SpeechOutput = Speaker(app)
    private val hold = HoldToTalk()
    private val form = FormGuard()

    private val _state = MutableStateFlow(UiState.at(graph.clock.now()))
    val state: StateFlow<UiState> = _state
    private val _settings = MutableStateFlow(settingsModel.ui())
    val settings: StateFlow<SettingsUi> = _settings
    private val _import = MutableStateFlow<ImportPreview?>(null)
    val importPreview: StateFlow<ImportPreview?> = _import

    val setup: SetupCheck get() = graph.setup
    val voiceAvailable: Boolean get() = speech.available()
    val sleepWindow: Pair<LocalTime, LocalTime> get() = settingsModel.sleepWindow()

    // ------------------------------------------------------------------ timeline

    fun refresh() {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val now = graph.clock.now()
                // Looking at today stays looking at today when midnight passes; any other day stays put.
                val before = _state.value
                val anchor = if (before.anchor == before.now.toLocalDate()) now.toLocalDate() else before.anchor
                val snap = assistant.snapshot(anchor)
                val voice = graph.setup.voice()
                val reminders = graph.setup.reminders()
                _state.update {
                    it.copy(now = now, anchor = anchor, entries = snap.entries, waiting = snap.waiting,
                        loaded = true, voiceReady = voice.ok, needsSetup = !voice.ok || !reminders.ok)
                }
            } catch (e: CancellationException) { throw e } catch (e: Exception) { /* keep showing what is there */ }
        }
    }

    /** Show the timeline from this day. Today is just one of the days. */
    fun showFrom(day: LocalDate) { _state.update { it.copy(anchor = day) }; refresh() }
    /** How long until the clock's next whole minute: the timeline redraws then. */
    fun untilNextMinuteMs(): Long { val n = graph.clock.now(); return 60_000L - (n.second * 1000L + n.nano / 1_000_000) }

    fun showToday() = showFrom(graph.clock.now().toLocalDate())
    /** The dots under the month. A month that cannot be read simply shows none. */
    suspend fun monthLoad(month: YearMonth): Map<LocalDate, Int> = withContext(Dispatchers.IO) {
        try { assistant.monthLoad(month) } catch (e: CancellationException) { throw e } catch (e: Exception) { emptyMap() }
    }

    // ------------------------------------------------------------------ voice: hold, speak, let go

    /** The mic cannot be used: says why, with the one step that fixes it. Also what the widget asks for when it has no permission. */
    fun voiceProblem() {
        val v = graph.setup.voice()
        if (!v.ok) showNotice(v.problem ?: Texts.VOICE_UNAVAILABLE, v.fix)
    }

    /** A screen reader's plain activation of the mic: it cannot hold, so it is told how. */
    fun holdHint() = showNotice(Texts.HOLD_HINT)

    fun holdStart() {
        speaker.stop()
        if (!speech.available()) { showNotice(Texts.VOICE_UNAVAILABLE, graph.setup.voice().fix); return }
        hold.press()
        _state.update { it.copy(listening = true, heard = "") }
        speech.start { ev ->
            when (ev) {
                SpeechEvent.Started -> {}
                is SpeechEvent.Partial -> _state.update { it.copy(heard = ev.text) }
                is SpeechEvent.Final -> { _state.update { it.copy(listening = false, heard = "") }; submit(ev.text, viaVoice = true) }
                SpeechEvent.NoSpeech -> _state.update { it.copy(listening = false, heard = "") }
                SpeechEvent.Failed -> { hold.cancel(); _state.update { it.copy(listening = false, heard = "") }; showNotice(Texts.VOICE_FAILED) }
            }
        }
    }

    /** Returns what the release meant, so the screen can confirm a real send and stay quiet for a tap. */
    fun holdEnd(): HoldToTalk.Release {
        val release = hold.release()
        when (release) {
            HoldToTalk.Release.NOT_HELD -> {}
            HoldToTalk.Release.TOO_SHORT -> { speech.stop(); _state.update { it.copy(listening = false, heard = "") }; showNotice(Texts.HOLD_HINT) }
            HoldToTalk.Release.SEND -> speech.finish()
        }
        return release
    }

    /** The finger slid away: stop listening and throw the words away. */
    fun holdCancel() { hold.cancel(); speech.stop(); _state.update { it.copy(listening = false, heard = "") } }

    // ------------------------------------------------------------------ commands

    fun openTyping() = setPanel(Panel.Typing)
    fun submit(text: String, viaVoice: Boolean = false) { val ctx = _state.value.panel; run(viaVoice) { assistant.submit(text, ctx) } }
    fun confirm() { (_state.value.panel as? Panel.Propose)?.let { p -> run { assistant.confirm(p.proposal) } } }
    fun pick(item: Item) { (_state.value.panel as? Panel.Choose)?.let { c -> run { assistant.pick(c.ambiguous, item) } } }
    fun extendSearch() = run { assistant.extendSearch() }

    // ------------------------------------------------------------------ where the app is, and Back

    fun openSettings() = _state.update { it.copy(screen = Screen.Settings) }
    fun openMonth() = _state.update { it.copy(monthOpen = true) }
    fun closeMonth() = _state.update { it.copy(monthOpen = false) }

    /** True while something is open that Back should close. */
    fun canGoBack(importing: Boolean): Boolean = Back.top(_state.value, importing) != null

    /** The one Back: closes whatever is on top. */
    fun back() {
        when (Back.top(_state.value, _import.value != null)) {
            Layer.Import -> cancelImport()
            Layer.Month -> closeMonth()
            Layer.Panel -> dismiss()
            Layer.Settings -> _state.update { it.copy(screen = Screen.Now) }
            null -> {}
        }
    }

    /** Closing any way but a button: a form with changes is thrown away, and the message offers it back. */
    fun dismiss() {
        form.leaving(_state.value.panel, Panel.None)?.let(::showFeedback)
        assistant.forget(); speech.stop(); speaker.stop(); hold.cancel()
        _state.update { it.copy(panel = Panel.None, listening = false, heard = "") }
    }

    /** The form's own Cancel button: the person chose to throw the changes away, so no message. */
    fun cancelForm() { form.settled(); dismiss() }

    /** The form tells what it holds as it changes (null = nothing changed), and asks once what to start with. */
    fun formChanged(draft: EventDraft?) = form.changed(draft)
    fun takeRestored(): EventDraft? = form.takeRestored()
    fun heldDraft(): EventDraft? = form.held()

    fun restore(action: FeedbackAction.Restore) {
        val panel = form.restore(action)
        dismissFeedback()
        _state.update { it.copy(panel = panel) }
    }

    fun undo() {
        val u = (_state.value.feedback?.action as? FeedbackAction.Undo)?.applied ?: return
        _state.update { it.copy(feedback = null) }
        background({ assistant.undo(u) }) { refresh() }
    }

    // ------------------------------------------------------------------ edit and "still on your list"

    fun openEdit(occ: Occurrence) = setPanel(Panel.Edit(occ))
    fun openEditMore(occ: Occurrence) = setPanel(Panel.EditMore(occ))
    fun editDone(item: Item) = run { assistant.markDone(item) }
    fun editDelete(item: Item) = run { assistant.delete(item) }
    fun openNew(start: LocalDateTime) = setPanel(Panel.New(start))

    /** The widget was tapped on an item: show today's window and open that item's form. */
    fun openFromWidget(id: Long, start: LocalDateTime) {
        showToday()
        background({ assistant.occurrenceAt(id, start) }) { it?.let(::openEdit) }
    }
    fun draftFor(occ: Occurrence) = assistant.draftFor(occ)
    fun draftAt(start: LocalDateTime) = assistant.draftAt(start)
    fun saveEdit(item: Item, draft: EventDraft) = run { assistant.saveEdit(item, draft) }
    fun addNew(draft: EventDraft) = run { assistant.addManual(draft) }
    fun saveDetails(item: Item, repeat: RepeatChoice, remind: RemindChoice) = run { assistant.saveDetails(item, repeat, remind) }

    fun openMissed() = background({ assistant.missedPanel() }, then = ::setPanel)
    fun openMissedOne(item: Item) = setPanel(Panel.MissedOne(item))
    fun resolveMissed(item: Item, action: MissedAction) = run { assistant.resolveMissed(item, action) }

    // ------------------------------------------------------------------ settings and calendar file import

    private fun change(edit: SettingsModel.() -> Unit) { settingsModel.edit(); _settings.value = settingsModel.ui() }
    fun setSleep(from: LocalTime, to: LocalTime) { change { setSleep(from, to) }; refresh() }
    fun setGap(g: GapChoice) = change { setGap(g) }
    fun setSpeakReplies(on: Boolean) = change { setSpeakReplies(on) }
    fun setTheme(t: ThemeChoice) = change { setTheme(t) }

    /** Reads the chosen .ics file (Android's part) and asks [CalendarImport] what is new. Nothing is added until confirmed. */
    fun previewImport(resolver: ContentResolver, uri: Uri) = background({
        val name = resolver.query(uri, null, null, null, null)?.use { c ->
            val i = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (i >= 0 && c.moveToFirst()) c.getString(i) else null
        } ?: "Calendar file"
        val text = resolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() } ?: error("empty")
        calendarImport.preview(name, text)
    }, fail = Texts.FILE_UNREADABLE) { _import.value = it }

    fun cancelImport() { _import.value = null }

    fun confirmImport() {
        val p = _import.value ?: return
        _import.value = null
        background({ calendarImport.add(p) }) { applied -> if (applied != null) { showFeedback(Feedback.undoable(applied)); refresh() } }
    }

    // ------------------------------------------------------------------ plumbing

    private fun setPanel(p: Panel) {
        form.leaving(_state.value.panel, p)?.let(::showFeedback)
        _state.update { it.copy(panel = p) }
    }
    private fun showNotice(text: String, fix: SetupFix? = null) = showFeedback(Feedback.fix(text, fix))

    /** One message at a time; it leaves on its own, unless a newer one has replaced it by then. */
    private fun showFeedback(f: Feedback) {
        _state.update { it.copy(feedback = f) }
        viewModelScope.launch { delay(f.lastsMs); _state.update { s -> if (s.feedback === f) s.copy(feedback = null) else s } }
    }

    fun dismissFeedback() = _state.update { it.copy(feedback = null) }

    /**
     * The one way off the main thread. [block] runs on the IO thread and [then] gets its result on the main one. A failure never
     * crashes: it becomes the [fail] message, so every action of the app fails the same way.
     */
    private fun <T> background(block: () -> T, fail: String = Texts.WENT_WRONG, then: (T) -> Unit = {}) {
        viewModelScope.launch {
            val result = try { withContext(Dispatchers.IO) { block() } }
                catch (e: CancellationException) { throw e }
                catch (e: Exception) { showNotice(fail); return@launch }
            then(result)
        }
    }

    /** Runs one assistant action, shows the result, speaks it only if it came from voice. */
    private fun run(viaVoice: Boolean = false, block: () -> Presentation?) =
        background(block) { p -> if (p != null) { apply(p, viaVoice); refresh() } }

    private fun apply(p: Presentation, viaVoice: Boolean) {
        form.settled()
        _state.update { it.copy(panel = p.panel, listening = false, heard = "") }
        p.feedback?.let(::showFeedback)
        // Spoken replies only after spoken commands, and only if not muted. No offline voice = stay silent; the sheet shows it all.
        if (viaVoice && settingsModel.speakReplies) p.say?.let { speaker.speak(it) }
    }

    override fun onCleared() { speech.stop(); speaker.shutdown() }

}
