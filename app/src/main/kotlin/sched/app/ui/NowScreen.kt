@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package sched.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import sched.app.logic.ContinuousLayout
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import sched.app.logic.PlacedBlock
import sched.app.logic.StatusLine
import sched.app.presentation.Assistant
import sched.app.presentation.FeedbackAction
import sched.app.presentation.HoldToTalk
import sched.app.presentation.Panel
import sched.app.presentation.SetupFix
import sched.app.presentation.Texts
import sched.core.Item
import sched.core.Kind
import sched.core.Occurrence
import sched.core.TimeRange
import java.time.format.DateTimeFormatter
import java.util.Locale

private val TOP_BAR = 112.dp
private val dateFmt = DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.getDefault())

@Composable
fun NowScreen(vm: MainViewModel, micGranted: () -> Boolean, requestMic: () -> Unit, onSettings: () -> Unit, onFix: (SetupFix) -> Unit) {
    val s by vm.state.collectAsState()
    val settings by vm.settings.collectAsState()
    val cs = MaterialTheme.colorScheme
    val scroll = rememberScrollState()
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current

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
    val away by remember { derivedStateOf { scroll.value > with(density) { 320.dp.toPx() } } }
    val onToday = s.anchor == today
    var monthOpen by remember { mutableStateOf(false) }
    /** The same chip serves both ways back: up to the top of the day, and back to today. */
    fun backToNow() { vm.showToday(); scope.launch { scroll.animateScrollTo(0) } }
    // Back closes what is open before it leaves the app: the month first, then any panel.
    BackHandler(enabled = s.panel !is Panel.None) { vm.dismiss() }
    BackHandler(enabled = monthOpen) { monthOpen = false }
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
    LaunchedEffect(focusTop) { focusTop?.let { scroll.animateScrollTo((it * density.density - with(density) { 96.dp.toPx() }).toInt().coerceAtLeast(0)) } }
    val veil by animateFloatAsState(if (s.listening) 1f else 0f, label = "veil")

    Box(Modifier.fillMaxSize().background(cs.surface).systemBarsPadding()) {
        // The timeline. While the mic is held, a blurred copy fades in from the bottom up (no hard edge).
        Box(Modifier.fillMaxSize().padding(top = TOP_BAR).fadeIn(veil, inverse = true)) {
            Timeline(layout, s.now, scroll, onTap = vm::openEdit, countdown = settings.countdown, selected = selected, ghost = ghost, onEmptyTap = vm::openNew,
                hint = if (s.entries.isEmpty() && s.panel is Panel.None) Texts.EMPTY_HINT else null)
        }
        if (veil > 0.01f) {
            Box(Modifier.fillMaxSize().padding(top = TOP_BAR).fadeIn(veil, inverse = false)) {
                Timeline(layout, s.now, scroll, onTap = {}, modifier = Modifier.blur(14.dp), countdown = settings.countdown)
            }
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.25f to Color.Transparent, 0.78f to cs.primaryContainer.copy(alpha = 0.82f * veil))))
            Column(Modifier.align(Alignment.BottomStart).padding(start = 28.dp, end = 28.dp, bottom = 128.dp)) {
                Text(Texts.RELEASE_TO_SEND, color = cs.primary, style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(8.dp))
                Text(s.heard.ifBlank { Texts.HEARING }, color = cs.onPrimaryContainer, style = MaterialTheme.typography.headlineMedium)
            }
        }

        TopBar(title, caption, s.waiting, onWaiting = vm::openMissed, onSettings = onSettings,
            onTitle = { monthOpen = true }, onSwipe = { by -> vm.showFrom(s.anchor.plusDays(by.toLong())); scope.launch { scroll.scrollTo(0) } },
            modifier = Modifier.align(Alignment.TopStart))

        // The message takes this spot while it shows: one thing at a time above the toolbar.
        if ((away || !onToday) && !s.listening && s.feedback == null) {
            SmallExtendedFloatingActionButton(
                onClick = ::backToNow,
                containerColor = cs.secondaryContainer, contentColor = cs.onSecondaryContainer,
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 112.dp),
            ) {
                if (onToday) { ArrowUpGlyph(cs.onSecondaryContainer); Spacer(Modifier.width(8.dp)) }   // up = back to the top of today; another day has no direction
                Text(Texts.backChip(onToday))
            }
        }

        if (monthOpen) {
            var load by remember { mutableStateOf<Map<java.time.LocalDate, Int>>(emptyMap()) }
            MonthOverlay(
                shown = s.anchor, today = today, counts = load,
                onMonth = { m -> scope.launch { load = vm.monthLoad(m) } },
                onPick = { d -> monthOpen = false; vm.showFrom(d); scope.launch { scroll.scrollTo(0) } },
                onDismiss = { monthOpen = false },
            )
        }

        // The message sits just above the toolbar, which stays where it is: a spoken correction needs the mic while Undo shows.
        s.feedback?.let { f ->
            FeedbackPill(
                f,
                onAction = { when (val a = f.action) { is FeedbackAction.Undo -> vm.undo(); is FeedbackAction.Fix -> { vm.dismissFeedback(); onFix(a.fix) }; null -> {} } },
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 100.dp, start = 16.dp, end = 16.dp),
            )
        }

        if (!s.listening) PanelHost(vm, s.panel, today, onFix, Modifier.align(Alignment.BottomCenter))

        // The only permanent controls: Type and the mic, in one floating toolbar. Hold the mic, speak, let go.
        if (!s.panel.hidesToolbar) HorizontalFloatingToolbar(
            expanded = true,
            colors = FloatingToolbarDefaults.vibrantFloatingToolbarColors(),
            floatingActionButton = {
                FloatingToolbarDefaults.VibrantFloatingActionButton(
                    onClick = {},
                    modifier = Modifier.semantics { contentDescription = Texts.TALK }.holdToTalk(
                        onDown = { if (micGranted()) { haptic.performHapticFeedback(HapticFeedbackType.LongPress); vm.holdStart() } else requestMic() },
                        onUp = { if (vm.holdEnd() == HoldToTalk.Release.SEND) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) },
                        onCancel = { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); vm.holdCancel() },
                    ),
                ) {
                    if (s.listening) LoadingIndicator(modifier = Modifier.size(32.dp), color = cs.onPrimary) else MicGlyph(cs.onPrimary)
                }
            },
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 28.dp),
        ) {
            AppIconButton(onClick = vm::openTyping, enabled = !s.listening, modifier = Modifier.semantics { contentDescription = Texts.TYPE }) { KeyboardGlyph(cs.onPrimaryContainer.copy(alpha = if (s.listening) 0.38f else 1f)) }
        }
    }
}

