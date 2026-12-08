package sched.app.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.text.FontWeight
import androidx.glance.unit.ColorProvider
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import sched.app.CaptureActivity
import sched.app.MainActivity
import sched.app.R
import sched.app.SchedApp
import sched.app.logic.NowStatus
import sched.app.logic.StatusLine
import sched.app.presentation.Texts
import sched.core.Outcome

/**
 * Home-screen widget. Default 4x1: what is current or next (text, opens the app) and the mic (opens the
 * capture bar, not the app). Shrunk to 1x1 it is the mic alone. Times are absolute because a widget cannot
 * refresh every minute; [WidgetRefresh] redraws it when the schedule changes and when the next item starts or ends.
 * The text is a status; only the mic is a control.
 */
class ScheduleWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Responsive(setOf(TILE, STRIP))

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val text = withContext(Dispatchers.IO) { load(context) }
        provideContent { GlanceTheme { Content(text) } }
    }

    private fun load(context: Context): Texts.WidgetText {
        val graph = (context.applicationContext as SchedApp).graph
        val next = graph.service.say("what's next") as? Outcome.Next ?: return Texts.widget(NowStatus.Clear, graph.clock.now())
        return Texts.widget(StatusLine.of(next.now, next.entries), next.now)
    }

    @Composable
    private fun Content(text: Texts.WidgetText) {
        if (LocalSize.current.width < STRIP_FROM) Tile() else Strip(text)
    }

    /** 1x1: the mic alone, tonal, so it sits among the icons instead of shouting. */
    @Composable
    private fun Tile() {
        Box(
            modifier = GlanceModifier.fillMaxSize().background(GlanceTheme.colors.primaryContainer).cornerRadius(24.dp)
                .clickable(actionStartActivity<CaptureActivity>()),
            contentAlignment = Alignment.Center,
        ) { Mic(GlanceTheme.colors.primary, 30.dp) }
    }

    /** 4x1: status text on the left, the mic button inset 8 on the right (corner radius 24 - 8 = 16: concentric). */
    @Composable
    private fun Strip(text: Texts.WidgetText) {
        Row(
            modifier = GlanceModifier.fillMaxSize().background(GlanceTheme.colors.primaryContainer).cornerRadius(24.dp)
                .padding(start = 20.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = GlanceModifier.defaultWeight().clickable(actionStartActivity<MainActivity>())) {
                Text(text.label, maxLines = 1, style = TextStyle(color = GlanceTheme.colors.primary, fontSize = 12.sp, fontWeight = FontWeight.Medium))
                Text(text.line, maxLines = 1, style = TextStyle(color = GlanceTheme.colors.onPrimaryContainer, fontSize = 18.sp, fontWeight = FontWeight.Medium))
            }
            Box(
                modifier = GlanceModifier.size(56.dp).background(GlanceTheme.colors.primary).cornerRadius(16.dp)
                    .clickable(actionStartActivity<CaptureActivity>()),
                contentAlignment = Alignment.Center,
            ) { Mic(GlanceTheme.colors.onPrimary, 26.dp) }
        }
    }

    @Composable
    private fun Mic(tint: ColorProvider, size: Dp) = Image(
        provider = ImageProvider(R.drawable.ic_mic),
        contentDescription = LocalContext.current.getString(R.string.widget_mic),
        colorFilter = ColorFilter.tint(tint),
        modifier = GlanceModifier.size(size),
    )

    private companion object {
        val TILE = DpSize(72.dp, 72.dp)
        val STRIP = DpSize(250.dp, 72.dp)
        val STRIP_FROM = 160.dp
    }
}

class ScheduleWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = ScheduleWidget()
}
