package sched.app.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.Action
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import sched.app.CaptureActivity
import sched.app.MainActivity
import sched.app.R
import sched.app.SchedApp
import sched.app.presentation.WidgetBlock
import sched.app.presentation.WidgetLayout
import sched.core.Command
import sched.core.Occurrence
import sched.core.Outcome
import sched.core.QueryScope
import sched.core.TimeRange
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * Home-screen widget. It shows as many upcoming items as its height allows (see [WidgetLayout]); each one opens
 * the app at that item. The mic shares the bottom row with the last item and opens the capture bar, not the app.
 * Narrow, it is the mic alone. Times are absolute because a widget cannot refresh every minute; [WidgetRefresh]
 * redraws it when the schedule changes and when the next item starts or ends.
 */
class ScheduleWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact

    private class Snapshot(val now: LocalDateTime, val entries: List<Occurrence>)

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val snap = withContext(Dispatchers.IO) { load(context) }
        provideContent { GlanceTheme { Content(snap) } }
    }

    /** What is still to come over the next week, so a short day is filled with the days after it. */
    private fun load(context: Context): Snapshot {
        val graph = (context.applicationContext as SchedApp).graph
        val now = graph.clock.now()
        val range = TimeRange(now.minusHours(1), now.toLocalDate().plusDays(7).atStartOfDay())
        return Snapshot(now, (graph.service.handle(Command.Query(QueryScope.NEXT, range)) as? Outcome.Next)?.entries.orEmpty())
    }

    @Composable
    private fun Content(snap: Snapshot) {
        val size = LocalSize.current
        val ctx = LocalContext.current
        // The shell's outer corners belong to the launcher: it crops whatever is marked as the widget background to its own radius,
        // so we draw no radius there. What we do own are the views inside, and the platform gives their radius too (it already
        // assumes an 8 dp inset, close to our gap), so the blocks and the mic follow the launcher's corners on every phone.
        val inner = ctx.resources.getDimension(android.R.dimen.system_app_widget_inner_radius) / ctx.resources.displayMetrics.density
        if (size.width < STRIP_FROM) Tile() else Blocks(snap, size.height.value, inner.dp)
    }

    /** Narrow: the mic alone, tonal, so it sits among the icons instead of shouting. */
    @Composable
    private fun Tile() {
        Box(
            modifier = GlanceModifier.fillMaxSize().appWidgetBackground().background(GlanceTheme.colors.primaryContainer)
                .clickable(actionStartActivity<CaptureActivity>()),
            contentAlignment = Alignment.Center,
        ) { Mic(GlanceTheme.colors.primary, TILE_MIC) }
    }

    @Composable
    private fun Blocks(snap: Snapshot, heightDp: Float, inner: Dp) {
        val blocks = WidgetLayout.build(snap.now, snap.entries, heightDp)
        Column(modifier = GlanceModifier.fillMaxSize().appWidgetBackground().background(GlanceTheme.colors.widgetBackground).padding(WidgetLayout.PAD.dp)) {
            blocks.forEachIndexed { i, b ->
                if (i > 0) Spacer(GlanceModifier.height(WidgetLayout.GAP.dp))
                if (!b.footer) Block(b, inner, GlanceModifier.fillMaxWidth())
                else Row(modifier = GlanceModifier.fillMaxWidth().height(WidgetLayout.MIC.dp), verticalAlignment = Alignment.CenterVertically) {
                    Block(b, inner, GlanceModifier.defaultWeight())
                    Spacer(GlanceModifier.width(WidgetLayout.GAP.dp))
                    // Same gap as everywhere else; the mic reads as its own control by colour, not by distance.
                    Box(
                        modifier = GlanceModifier.size(WidgetLayout.MIC.dp).background(GlanceTheme.colors.primary).cornerRadius(inner)
                            .clickable(actionStartActivity<CaptureActivity>()),
                        contentAlignment = Alignment.Center,
                    ) { Mic(GlanceTheme.colors.onPrimary, BLOCK_MIC) }
                }
            }
        }
    }

    @Composable
    private fun Block(b: WidgetBlock, inner: Dp, modifier: GlanceModifier) {
        // The app's own roles: the current block is the focal (container) colour, the rest are quiet, and only the mic is solid.
        val c = GlanceTheme.colors
        val label = if (b.current) c.onPrimaryContainer else c.onSurfaceVariant
        val title = if (b.current) c.onPrimaryContainer else c.onSurface
        Column(
            modifier = modifier.height(b.heightDp.dp).background(if (b.current) c.primaryContainer else c.surfaceVariant)
                .cornerRadius(inner).padding(horizontal = (WidgetLayout.GAP * 2).dp, vertical = WidgetLayout.GAP.dp).clickable(open(b.occ)),
        ) {
            Text(b.label, maxLines = 1, style = TextStyle(color = label, fontSize = WidgetLayout.LABEL_SP.sp, fontWeight = FontWeight.Medium))
            Text(b.title, maxLines = 1, style = TextStyle(color = title, fontSize = WidgetLayout.TITLE_SP.sp, fontWeight = FontWeight.Medium))
        }
    }

    /** An item opens the app at its edit form; the "nothing planned" block just opens the app. The parameters reach the activity as intent extras. */
    private fun open(occ: Occurrence?): Action =
        if (occ == null) actionStartActivity<MainActivity>()
        else actionStartActivity<MainActivity>(actionParametersOf(ITEM to occ.item.id, START to occ.range.start.atZone(ZoneId.systemDefault()).toEpochSecond()))

    @Composable
    private fun Mic(tint: ColorProvider, size: Dp) = Image(
        provider = ImageProvider(R.drawable.ic_mic),
        contentDescription = LocalContext.current.getString(R.string.widget_mic),
        colorFilter = ColorFilter.tint(tint),
        modifier = GlanceModifier.size(size),
    )

    private companion object {
        val STRIP_FROM = 160.dp
        val TILE_MIC = 30.dp
        val BLOCK_MIC = 26.dp
        val ITEM = ActionParameters.Key<Long>(MainActivity.EXTRA_ITEM)
        val START = ActionParameters.Key<Long>(MainActivity.EXTRA_START)
    }
}

class ScheduleWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = ScheduleWidget()
}
