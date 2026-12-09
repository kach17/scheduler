@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package sched.app.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalContext
import sched.app.presentation.ThemeChoice

/**
 * Material 3 Expressive, light or dark as chosen in Settings (the phone's own by default). Colours come from the wallpaper (dynamic colour, always available: minSdk is 31),
 * motion is the expressive spring scheme. There are no hand-picked colours or radii anywhere else:
 * screens read MaterialTheme.colorScheme and MaterialTheme.shapes.
 */
@Composable
fun SchedTheme(theme: ThemeChoice = ThemeChoice.SYSTEM, content: @Composable () -> Unit) {
    val ctx = LocalContext.current
    val scheme = if (theme.dark(isSystemInDarkTheme())) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
    MaterialExpressiveTheme(colorScheme = scheme, motionScheme = MotionScheme.expressive()) {
        // Text takes its colour from here when a screen does not set one. Without this it is black, which is unreadable in dark.
        CompositionLocalProvider(LocalContentColor provides scheme.onSurface, content = content)
    }
}
