package com.tvclean.app.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "saved_tvs")
data class SavedTvEntity(
    @PrimaryKey val host: String,
    val lastConnectPort: Int,
    val modelName: String,
    val manufacturer: String,
    val androidVersion: String,
    val lastConnectedEpochMs: Long
)

@Entity(tableName = "operation_logs")
data class OperationLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val tvHost: String,
    val category: String,
    val summary: String,
    val adbCommand: String,
    val succeeded: Boolean,
    val outputSnippet: String,
    val undoCommandHint: String?,
    val timestampEpochMs: Long
)

@Dao
interface SavedTvDao {
    @Query("SELECT * FROM saved_tvs ORDER BY lastConnectedEpochMs DESC")
    fun observeAll(): Flow<List<SavedTvEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(tv: SavedTvEntity)

    @Query("DELETE FROM saved_tvs WHERE host = :host")
    suspend fun deleteByHost(host: String)
}

@Dao
interface OperationLogDao {
    @Query("SELECT * FROM operation_logs ORDER BY timestampEpochMs DESC LIMIT 200")
    fun observeRecent(): Flow<List<OperationLogEntity>>

    @Insert
    suspend fun insert(entry: OperationLogEntity)

    @Query("DELETE FROM operation_logs")
    suspend fun clearAll()
}

@Database(
    entities = [SavedTvEntity::class, OperationLogEntity::class],
    version = 1,
    exportSchema = false
)
abstract class TvCleanDatabase : RoomDatabase() {
    abstract fun savedTvDao(): SavedTvDao
    abstract fun operationLogDao(): OperationLogDao

    companion object {
        @Volatile
        private var instance: TvCleanDatabase? = null

        fun getInstance(context: Context): TvCleanDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    TvCleanDatabase::class.java,
                    "tvclean.db"
                ).build().also { instance = it }
            }
        }
    }
}
