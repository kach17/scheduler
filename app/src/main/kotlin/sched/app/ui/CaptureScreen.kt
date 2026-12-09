@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package sched.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import sched.app.presentation.CaptureState
import sched.app.presentation.Feedback
import sched.app.presentation.FeedbackAction
import sched.app.presentation.Texts

/**
 * The capture bar, over whatever was on screen. The same floating toolbar as the app, in the same colours:
 * the keyboard on the left, the words in the middle, and on the right either the listening shape (a status,
 * not a button) or Undo. Tap anywhere above the bar to dismiss. No send button: it saves by itself.
 */
@Composable
fun CaptureScreen(
    state: CaptureState,
    onKeyboard: () -> Unit,
    onUndo: () -> Unit,
    onTyped: (String) -> Unit,
    onOutside: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val message: Feedback? = when (state) {
        is CaptureState.Saved -> Feedback(state.line, state.undo?.let { FeedbackAction.Undo(it) })
        is CaptureState.Said -> Feedback(state.text)
        else -> null
    }
    val leading: (@Composable RowScope.() -> Unit)? = if (state is CaptureState.Listening) {
        { AppIconButton(onClick = onKeyboard, label = Texts.TYPE) { KeyboardGlyph() } }
    } else null
    val trailing: (@Composable RowScope.() -> Unit)? =
        if (state is CaptureState.Listening) { { LoadingIndicator(modifier = Modifier.size(Measure.Indicator).padding(end = Space.S), color = cs.primary) } } else null
    Box(Modifier.fillMaxSize().scrim(onOutside)) {
        val spot = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().imePadding().padding(start = Space.L, end = Space.L, bottom = Space.Xl).fillMaxWidth()
        // Saved or answered: the same message pill the app shows, where the bar was.
        AppearWith(message, spot) { FeedbackPill(it, onAction = onUndo) }
        Appear(message == null, spot) {
            // Taps on the bar itself are the bar's, not a dismiss: the scrim behind only reacts above it.
            FloatingBar(modifier = Modifier.fillMaxWidth().absorbTaps(), leading = leading, trailing = trailing) {
                when (state) {
                    is CaptureState.Typing -> TypedField(state.note, onTyped)
                    else -> {
                        val (text, quiet) = (state as? CaptureState.Listening)?.let { (it.heard.ifBlank { it.prompt ?: Texts.LISTENING }) to it.heard.isBlank() } ?: ("" to false)
                        Text(
                            text,
                            style = MaterialTheme.typography.bodyLarge,
                            color = if (quiet) cs.onSurfaceVariant else cs.onPrimaryContainer,
                            maxLines = 2,
                            modifier = Modifier.weight(1f).padding(horizontal = Space.S).semantics { liveRegion = LiveRegionMode.Polite },
                        )
                    }
                }
            }
        }
    }
}

/** The keyboard version of the bar: the keyboard's own action key saves. Still no send button. */
@Composable
private fun RowScope.TypedField(note: String?, onTyped: (String) -> Unit) {
    var text by remember { mutableStateOf("") }
    AppTextField(
        value = text, onValueChange = { text = it }, field = Field.Bare, placeholder = note ?: Texts.TYPE_IT,
        onImeAction = { if (text.isNotBlank()) onTyped(text.trim()) }, autoFocus = true, modifier = Modifier.weight(1f),
    )
}
