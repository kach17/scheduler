package sched.app.presentation

import sched.app.logic.IcsEvent
import sched.app.logic.IcsImport
import sched.core.*
import java.time.ZoneId

/** A calendar file that has been read but not yet added. */
data class ImportPreview(val fileName: String, val fresh: List<IcsEvent>, val duplicates: Int)

/** Reads an .ics text, says what is new, and adds it as one undoable change. File reading stays on Android's side. */
class CalendarImport(
    private val repo: ItemRepository,
    private val service: ScheduleService,
    private val clock: Clock,
    private val zone: () -> ZoneId = { ZoneId.systemDefault() },
) {
    fun preview(fileName: String, text: String): ImportPreview {
        val (fresh, duplicates) = IcsImport.split(IcsImport.parse(text, zone()), repo.all(), clock.now())
        return ImportPreview(fileName, fresh, duplicates)
    }

    fun add(p: ImportPreview): Outcome.Applied? {
        if (p.fresh.isEmpty()) return null
        val now = clock.now()
        return service.addAll(p.fresh.map { IcsImport.toItem(it, now) }, Texts.imported(p.fresh.size, p.fileName))
    }
}
