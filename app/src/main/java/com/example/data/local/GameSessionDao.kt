package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface GameSessionDao {
    @Query("SELECT * FROM game_sessions WHERE dateKey >= :startDateKey ORDER BY startTimeMillis DESC")
    fun observeSessionsSince(startDateKey: String): Flow<List<GameSessionEntity>>

    @Query("SELECT * FROM game_sessions WHERE dateKey = :dateKey ORDER BY startTimeMillis DESC")
    suspend fun getSessionsForDate(dateKey: String): List<GameSessionEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSession(session: GameSessionEntity): Long

    @Query("DELETE FROM game_sessions WHERE id = :id")
    suspend fun deleteSessionById(id: Long)
}
