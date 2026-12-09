package sched.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign

/** One decision per screen. All three share this layout. */
@Composable
fun FirstRunScreen(
    title: String, body: String, primary: String, onPrimary: () -> Unit,
    secondary: String? = null, onSecondary: () -> Unit = {}, bell: Boolean = false,
) {
    AppScreen {
    Column(Modifier.fillMaxSize().padding(horizontal = Space.Xl), horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(Modifier.weight(1f))
        AppSurface(Role.Accent, Modifier.size(Measure.Hero), shape = heroShape()) {
            Box(contentAlignment = Alignment.Center) { if (bell) BellGlyph(size = Measure.Hero / 2.5f) else MicGlyph(size = Measure.Hero / 2.5f) }
        }
        Spacer(Modifier.height(Space.Xxl + Space.S))
        HeroTitle(title)
        Spacer(Modifier.height(Space.L))
        SheetText(body, align = TextAlign.Center)
        Spacer(Modifier.weight(1.4f))
        ActionButton(primary, Tone.Main, onPrimary, Modifier.fillMaxWidth())
        if (secondary != null) {
            Spacer(Modifier.height(Space.S))
            ActionButton(secondary, Tone.Quiet, onSecondary, Modifier.fillMaxWidth())
        }
        Spacer(Modifier.height(Space.Xl))
    }
    }
}