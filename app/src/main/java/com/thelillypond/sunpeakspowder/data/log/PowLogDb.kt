package com.thelillypond.sunpeakspowder.data.log

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Delete
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "pow_log")
data class PowLogEntry(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** Local date, YYYY-MM-DD. */
    val dateKey: String,
    val timestamp: Long,
    /** file:// URI of a copy in app-private storage (never expires). */
    val mediaUri: String,
    /** "PHOTO" or "VIDEO" */
    val mediaType: String,
    val caption: String? = null,
    val authorName: String = "Me",
    val snowCmSnapshot: Double,
    val tempSnapshot: Double,
    val powderTierName: String,
    /** "LOCAL_ONLY" for now; reserved for future crew sync. */
    val syncStatus: String = "LOCAL_ONLY",
    val zoneTag: String? = null,
    val vibeTag: String? = null,
) {
    val isVideo get() = mediaType == MEDIA_VIDEO

    companion object {
        const val MEDIA_PHOTO = "PHOTO"
        const val MEDIA_VIDEO = "VIDEO"
    }
}

/** Optional custom title for one ski day (trip). Trips are otherwise derived from entries by local day. */
@Entity(tableName = "pow_trips")
data class PowTrip(
    @PrimaryKey val dayKey: String,
    val customTitle: String? = null,
)

@Dao
interface PowLogDao {
    @Query("SELECT * FROM pow_trips")
    fun observeTrips(): Flow<List<PowTrip>>

    @Insert(onConflict = androidx.room.OnConflictStrategy.REPLACE)
    suspend fun upsertTrip(trip: PowTrip)

    @Query("DELETE FROM pow_trips WHERE dayKey = :dayKey")
    suspend fun deleteTrip(dayKey: String)

    /** Newest day first, newest entry first within the day; callers group by dateKey. */
    @Query("SELECT * FROM pow_log ORDER BY dateKey DESC, timestamp DESC")
    fun observeAll(): Flow<List<PowLogEntry>>

    @Insert
    suspend fun insert(entry: PowLogEntry): Long

    @Delete
    suspend fun delete(entry: PowLogEntry)
}

val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE pow_log ADD COLUMN zoneTag TEXT")
        db.execSQL("ALTER TABLE pow_log ADD COLUMN vibeTag TEXT")
    }
}

val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS pow_trips (dayKey TEXT NOT NULL PRIMARY KEY, customTitle TEXT)")
    }
}

@Database(entities = [PowLogEntry::class, PowTrip::class], version = 3, exportSchema = false)
abstract class PowLogDatabase : RoomDatabase() {
    abstract fun dao(): PowLogDao

    companion object {
        @Volatile private var instance: PowLogDatabase? = null

        fun get(context: Context): PowLogDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(context.applicationContext, PowLogDatabase::class.java, "pow_log.db")
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                .build().also { instance = it }
        }
    }
}