@Composable
private fun TopBar(title: String, caption: String, waiting: Int, onWaiting: () -> Unit, onSettings: () -> Unit, onTitle: () -> Unit, onSwipe: (Int) -> Unit, modifier: Modifier = Modifier) {
    val cs = MaterialTheme.colorScheme
    Row(modifier.fillMaxWidth().padding(start = 24.dp, end = 16.dp, top = 16.dp), verticalAlignment = Alignment.Top) {
        Column(Modifier.weight(1f)) {
            // Tap the date for the month; drag it sideways for the next or previous day.
            Column(Modifier.clickable(onClick = onTitle).swipeDays(onSwipe)) {
                Text(title, color = cs.onSurface, style = MaterialTheme.typography.headlineSmall)
                if (caption.isNotEmpty()) Text(caption, color = cs.primary, style = MaterialTheme.typography.titleSmall)
            }
            if (waiting > 0) Text(
                Texts.stillOnList(waiting), color = cs.tertiary, style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.clickable(onClick = onWaiting).defaultMinSize(minHeight = 48.dp).wrapContentHeight(Alignment.CenterVertically),
            )
        }
        AppTonalIconButton(onClick = onSettings, modifier = Modifier.size(48.dp).semantics { contentDescription = Texts.SETTINGS }) { TuneGlyph(cs.onSecondaryContainer) }
    }
}

/** Fades this layer with the same bottom-up gradient used for the blurred copy, so the two cross over smoothly. */
private fun Modifier.fadeIn(progress: Float, inverse: Boolean): Modifier = this
    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    .drawWithContent {
        drawContent()
        val brush = Brush.verticalGradient(0.18f to Color.Transparent, 0.62f to Color.Black.copy(alpha = progress))
        drawRect(brush, blendMode = if (inverse) BlendMode.DstOut else BlendMode.DstIn)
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

private val CANCEL_SLIDE = 96.dp
