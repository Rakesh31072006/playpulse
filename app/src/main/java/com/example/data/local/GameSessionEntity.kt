package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "game_sessions")
data class GameSessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val packageName: String,
    val gameName: String,
    val startTimeMillis: Long,
    val endTimeMillis: Long,
    val dateKey: String,
    val source: String
)
