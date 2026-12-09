package sched.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization

/** The three looks a text field can have here. */
enum class Field {
    /** A field of its own, in a sheet. */
    Filled,
    /** A labelled field inside a form. */
    Outlined,
    /** A member of a group: the group's colour, and the corners of its place in it. */
    Grouped,
    /** No box at all: it sits inside something that already is one (the capture bar). */
    Bare,
}

/**
 * The one text field. It takes its shape and colours from the theme, asks for the keyboard when told to, and
 * its keyboard action (Done or Send) is the one callback, so no screen sets any of that up again.
 */
@Composable
fun AppTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    field: Field = Field.Filled,
    label: String? = null,
    placeholder: String? = null,
    ime: ImeAction = ImeAction.Done,
    onImeAction: () -> Unit = {},
    trailing: (@Composable () -> Unit)? = null,
    autoFocus: Boolean = false,
    shape: Shape = MaterialTheme.shapes.extraLarge,
) {
    val focus = remember { FocusRequester() }
    if (autoFocus) LaunchedEffect(Unit) { focus.requestFocus() }
    val m = modifier.focusRequester(focus)
    // Text that is a sentence or a title starts with a capital, like every text box on the phone.
    val options = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ime)
    val actions = KeyboardActions(onDone = { onImeAction() }, onSend = { onImeAction() })
    val cs = MaterialTheme.colorScheme
    val labelText: (@Composable () -> Unit)? = label?.let { { Text(it) } }
    val hint: (@Composable () -> Unit)? = placeholder?.let { { Text(it) } }
    when (field) {
        Field.Outlined -> OutlinedTextField(
            value = value, onValueChange = onValueChange, modifier = m, label = labelText, placeholder = hint, trailingIcon = trailing,
            singleLine = true, shape = shape, keyboardOptions = options, keyboardActions = actions,
        )
        else -> {
            val box = when (field) { Field.Bare -> Color.Transparent; Field.Grouped -> Role.Group.container(); else -> cs.surfaceContainerHighest }
            TextField(
                value = value, onValueChange = onValueChange, modifier = m, label = labelText, placeholder = hint, trailingIcon = trailing,
                singleLine = true, shape = shape, keyboardOptions = options, keyboardActions = actions,
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = box, unfocusedContainerColor = box,
                    focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
                ),
            )
        }
    }
}
