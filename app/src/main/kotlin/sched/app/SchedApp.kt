package sched.app

import android.app.Application
import sched.app.data.AppDb
import sched.app.data.RoomItemRepository
import sched.app.platform.FileSentenceLog
import sched.app.platform.Prefs
import sched.app.platform.Reminders
import sched.app.presentation.Assistant
import sched.app.presentation.CalendarImport
import sched.app.presentation.SettingsModel
import sched.app.widget.WidgetRefresh
import sched.core.*

/** Wires the tested core to Android. One instance per process; receivers use it too. */
class Graph(app: Application) {
    val prefs = Prefs(app)
    val settingsModel = SettingsModel(prefs)
    val settings: () -> Settings = settingsModel::core
    val clock: Clock = SystemClock
    val repo: ItemRepository = RoomItemRepository(AppDb.open(app).items())
    val reminders = Reminders(app, repo, clock, prefs, settings)
    val service = ScheduleService(
        repo = repo,
        busySource = NoBusyTime,
        clock = clock,
        settingsProvider = settings,
        listener = ChangeListener { reminders.rearm(); widget.update() },
    )
    /** Built on first use: the service above reports changes to it, and it reads the service. */
    val widget: WidgetRefresh by lazy { WidgetRefresh(app, service, clock) }
    val assistant = Assistant(service, Parser(), clock, unrecognised = FileSentenceLog(app, clock))
    val calendarImport = CalendarImport(repo, service, clock)
}

class SchedApp : Application() {
    lateinit var graph: Graph
    override fun onCreate() {
        super.onCreate()
        graph = Graph(this)
    }
}
