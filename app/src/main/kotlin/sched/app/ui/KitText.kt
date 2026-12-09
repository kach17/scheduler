@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package sched.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign

/** The text roles: one style each, so a title, a label and a value look the same everywhere. */

/** The quiet value that sits at the end of a row: a time, a length, a current setting. */
@Composable fun TrailingText(t: String, changed: Boolean = false) =
    Text(t, style = MaterialTheme.typography.labelLarge, color = if (changed) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        fontWeight = if (changed) FontWeight.Medium else null)


/** The one label style: small, in the main colour. */
@Composable fun LabelText(t: String, modifier: Modifier = Modifier) =
    Text(t, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Medium, modifier = modifier.asHeading())

/** The title of a screen or a sheet: one style, so the two always match. */
@Composable fun ScreenTitle(t: String, modifier: Modifier = Modifier) =
    Text(t, color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.headlineSmall, modifier = modifier.asHeading())

/** Reading text under a title: a sentence or two, in the quiet colour. */
@Composable fun SheetText(t: String, modifier: Modifier = Modifier, align: TextAlign? = null) =
    Text(t, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyLarge, textAlign = align, modifier = modifier)

/** The big title of a full-screen introduction. */
@Composable fun HeroTitle(t: String, modifier: Modifier = Modifier) =
    Text(t, color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.headlineLarge, textAlign = TextAlign.Center, modifier = modifier)

/** A short line under or beside a title: the main colour, or another when it means something else (the tertiary "still on your list"). */
@Composable fun Caption(t: String, modifier: Modifier = Modifier, color: Color = MaterialTheme.colorScheme.primary) =
    Text(t, color = color, style = MaterialTheme.typography.titleSmall, modifier = modifier)

/** A small quiet line: help under a label, a note at the foot of a screen. */
@Composable fun Footnote(t: String, modifier: Modifier = Modifier) =
    Text(t, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium, modifier = modifier)
