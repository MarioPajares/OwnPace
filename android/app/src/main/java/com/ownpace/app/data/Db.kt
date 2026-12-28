package com.ownpace.app.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "logs")
data class RunLog(
    @PrimaryKey val workoutId: String,
    val meters: Int,
    val seconds: Int,
    val effort: Int,
    val note: String,
    // Only on activities imported from a .fit
    val startedAt: Long? = null,
    val avgHeartRate: Int? = null,
    val maxHeartRate: Int? = null,
    val ascent: Int? = null,
    val laps: String? = null,
)

@Entity(tableName = "moves")
data class Move(@PrimaryKey val workoutId: String, val newDate: String)

@Dao
interface RunDao {
    @Query("SELECT * FROM logs") fun logs(): Flow<List<RunLog>>
    @Query("SELECT * FROM moves") fun moves(): Flow<List<Move>>
    @Upsert suspend fun save(log: RunLog)
    @Upsert suspend fun save(move: Move)
    @Upsert suspend fun saveMoves(moves: List<Move>)
    @Query("DELETE FROM logs WHERE workoutId = :id") suspend fun deleteLog(id: String)
}

@Database(entities = [RunLog::class, Move::class], version = 1, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
    abstract fun dao(): RunDao

    companion object {
        fun create(context: Context): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, "ownpace.db").build()
    }
}
