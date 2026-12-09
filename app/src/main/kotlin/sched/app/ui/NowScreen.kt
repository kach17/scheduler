@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package sched.app.ui

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import sched.app.logic.ContinuousLayout
import sched.app.logic.PlacedBlock
import sched.app.logic.StatusLine
import sched.app.presentation.Assistant
import sched.app.presentation.FeedbackAction
import sched.app.presentation.HoldToTalk
import sched.app.presentation.Panel
import sched.app.presentation.Texts
import sched.core.Item
import sched.core.Kind
import sched.core.Occurrence
import sched.core.TimeRange
import java.time.format.DateTimeFormatter
import java.util.Locale

/** How far above the focused block the timeline scrolls it, so it clears the bar and the sheet's top edge. */
private val FOCUS_LEAD = 96.dp
private val dateFmt = DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.getDefault())

@Composable
fun NowScreen(vm: MainViewModel) {
    val actions = LocalActions.current
    val s by vm.state.collectAsState()
    val cs = MaterialTheme.colorScheme
    val scroll = rememberScrollState()
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val haptics = rememberHaptics()

    // Keep the clock honest: refresh at the start of every minute.
    LaunchedEffect(Unit) {
        while (true) {
            vm.refresh()
            delay(60_000L - System.currentTimeMillis() % 60_000L)
        }
    }

    val (wake, sleep) = vm.sleepWindow
    val layout = remember(s.now.withSecond(0).withNano(0), s.entries, wake, sleep, s.anchor) {
        ContinuousLayout.build(s.now, s.entries, Assistant.HORIZON_DAYS, wake, sleep, s.anchor)
    }
    val visibleDay by remember(layout) { derivedStateOf { ContinuousLayout.dayAt(layout, scroll.value / density.density) } }
    val today = s.now.toLocalDate()
    val title = dateFmt.format(visibleDay.date)
    val caption = if (visibleDay.date == today) Texts.caption(StatusLine.of(s.now, s.entries.filter { it.range.start.toLocalDate() == today }))
                  else if (visibleDay.date == today.plusDays(1)) Texts.TOMORROW else ""
    val away by remember { derivedStateOf { scroll.value > with(density) { AWAY_AFTER.toPx() } } }
    val onToday = s.anchor == today
    /** The same chip serves both ways back: up to the top of the day, and back to today. */
    fun backToNow() { vm.showToday(); scope.launch { scroll.animateScrollTo(0) } }
    // The item being edited (or the slot being filled) stays highlighted behind the form, and is scrolled into view above it.
    val selected = (s.panel as? Panel.Edit)?.occ ?: (s.panel as? Panel.EditMore)?.occ
    val ghost = (s.panel as? Panel.New)?.let { p ->
        ContinuousLayout.topOf(layout, p.start)?.let { top ->
            val end = p.start.plus(vm.draftAt(p.start).length ?: java.time.Duration.ZERO)
            val item = Item(kind = Kind.APPOINTMENT, title = Texts.NEW_EVENT, start = p.start, end = end)
            PlacedBlock(Occurrence(item, TimeRange(p.start, end), p.start.toLocalDate(), false), top, ContinuousLayout.MIN_BLOCK_DP, 0)
        }
    }
    val focusTop = ghost?.topDp ?: selected?.let { sel -> layout.blocks.firstOrNull { it.occ.item.id == sel.item.id && it.occ.range.start == sel.range.start }?.topDp }
    LaunchedEffect(focusTop) { focusTop?.let { scroll.animateScrollTo((it * density.density - with(density) { FOCUS_LEAD.toPx() }).toInt().coerceAtLeast(0)) } }
    // The veil's value is only read while drawing, so the fade never recomposes the timeline; the blurred copy exists only while it shows.
    val veil = settleFloat(if (s.listening) 1f else 0f)
    val veilOn by remember { derivedStateOf { veil.value > 0.01f } }
    var load by remember { mutableStateOf<Map<java.time.LocalDate, Int>>(emptyMap()) }

    var toolbarPx by remember { mutableIntStateOf(0) }
    val reserve = with(density) { toolbarPx.toDp() }     // what the toolbar takes at the bottom: sheets behind it leave that much free

    AppScreen {
        Column(Modifier.fillMaxSize()) {
            TopBar(title, caption, s.waiting, s.needsSetup, onWaiting = vm::openMissed, onSettings = vm::openSettings,
                onTitle = vm::openMonth, onSwipe = { by -> vm.showFrom(s.anchor.plusDays(by.toLong())); scope.launch { scroll.scrollTo(0) } })

            // Everything under the bar is one area, so the month, the veil and the timeline always start where the bar ends.
            Box(Modifier.weight(1f).fillMaxWidth()) {
                // The timeline. While the mic is held, a blurred copy fades in from the bottom up (no hard edge).
                Box(Modifier.fillMaxSize().inert(s.monthOpen).veilFade({ veil.value }, inverse = true)) {
                    Timeline(layout, s.now, scroll, onTap = vm::openEdit, selected = selected, ghost = ghost, onEmptyTap = vm::openNew,
                        hint = if (s.loaded && s.entries.isEmpty() && s.panel is Panel.None) Texts.EMPTY_HINT else null)
                }
                if (veilOn || s.listening) {
                    Box(Modifier.fillMaxSize().veilFade({ veil.value }, inverse = false)) {
                        Timeline(layout, s.now, scroll, onTap = {}, modifier = Modifier.blur(Measure.Blur))
                    }
                    Box(Modifier.fillMaxSize().drawBehind {
                        drawRect(Brush.verticalGradient(0.25f to Color.Transparent, 0.78f to cs.primaryContainer.tint(Emphasis.ListeningVeil * veil.value)))
                    })
                    Column(Modifier.align(Alignment.BottomStart).graphicsLayer { alpha = veil.value }.padding(start = Space.Xl, end = Space.Xl, bottom = reserve + Space.L)) {
                        Caption(Texts.RELEASE_TO_SEND)
                        Spacer(Modifier.height(Space.S))
                        Text(s.heard.ifBlank { Texts.HEARING }, color = cs.onPrimaryContainer, style = MaterialTheme.typography.headlineMedium)
                    }
                }
                Appear(s.monthOpen, slide = false) {
                    MonthOverlay(
                        shown = s.anchor, today = today, counts = load,
                        onMonth = { m -> scope.launch { load = vm.monthLoad(m) } },
                        onPick = { d -> vm.closeMonth(); vm.showFrom(d); scope.launch { scroll.scrollTo(0) } },
                    )
                }
            }
        }

        if (!s.listening) PanelHost(vm, s.panel, today, reserve, Modifier.align(Alignment.BottomCenter))

        // The bottom stack: what floats above the toolbar, then the toolbar. Each part takes its own room when it shows and gives it
        // back when it goes, so nothing has to know another's height. The message and the chip never show together.
        Column(Modifier.align(Alignment.BottomCenter).padding(horizontal = Space.L), horizontalAlignment = Alignment.CenterHorizontally) {
            AppearWith(s.feedback, Modifier.fillMaxWidth()) { f ->
                Box(Modifier.padding(bottom = Space.S)) {
                    FeedbackPill(
                        f,
                        onAction = {
                            when (val a = f.action) {
                                is FeedbackAction.Undo -> vm.undo()
                                is FeedbackAction.Fix -> { vm.dismissFeedback(); actions.fix(a.fix) }
                                is FeedbackAction.Restore -> vm.restore(a)
                                null -> {}
                            }
                        },
                    )
                }
            }
            Appear((away || !onToday) && !s.listening && s.feedback == null) {
                Box(Modifier.padding(bottom = Space.S)) {
                    FloatingChip(onClick = ::backToNow) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (onToday) { ArrowUpGlyph(); Spacer(Modifier.width(Space.S)) }   // up = back to the top of today; another day has no direction
                            Text(Texts.backChip(onToday))
                        }
                    }
                }
            }
            // The only permanent controls: Type and the mic, in one floating toolbar. Hold the mic, speak, let go.
            Appear(!s.panel.hidesToolbar) {
                Box(Modifier.reportHeight { toolbarPx = it }.padding(bottom = Space.Xl)) {
                    FloatingBar(
                        fab = {
                            FloatingBarButton(
                                Texts.TALK, vm::holdHint,
                                Modifier.dimmed(if (s.voiceReady) Dim.None else Dim.Off).holdToTalk(
                                    onDown = { if (actions.micGranted()) { haptics.holdStarted(); vm.holdStart() } else actions.requestMic() },
                                    onUp = { if (vm.holdEnd() == HoldToTalk.Release.SEND) haptics.sent() },
                                    onCancel = { haptics.cancelled(); vm.holdCancel() },
                                ),
                            ) {
                                if (s.listening) LoadingIndicator(modifier = Modifier.size(Measure.Indicator), color = cs.onPrimary) else MicGlyph()
                            }
                        },
                    ) {
                        AppIconButton(onClick = vm::openTyping, label = Texts.TYPE, enabled = !s.listening) { KeyboardGlyph() }
                    }
                }
            }
        }
    }
}

