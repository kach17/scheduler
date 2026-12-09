@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package sched.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow

/**
 * The type scale, named by what the text is for. This is the only place a style is picked from the theme: a screen says
 * "this is a [Type.Body]" and never reaches for the theme's typography itself.
 */
enum class Type {
    /** What the mic heard, large. */ Headline,
    /** The title of a screen or a sheet, and the thing happening now. */ Title,
    /** A title inside a list: the name of an event. */ Heading,
    /** A calendar month. */ Subtitle,
    /** Sentences. */ Body,
    /** Smaller sentences: a note, a day number. */ Small,
    /** A short label, a day heading. */ Label,
    /** The smallest line: an hour, a weekday initial. */ Tiny,
    /** The smallest line, stressed. */ TinyStrong;

    @Composable
    fun style(): TextStyle {
        val t = MaterialTheme.typography
        return when (this) {
            Type.Headline -> t.headlineMedium
            Type.Title -> t.headlineSmallEmphasized
            Type.Heading -> t.titleMediumEmphasized
            Type.Subtitle -> t.titleMedium
            Type.Body -> t.bodyLarge
            Type.Small -> t.bodyMedium
            Type.Label -> t.labelLarge
            Type.Tiny -> t.labelMedium
            Type.TinyStrong -> t.labelMediumEmphasized
        }
    }
}

/** The colour a piece of text has, by what it means. Screens never pick a colour for text. */
enum class Ink {
    /** Ordinary text. */ Normal,
    /** Hints, hours, weekday initials: there, but not the point. */ Quiet,
    /** Headings and labels in the main colour. */ Accent,
    /** Text on a tinted container (the heard words over the veil, in the capture bar). */ OnContainer,
    /** Text on a strong, filled part (the mic button, a chosen day). */ OnStrong,
    /** The ink of whatever it sits on (a block takes its colour from its role). */ Inherit,
    /** The same, a little softer: the time under a title. */ InheritSoft;

    @Composable
    fun color(): Color {
        val cs = MaterialTheme.colorScheme
        return when (this) {
            Ink.Normal -> cs.onSurface
            Ink.Quiet -> cs.onSurfaceVariant
            Ink.Accent -> cs.primary
            Ink.OnContainer -> cs.onPrimaryContainer
            Ink.OnStrong -> cs.onPrimary
            Ink.Inherit -> LocalContentColor.current
            Ink.InheritSoft -> LocalContentColor.current.tint(Emphasis.Secondary)
        }
    }
}

/** Text of one [Type] in one [Ink]: the one way a screen shows words. */
@Composable
fun AppText(
    t: String, type: Type, modifier: Modifier = Modifier, ink: Ink = Ink.Normal,
    align: TextAlign? = null, maxLines: Int = Int.MAX_VALUE, softWrap: Boolean = true, overflow: TextOverflow = TextOverflow.Clip,
) = Text(t, modifier = modifier, color = ink.color(), style = type.style(), textAlign = align, maxLines = maxLines, softWrap = softWrap, overflow = overflow)

/** The busy mark: Material's loading indicator, one size, in the ink it sits in. */
@Composable
fun Busy(ink: Ink, modifier: Modifier = Modifier) = LoadingIndicator(modifier = modifier.size(Measure.Indicator), color = ink.color())

/** The text roles: one style each, so a title, a label and a value look the same everywhere. */

/** The quiet value that sits at the end of a row: a time, a length, a current setting. */
@Composable fun TrailingText(t: String, changed: Boolean = false) =
    Text(t, style = if (changed) MaterialTheme.typography.labelLargeEmphasized else MaterialTheme.typography.labelLarge,
        color = if (changed) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)


/** The one label style: small, in the main colour. */
@Composable fun LabelText(t: String, modifier: Modifier = Modifier) =
    Text(t, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLargeEmphasized, modifier = modifier.asHeading())

/** The title of a screen or a sheet: one style, so the two always match. */
@Composable fun ScreenTitle(t: String, modifier: Modifier = Modifier) =
    AppText(t, Type.Title, modifier.asHeading())

/** Reading text under a title: a sentence or two, in the quiet colour. */
@Composable fun SheetText(t: String, modifier: Modifier = Modifier, align: TextAlign? = null) =
    AppText(t, Type.Body, modifier, Ink.Quiet, align)

/** The big title of a full-screen introduction. */
@Composable fun HeroTitle(t: String, modifier: Modifier = Modifier) =
    Text(t, color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.headlineLargeEmphasized, textAlign = TextAlign.Center, modifier = modifier)

/** A short line under or beside a title: the main colour, or another when it means something else (the tertiary "still on your list"). */
@Composable fun Caption(t: String, modifier: Modifier = Modifier, color: Color = MaterialTheme.colorScheme.primary) =
    Text(t, color = color, style = MaterialTheme.typography.titleSmallEmphasized, modifier = modifier)

/** A small quiet line: help under a label, a note at the foot of a screen. */
@Composable fun Footnote(t: String, modifier: Modifier = Modifier) =
    AppText(t, Type.Small, modifier, Ink.Quiet)
