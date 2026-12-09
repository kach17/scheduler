package sched.app.widget

import android.content.Context
import android.content.Intent
import android.net.Uri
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
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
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
        // The launcher's own corner size, so the widget and the blocks inside it stay concentric on every phone.
        val outer = ctx.resources.getDimension(android.R.dimen.system_app_widget_background_radius) / ctx.resources.displayMetrics.density
        if (size.width < STRIP_FROM) Tile(outer.dp) else Blocks(ctx, snap, size.height.value, outer.dp, (outer - WidgetLayout.PAD).coerceAtLeast(8f).dp)
    }

    /** Narrow: the mic alone, tonal, so it sits among the icons instead of shouting. */
    @Composable
    private fun Tile(outer: Dp) {
        Box(
            modifier = GlanceModifier.fillMaxSize().background(GlanceTheme.colors.primaryContainer).cornerRadius(outer)
                .clickable(actionStartActivity<CaptureActivity>()),
            contentAlignment = Alignment.Center,
        ) { Mic(GlanceTheme.colors.primary, 30.dp) }
    }

    @Composable
    private fun Blocks(ctx: Context, snap: Snapshot, heightDp: Float, outer: Dp, inner: Dp) {
        val blocks = WidgetLayout.build(snap.now, snap.entries, heightDp)
        Column(modifier = GlanceModifier.fillMaxSize().background(GlanceTheme.colors.primaryContainer).cornerRadius(outer).padding(WidgetLayout.PAD.dp)) {
            blocks.forEachIndexed { i, b ->
                if (i > 0) Spacer(GlanceModifier.height(WidgetLayout.GAP.dp))
                if (!b.footer) Block(ctx, b, inner, GlanceModifier.fillMaxWidth())
                else Row(modifier = GlanceModifier.fillMaxWidth().height(WidgetLayout.MIC.dp), verticalAlignment = Alignment.CenterVertically) {
                    Block(ctx, b, inner, GlanceModifier.defaultWeight())
                    Spacer(GlanceModifier.width(FOOT_GAP))
                    // The same rounded square as before, set apart from the block by a slightly wider gap so it reads as its own control.
                    Box(
                        modifier = GlanceModifier.size(WidgetLayout.MIC.dp).background(GlanceTheme.colors.primary).cornerRadius(inner)
                            .clickable(actionStartActivity<CaptureActivity>()),
                        contentAlignment = Alignment.Center,
                    ) { Mic(GlanceTheme.colors.onPrimary, 26.dp) }
                }
            }
        }
    }

    @Composable
    private fun Block(ctx: Context, b: WidgetBlock, inner: Dp, modifier: GlanceModifier) {
        val label = if (b.current) GlanceTheme.colors.onPrimary else GlanceTheme.colors.primary
        val title = if (b.current) GlanceTheme.colors.onPrimary else GlanceTheme.colors.onSurface
        Column(
            modifier = modifier.height(b.heightDp.dp).background(if (b.current) GlanceTheme.colors.primary else GlanceTheme.colors.surface)
                .cornerRadius(inner).padding(horizontal = 16.dp, vertical = 8.dp).clickable(open(ctx, b.occ)),
        ) {
            Text(b.label, maxLines = 1, style = TextStyle(color = label, fontSize = 12.sp, fontWeight = FontWeight.Medium))
            Text(b.title, maxLines = 1, style = TextStyle(color = title, fontSize = 16.sp, fontWeight = FontWeight.Medium))
        }
    }

    /** An item opens the app at its edit form; the "nothing planned" block just opens the app. */
    private fun open(ctx: Context, occ: Occurrence?): Action {
        if (occ == null) return actionStartActivity<MainActivity>()
        val start = occ.range.start.atZone(ZoneId.systemDefault()).toEpochSecond()
        // The address makes each item's intent distinct: extras alone do not, and the system would reuse one for all of them.
        val intent = Intent(ctx, MainActivity::class.java).setData(Uri.parse("sched://item/${occ.item.id}/$start"))
            .putExtra(MainActivity.EXTRA_ITEM, occ.item.id).putExtra(MainActivity.EXTRA_START, start)
        return actionStartActivity(intent)
    }

    @Composable
    private fun Mic(tint: ColorProvider, size: Dp) = Image(
        provider = ImageProvider(R.drawable.ic_mic),
        contentDescription = LocalContext.current.getString(R.string.widget_mic),
        colorFilter = ColorFilter.tint(tint),
        modifier = GlanceModifier.size(size),
    )

    private companion object {
        val STRIP_FROM = 160.dp
        val FOOT_GAP = 6.dp
    }
}

class ScheduleWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = ScheduleWidget()
}
