package sched.core

import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalDateTime
import java.time.LocalTime

// ---- Small interfaces; the app provides real versions, tests use the fakes below. ----

fun interface Clock { fun now(): LocalDateTime }

object SystemClock : Clock { override fun now(): LocalDateTime = LocalDateTime.now() }
class FixedClock(var current: LocalDateTime) : Clock { override fun now() = current }

interface ItemRepository {
    fun all(): List<Item>
    fun get(id: Long): Item?
    /** id == 0 inserts; otherwise upserts under the given id. Returns the stored item. */
    fun save(item: Item): Item
    fun delete(id: Long)
}

/** External busy time (e.g. Android Calendar Provider events). Read-only. */
fun interface BusyTimeSource { fun busy(window: TimeRange): List<TimeRange> }
object NoBusyTime : BusyTimeSource { override fun busy(window: TimeRange) = emptyList<TimeRange>() }

/** Called after every committed change or undo: the app syncs the calendar and rebuilds alarms here. */
fun interface ChangeListener { fun onChanged(changes: List<Change>) }

class InMemoryItemRepository : ItemRepository {
    private val items = LinkedHashMap<Long, Item>()
    private var nextId = 1L
    override fun all() = items.values.toList()
    override fun get(id: Long) = items[id]
    override fun save(item: Item): Item {
        val stored = if (item.id == 0L) item.copy(id = nextId++) else item
        items[stored.id] = stored
        if (stored.id >= nextId) nextId = stored.id + 1
        return stored
    }
    override fun delete(id: Long) { items.remove(id) }
}

// ---- Settings ----

/** A recurring weekly blocked period, e.g. sleep. If `to` <= `from` it runs past midnight. */
data class WeeklyBlock(
    val days: Set<DayOfWeek>,
    val from: LocalTime,
    val to: LocalTime,
    val label: String = "",
) {
    fun rangesIn(window: TimeRange): List<TimeRange> {
        val out = ArrayList<TimeRange>()
        var d = window.start.toLocalDate().minusDays(1)
        val last = window.end.toLocalDate()
        while (!d.isAfter(last)) {
            if (d.dayOfWeek in days) {
                val e = if (to.isAfter(from)) d.atTime(to) else d.plusDays(1).atTime(to)
                out.add(TimeRange(d.atTime(from), e))
            }
            d = d.plusDays(1)
        }
        return out
    }
}

data class Settings(
    /** Sleep and any other unavailable periods. */
    val blocked: List<WeeklyBlock> = listOf(
        WeeklyBlock(DayOfWeek.values().toSet(), LocalTime.of(23, 0), LocalTime.of(7, 0), "Sleep")
    ),
    /** Free gap kept around existing items when placing tasks. */
    val buffer: Duration = Duration.ofMinutes(10),
    /** Max scheduled time per day; protects free time. */
    val dailyCap: Duration = Duration.ofHours(8),
    val granularityMinutes: Int = 15,
    /** Never propose a start sooner than this after "now". */
    val minLeadMinutes: Int = 15,
    val defaultHorizon: Duration = Duration.ofHours(24),
    val extendedHorizon: Duration = Duration.ofDays(7),
    /** For deadline tasks the search runs up to the deadline, but at most this far. */
    val maxDeadlineSearch: Duration = Duration.ofDays(30),
    val defaultAppointment: Duration = Duration.ofMinutes(60),
    /** Length given to a task when the person did not say one. Fixed on purpose: never asked, never a setting. */
    val defaultTask: Duration = Duration.ofMinutes(15),
    val appointmentReminderMinutes: Int = 10,
    val deadlineWarning: Duration = Duration.ofHours(2),
    val quietFrom: LocalTime? = LocalTime.of(22, 0),
    val quietTo: LocalTime? = LocalTime.of(8, 0),
    /** Optional one follow-up reminder after the first (null = off). */
    val followUpMinutes: Int? = null,
    val snoozeMinutes: List<Int> = listOf(5, 10, 30),
)
