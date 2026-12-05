package com.example.data.usage

import android.graphics.drawable.Drawable

enum class SessionSource {
    DEVICE_USAGE,
    LIVE_TIMER,
    MANUAL_LOG
}

enum class LimitStatus {
    SAFE,
    APPROACHING,
    EXCEEDED
}

data class InstalledAppInfo(
    val packageName: String,
    val appName: String,
    val isSystemGame: Boolean,
    val isTracked: Boolean,
    val icon: Drawable? = null
)

data class GamePlayPeriod(
    val id: String,
    val packageName: String,
    val gameName: String,
    val startTimeMillis: Long,
    val endTimeMillis: Long,
    val source: SessionSource,
    val isOngoing: Boolean = false,
    val dbId: Long? = null
) {
    val durationMillis: Long
        get() = (endTimeMillis - startTimeMillis).coerceAtLeast(0L)
}

data class GameBreakdownItem(
    val packageName: String,
    val gameName: String,
    val totalMillis: Long,
    val sessionCount: Int
)

data class DailyGameSummary(
    val dateKey: String,
    val dateLabel: String,
    val dayOfWeekShort: String,
    val totalDurationMillis: Long,
    val periods: List<GamePlayPeriod>,
    val perGameTotals: List<GameBreakdownItem>
)
