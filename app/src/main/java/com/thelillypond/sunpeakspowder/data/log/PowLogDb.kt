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
) {
    val isVideo get() = mediaType == MEDIA_VIDEO

    companion object {
        const val MEDIA_PHOTO = "PHOTO"
        const val MEDIA_VIDEO = "VIDEO"
    }
}

@Dao
interface PowLogDao {
    /** Newest day first, newest entry first within the day; callers group by dateKey. */
    @Query("SELECT * FROM pow_log ORDER BY dateKey DESC, timestamp DESC")
    fun observeAll(): Flow<List<PowLogEntry>>

    @Insert
    suspend fun insert(entry: PowLogEntry): Long

    @Delete
    suspend fun delete(entry: PowLogEntry)
}

@Database(entities = [PowLogEntry::class], version = 1, exportSchema = false)
abstract class PowLogDatabase : RoomDatabase() {
    abstract fun dao(): PowLogDao

    companion object {
        @Volatile private var instance: PowLogDatabase? = null

        fun get(context: Context): PowLogDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(context.applicationContext, PowLogDatabase::class.java, "pow_log.db")
                .build().also { instance = it }
        }
    }
}
