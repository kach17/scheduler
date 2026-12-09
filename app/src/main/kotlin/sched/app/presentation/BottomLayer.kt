package sched.app.presentation

/** How the layer over the timeline treats what is behind it. */
enum class LayerKind {
    /** Nothing is open. */
    None,
    /** A form or the keyboard: it takes the screen. A tap outside closes it, and what is behind is out of reach. */
    Modal,
    /** A question or a result that waits for the mic: the timeline can still scroll, but a tap on it closes the panel instead of acting. */
    Prompt,
}

/** What the bottom of the Now screen shows right now. */
data class BottomLayer(val kind: LayerKind, val toolbar: Boolean, val chip: Boolean, val message: Boolean) {
    companion object {
        /**
         * The one place that decides what shares the bottom of the screen: a sheet, the toolbar, the "back to now" chip and the
         * short message. The message and the chip never show together; the chip only shows when no sheet is open.
         * The more-options sheet is Material's own modal sheet and draws its own scrim, so it counts as no layer here.
         */
        fun decide(panel: Panel, listening: Boolean, hasMessage: Boolean, scrolledAway: Boolean): BottomLayer {
            val open = when (panel) {
                Panel.None, is Panel.EditMore -> LayerKind.None
                Panel.Typing, is Panel.Edit, is Panel.New -> LayerKind.Modal
                else -> LayerKind.Prompt
            }
            val toolbar = !panel.hidesToolbar
            // The chip floats above the toolbar, so it only shows when nothing is open over the timeline.
            val chip = scrolledAway && !listening && !hasMessage && open == LayerKind.None
            return BottomLayer(kind = if (listening) LayerKind.None else open, toolbar = toolbar, chip = chip, message = hasMessage)
        }
    }
}
