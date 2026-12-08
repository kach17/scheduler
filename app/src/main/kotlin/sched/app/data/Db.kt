package sched.app.data

import android.content.Context
import androidx.room.*
import sched.app.logic.Codec
import sched.core.*

@Entity(tableName = "items")
data class ItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val kind: String,
    val title: String,
    val description: String?,
    val start: String?,
    val end: String?,
    val estimateMin: Long?,
    val deadline: String?,
    val earliestStart: String?,
    val status: String,
    val doneDates: String,
    val skippedDates: String,
    val missedAcknowledged: Boolean,
    val recFreq: String?,
    val recInterval: Int,
    val recDays: String,
    val reminders: String,
    val calendarEventId: Long?,
    val created: String,
    val modified: String,
)

@Dao
interface ItemDao {
    @Query("SELECT * FROM items") fun all(): List<ItemEntity>
    @Query("SELECT * FROM items WHERE id = :id") fun get(id: Long): ItemEntity?
    @Insert(onConflict = OnConflictStrategy.REPLACE) fun upsert(e: ItemEntity): Long
    @Query("DELETE FROM items WHERE id = :id") fun delete(id: Long)
}

@Database(entities = [ItemEntity::class], version = 2, exportSchema = false)
abstract class AppDb : RoomDatabase() {
    abstract fun items(): ItemDao

    companion object {
        fun open(context: Context): AppDb =
            Room.databaseBuilder(context.applicationContext, AppDb::class.java, "scheduler.db").addMigrations(MIGRATION_1_2).build()

        /** v2: skipped occurrences of recurring items. */
        val MIGRATION_1_2 = object : androidx.room.migration.Migration(1, 2) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE items ADD COLUMN skippedDates TEXT NOT NULL DEFAULT ''")
            }
        }
    }
}

fun Item.toEntity() = ItemEntity(
    id = id, kind = kind.name, title = title, description = description,
    start = Codec.dt(start), end = Codec.dt(end), estimateMin = Codec.minutes(estimate),
    deadline = Codec.dt(deadline), earliestStart = Codec.dt(earliestStart),
    status = status.name, doneDates = Codec.dates(doneDates), skippedDates = Codec.dates(skippedDates), missedAcknowledged = missedAcknowledged,
    recFreq = recurrence?.freq?.name, recInterval = recurrence?.interval ?: 1,
    recDays = Codec.weekdays(recurrence?.weekdays ?: emptySet()),
    reminders = Codec.reminders(reminders), calendarEventId = calendarEventId,
    created = created.toString(), modified = modified.toString(),
)

fun ItemEntity.toItem() = Item(
    id = id, kind = Kind.valueOf(kind), title = title, description = description,
    start = Codec.dt(start), end = Codec.dt(end), estimate = Codec.minutes(estimateMin),
    deadline = Codec.dt(deadline), earliestStart = Codec.dt(earliestStart),
    status = Status.valueOf(status), doneDates = Codec.dates(doneDates), skippedDates = Codec.dates(skippedDates), missedAcknowledged = missedAcknowledged,
    recurrence = recFreq?.let { Recurrence(Freq.valueOf(it), recInterval, Codec.weekdays(recDays)) },
    reminders = Codec.reminders(reminders), calendarEventId = calendarEventId,
    created = Codec.dt(created)!!, modified = Codec.dt(modified)!!,
)

/** Blocking, like the core's ItemRepository contract. Callers run it off the main thread. */
class RoomItemRepository(private val dao: ItemDao) : ItemRepository {
    override fun all() = dao.all().map { it.toItem() }
    override fun get(id: Long) = dao.get(id)?.toItem()
    override fun save(item: Item): Item {
        val newId = dao.upsert(item.toEntity())
        return if (item.id == 0L) item.copy(id = newId) else item
    }
    override fun delete(id: Long) = dao.delete(id)
}
