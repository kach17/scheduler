@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package sched.app.ui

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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import sched.app.logic.ContinuousLayout
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import sched.app.logic.StatusLine
import sched.app.presentation.Assistant
import sched.app.presentation.Panel
import sched.app.presentation.SetupFix
import sched.app.presentation.Texts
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
    val veil by animateFloatAsState(if (s.listening) 1f else 0f, label = "veil")

    Box(Modifier.fillMaxSize().background(cs.surface).systemBarsPadding()) {
        // The timeline. While the mic is held, a blurred copy fades in from the bottom up (no hard edge).
        Box(Modifier.fillMaxSize().padding(top = TOP_BAR).fadeIn(veil, inverse = true)) {
            Timeline(layout, s.now, scroll, onTap = vm::openEdit, countdown = settings.countdown)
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

        if ((away || !onToday) && !s.listening) {
            SmallExtendedFloatingActionButton(
                onClick = ::backToNow,
                containerColor = cs.secondaryContainer, contentColor = cs.onSecondaryContainer,
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 112.dp),
            ) {
                ArrowUpGlyph(cs.onSecondaryContainer)
                Spacer(Modifier.width(8.dp))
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

        s.undo?.let { u ->
            Snackbar(
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 112.dp, start = 16.dp, end = 16.dp),
                action = { AppTextButton(onClick = vm::undo) { Text(Texts.UNDO) } },
            ) { Text(u.summary.take(48), maxLines = 1) }
        }

        if (!s.listening) PanelHost(vm, s.panel, onFix, Modifier.align(Alignment.BottomCenter))

        // The only permanent controls: Type and the mic, in one floating toolbar. Hold the mic, speak, let go.
        if (s.panel !is Panel.Typing) HorizontalFloatingToolbar(
            expanded = true,
            colors = FloatingToolbarDefaults.vibrantFloatingToolbarColors(),
            floatingActionButton = {
                FloatingToolbarDefaults.VibrantFloatingActionButton(
                    onClick = {},
                    modifier = Modifier.semantics { contentDescription = Texts.TALK }.holdToTalk(
                        onDown = { if (micGranted()) vm.holdStart() else requestMic() },
                        onUp = vm::holdEnd,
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
                modifier = Modifier.clickable(onClick = onWaiting).padding(vertical = 4.dp),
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

/** Press = start listening, lift = stop. Observed in the Initial pass so the FAB's own click handling doesn't swallow it. */
private fun Modifier.holdToTalk(onDown: () -> Unit, onUp: () -> Unit): Modifier = pointerInput(Unit) {
    awaitEachGesture {
        awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        onDown()
        waitForUpOrCancellation(PointerEventPass.Initial)
        onUp()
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
