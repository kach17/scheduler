package sched.app.ui

import androidx.compose.ui.unit.dp

/**
 * The only place a spacing or size is written as a number. Screens ask for a name ("between related things",
 * "the height of a row") and the kit decides what it is, on a 4 dp grid. Colours, corners and type come from the
 * theme; what Material has no token for is here.
 */
object Space {
    val Xxs = 2.dp     // between the rows of one list
    val Xs = 4.dp
    val S = 8.dp       // between related things
    val M = 12.dp
    val L = 16.dp      // the screen margin, and between groups
    val Xl = 24.dp     // between sections, the sheet margin
    val Xxl = 32.dp
}

object Measure {
    val Touch = 48.dp       // nothing you press is smaller
    val Row = 56.dp         // one line row, and the height of a full-size button
    val Action = Row
    val Icon = 24.dp
    val IconSmall = 16.dp
    val Indicator = 32.dp   // the listening shape
    val Hero = 120.dp       // the tile on the first-run screens
    val Blur = 14.dp        // the timeline behind the listening veil
}

/**
 * How strongly a control speaks, and whether it is dangerous. One table in [ActionButton] turns a tone into colours,
 * so a red Delete is a tone, never a colour picked on a screen.
 */
enum class Tone {
    /** The one main action. */
    Main,
    /** Everything else. */
    Quiet,
    /** Destructive, but not the last word: tonal red. */
    Danger,
    /** Destructive and final: solid red, labelled with what it does. */
    DangerStrong;

    /** Main-like tones sit on the right, where Android people look for them. */
    val commits: Boolean get() = this == Main || this == DangerStrong
}
