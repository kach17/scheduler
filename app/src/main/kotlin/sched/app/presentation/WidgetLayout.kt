package sched.app.presentation

import sched.app.logic.StatusLine
import sched.core.Occurrence
import java.time.Duration
import java.time.LocalDateTime

/** One block of the home-screen widget. `footer` is the block that shares the bottom row with the mic. */
data class WidgetBlock(val label: String, val title: String, val heightDp: Float, val current: Boolean, val footer: Boolean, val occ: Occurrence?)

/**
 * What the widget draws for a given height: as many upcoming items as fit (today's first, then later days),
 * never padded with empties. The bottom row is the mic's: the last item sits beside it, as tall as the mic.
 * The blocks above share what is left in proportion to how long each lasts, so a long meeting is a tall block.
 * Pure arithmetic, checked without Android.
 */
object WidgetLayout {
    /** One gap for everything: between blocks, between the last block and the mic, and from the edge to the blocks. */
    const val GAP = 8f
    const val PAD = GAP
    const val MIN = 52f
    /** Text sizes, the same as the app's label and title styles; Glance cannot read the theme's type scale. */
    const val LABEL_SP = 12f
    const val TITLE_SP = 16f
    const val MIC = 56f
    /** A reminder or an item without length counts as this many minutes when sharing height. */
    private const val MIN_MINUTES = 15L
    private const val MAX_ITEMS = 8

    fun build(now: LocalDateTime, entries: List<Occurrence>, heightDp: Float): List<WidgetBlock> {
        val items = entries.filter { StatusLine.isRunning(it, now) || !it.range.start.isBefore(now) }.sortedBy { it.range.start }.take(MAX_ITEMS)
        if (items.isEmpty()) return listOf(WidgetBlock(Texts.WIDGET_TODAY, Texts.NOTHING_PLANNED_SHORT, MIC, current = true, footer = true, occ = null))
        val room = heightDp - 2 * PAD - MIC - GAP                       // what is left above the mic's row
        val fit = if (room < MIN) 0 else ((room + GAP) / (MIN + GAP)).toInt()
        val above = items.take(minOf(fit, items.size - 1))
        val foot = items[above.size]
        val weights = above.map { maxOf(minutes(it), MIN_MINUTES).toFloat() }
        val spare = room - GAP * (above.size - 1) - MIN * above.size
        val blocks = above.mapIndexed { i, o ->
            WidgetBlock(Texts.widgetLabel(o, now), o.item.title.ifBlank { Texts.REMINDER }, MIN + spare * weights[i] / weights.sum(), current = i == 0, footer = false, occ = o)
        }
        return blocks + WidgetBlock(Texts.widgetLabel(foot, now), foot.item.title.ifBlank { Texts.REMINDER }, MIC, current = above.isEmpty(), footer = true, occ = foot)
    }

    private fun minutes(o: Occurrence) = Duration.between(o.range.start, o.range.end).toMinutes()
}
