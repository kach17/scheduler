package sched.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

/** One decision per screen. All three share this layout. */
@Composable
fun FirstRunScreen(
    title: String, body: String, primary: String, onPrimary: () -> Unit,
    secondary: String? = null, onSecondary: () -> Unit = {}, bell: Boolean = false,
) {
    val cs = MaterialTheme.colorScheme
    Column(Modifier.fillMaxSize().background(cs.surface).systemBarsPadding().padding(horizontal = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(Modifier.weight(1f))
        Surface(shape = MaterialTheme.shapes.extraLarge, color = cs.primary, shadowElevation = 6.dp, modifier = Modifier.size(120.dp)) {
            Box(contentAlignment = Alignment.Center) { if (bell) BellGlyph(cs.onPrimary, 48.dp) else MicGlyph(cs.onPrimary, 48.dp) }
        }
        Spacer(Modifier.height(40.dp))
        Text(title, style = MaterialTheme.typography.headlineLarge, color = cs.onSurface, textAlign = TextAlign.Center)
        Spacer(Modifier.height(16.dp))
        Text(body, style = MaterialTheme.typography.bodyLarge, color = cs.onSurfaceVariant, textAlign = TextAlign.Center)
        Spacer(Modifier.weight(1.4f))
        ActionButton(primary, true, onPrimary, Modifier.fillMaxWidth())
        if (secondary != null) {
            Spacer(Modifier.height(8.dp))
            ActionButton(secondary, false, onSecondary, Modifier.fillMaxWidth())
        }
        Spacer(Modifier.height(24.dp))
    }
}
