@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package sched.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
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
        { AppIconButton(onClick = onKeyboard, modifier = Modifier.semantics { contentDescription = Texts.TYPE }) { KeyboardGlyph(cs.onPrimaryContainer) } }
    } else null
    val trailing: (@Composable RowScope.() -> Unit)? =
        if (state is CaptureState.Listening) { { LoadingIndicator(modifier = Modifier.size(44.dp).padding(end = 10.dp), color = cs.primary) } } else null
    Box(
        Modifier.fillMaxSize().clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onOutside),
    ) {
        val spot = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().imePadding().padding(start = 16.dp, end = 16.dp, bottom = 28.dp).fillMaxWidth()
        if (message != null) {
            // Saved or answered: the same message pill the app shows, where the bar was.
            FeedbackPill(message, onAction = onUndo, modifier = spot)
            return@Box
        }
        HorizontalFloatingToolbar(
            expanded = true,
            colors = FloatingToolbarDefaults.vibrantFloatingToolbarColors(),
            leadingContent = leading,
            trailingContent = trailing,
            modifier = spot
                // Taps on the bar itself are the bar's, not a dismiss: the scrim behind only reacts above it.
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { },
        ) {
            when (state) {
                is CaptureState.Typing -> TypedField(state.note, onTyped)
                else -> {
                    val (text, quiet) = (state as? CaptureState.Listening)?.let { (it.heard.ifBlank { it.prompt ?: Texts.LISTENING }) to it.heard.isBlank() } ?: ("" to false)
                    Text(
                        text,
                        style = MaterialTheme.typography.bodyLarge,
                        color = if (quiet) cs.onSurfaceVariant else cs.onPrimaryContainer,
                        maxLines = 2,
                        modifier = Modifier.weight(1f).padding(horizontal = 8.dp).semantics { liveRegion = LiveRegionMode.Polite },
                    )
                }
            }
        }
    }
}

/** The keyboard version of the bar: the keyboard's own action key saves. Still no send button. */
@Composable
private fun RowScope.TypedField(note: String?, onTyped: (String) -> Unit) {
    var text by remember { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    TextField(
        value = text,
        onValueChange = { text = it },
        placeholder = { Text(note ?: Texts.TYPE_IT) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { if (text.isNotBlank()) onTyped(text.trim()) }),
        colors = TextFieldDefaults.colors(
            focusedContainerColor = Color.Transparent, unfocusedContainerColor = Color.Transparent,
            focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
        ),
        modifier = Modifier.weight(1f).focusRequester(focus),
    )
}