@Composable
private fun TopBar(title: String, caption: String, waiting: Int, needsSetup: Boolean, onWaiting: () -> Unit, onSettings: () -> Unit, onTitle: () -> Unit, onSwipe: (Int) -> Unit) {
    val cs = MaterialTheme.colorScheme
    Column {
        AppTopBar(
            title = { Text(title, style = MaterialTheme.typography.headlineSmallEmphasized, maxLines = 1, modifier = Modifier.asHeading().tappable(onTitle, label = Texts.CHOOSE_DATE).swipeDays(onSwipe)) },
            subtitle = caption.takeIf { it.isNotEmpty() }?.let { c -> { Text(c, style = MaterialTheme.typography.titleSmallEmphasized, color = cs.primary, maxLines = 1) } },
            actions = {
                Badged(needsSetup) {
                    AppTonalIconButton(onClick = onSettings, label = if (needsSetup) Texts.SETTINGS_ATTENTION else Texts.SETTINGS, modifier = Modifier.size(Measure.Touch)) { TuneGlyph() }
                }
            },
        )
        // What is waiting sits under the bar, a full touch target of its own.
        if (waiting > 0) Text(
            Texts.stillOnList(waiting), color = cs.tertiary, style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.padding(horizontal = Space.Xl).tappable(onWaiting).wrapContentHeight(Alignment.CenterVertically),
        )
    }
}

