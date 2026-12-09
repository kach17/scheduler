package sched.app.presentation

/** The two places the app can be once first run is over. Pure data: no Android here. */
enum class Screen { Now, Settings }

/** What Back can close, in the order it closes them: the thing on top first. */
enum class Layer { Import, Month, Panel, Settings }

/**
 * The one rule for Back: close what is on top, and when nothing is on top, let the phone have it. Every screen, sheet and
 * overlay is closed through this, so a new one is right the moment it exists. Pure: the ViewModel carries out what it names.
 */
object Back {
    fun top(state: UiState, importing: Boolean): Layer? = when {
        importing -> Layer.Import
        state.monthOpen -> Layer.Month
        state.panel !is Panel.None -> Layer.Panel
        state.screen != Screen.Now -> Layer.Settings
        else -> null
    }
}
