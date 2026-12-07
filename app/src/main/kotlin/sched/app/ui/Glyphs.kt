package sched.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Three small drawn icons, so the app needs no icon library. All take their colour from the caller. */

@Composable
fun MicGlyph(color: Color, size: Dp = 28.dp) = Canvas(Modifier.size(size)) {
    val w = this.size.width; val h = this.size.height
    drawRoundRect(color, Offset(w * 0.35f, 0f), Size(w * 0.3f, h * 0.55f), CornerRadius(w * 0.15f))
    drawArc(color, 0f, 180f, false, Offset(w * 0.18f, h * 0.18f), Size(w * 0.64f, h * 0.5f), style = Stroke(w * 0.08f, cap = StrokeCap.Round))
    drawLine(color, Offset(w * 0.5f, h * 0.68f), Offset(w * 0.5f, h * 0.92f), w * 0.08f, StrokeCap.Round)
}

@Composable
fun KeyboardGlyph(color: Color, size: Dp = 24.dp) = Canvas(Modifier.size(size)) {
    val w = this.size.width; val h = this.size.height; val sw = w * 0.08f
    drawRoundRect(color, Offset(w * 0.06f, h * 0.24f), Size(w * 0.88f, h * 0.52f), CornerRadius(w * 0.12f), style = Stroke(sw))
    listOf(0.27f, 0.42f, 0.57f, 0.72f).forEach { x -> drawCircle(color, sw * 0.7f, Offset(w * x, h * 0.42f)) }
    drawLine(color, Offset(w * 0.28f, h * 0.60f), Offset(w * 0.72f, h * 0.60f), sw, StrokeCap.Round)
}

@Composable
fun TuneGlyph(color: Color, size: Dp = 24.dp) = Canvas(Modifier.size(size)) {
    val w = this.size.width; val h = this.size.height; val sw = w * 0.08f
    drawLine(color, Offset(w * 0.16f, h * 0.3f), Offset(w * 0.84f, h * 0.3f), sw, StrokeCap.Round)
    drawLine(color, Offset(w * 0.16f, h * 0.7f), Offset(w * 0.84f, h * 0.7f), sw, StrokeCap.Round)
    drawCircle(color, w * 0.11f, Offset(w * 0.62f, h * 0.3f))
    drawCircle(color, w * 0.11f, Offset(w * 0.38f, h * 0.7f))
}

@Composable
fun ArrowUpGlyph(color: Color, size: Dp = 24.dp) = Canvas(Modifier.size(size)) {
    val w = this.size.width; val h = this.size.height; val sw = w * 0.09f
    drawLine(color, Offset(w * 0.5f, h * 0.82f), Offset(w * 0.5f, h * 0.2f), sw, StrokeCap.Round)
    drawLine(color, Offset(w * 0.24f, h * 0.44f), Offset(w * 0.5f, h * 0.18f), sw, StrokeCap.Round)
    drawLine(color, Offset(w * 0.76f, h * 0.44f), Offset(w * 0.5f, h * 0.18f), sw, StrokeCap.Round)
}