/**
 * Press = start listening, lift = send, slide away = cancel (the WhatsApp way). Observed in the Initial pass so the
 * FAB's own click handling doesn't swallow it.
 */
private fun Modifier.holdToTalk(onDown: () -> Unit, onUp: () -> Unit, onCancel: () -> Unit): Modifier = pointerInput(Unit) {
    val slack = CANCEL_SLIDE.toPx()
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        onDown()
        var cancelled = false
        while (true) {
            val change = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id } ?: break
            if (!cancelled && (change.position - down.position).getDistance() > slack) { cancelled = true; onCancel() }
            if (!change.pressed) break
        }
        if (!cancelled) onUp()
    }
}

/** One sideways drag past a short distance is one day: left = later, right = earlier. */
private fun Modifier.swipeDays(onSwipe: (Int) -> Unit): Modifier = pointerInput(Unit) {
    var travelled = 0f
    detectHorizontalDragGestures(
        onDragStart = { travelled = 0f },
        onDragEnd = { if (travelled < -SWIPE_PX) onSwipe(1) else if (travelled > SWIPE_PX) onSwipe(-1) },
        onHorizontalDrag = { _, dx -> travelled += dx },
    )
}

private const val SWIPE_PX = 80f
/** Scrolled this far from the top, the way back to now is offered. */
private val AWAY_AFTER = 320.dp

private val CANCEL_SLIDE = 96.dp
