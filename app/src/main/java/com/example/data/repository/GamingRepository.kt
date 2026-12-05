package com.example.data.repository

import com.example.data.local.GameSessionDao
import com.example.data.local.GameSessionEntity
import com.example.data.local.LimitSettings
import com.example.data.local.UserPreferencesRepository
import com.example.data.usage.DailyGameSummary
import com.example.data.usage.GameBreakdownItem
import com.example.data.usage.GamePlayPeriod
import com.example.data.usage.InstalledAppInfo
import com.example.data.usage.LimitStatus
import com.example.data.usage.SessionSource
import com.example.data.usage.UsageStatsReader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class GamingRepository(
    private val usageStatsReader: UsageStatsReader,
    private val sessionDao: GameSessionDao,
    private val prefsRepo: UserPreferencesRepository
) {
    val settingsFlow: Flow<LimitSettings> = prefsRepo.settingsFlow

    fun observeManualSessionsLast7Days(): Flow<List<GameSessionEntity>> {
        val (sevenDaysStart, _) = UsageStatsReader.dayBoundsForOffset(6)
        val startDateKey = UsageStatsReader.dateKeyForMillis(sevenDaysStart)
        return sessionDao.observeSessionsSince(startDateKey)
    }

    fun hasUsageStatsPermission(): Boolean = usageStatsReader.hasUsageStatsPermission()

    suspend fun getInstalledApps(settings: LimitSettings): List<InstalledAppInfo> =
        withContext(Dispatchers.IO) {
            usageStatsReader.getInstalledApps(settings)
        }

    suspend fun loadWeeklySummaries(
        settings: LimitSettings,
        installedApps: List<InstalledAppInfo>,
        manualSessions: List<GameSessionEntity>,
        nowMillis: Long = System.currentTimeMillis()
    ): List<DailyGameSummary> = withContext(Dispatchers.IO) {
        val trackedMap = installedApps
            .filter { it.isTracked }
            .associate { it.packageName to it.appName }

        val manualByDate = manualSessions.groupBy { it.dateKey }
        val dayLabelFormat = SimpleDateFormat("MMM d", Locale.getDefault())
        val dowFormat = SimpleDateFormat("EEE", Locale.getDefault())

        // Build 7 days ordered oldest -> today (6 downTo 0)
        (6 downTo 0).map { offset ->
            val (dayStart, dayEnd) = UsageStatsReader.dayBoundsForOffset(offset, nowMillis)
            val dateKey = UsageStatsReader.dateKeyForMillis(dayStart)
            val isToday = offset == 0

            val usagePeriods = usageStatsReader.queryPlayPeriodsForRange(
                dayStartMillis = dayStart,
                dayEndMillis = dayEnd,
                trackedPackages = trackedMap,
                isToday = isToday,
                nowMillis = nowMillis
            )

            val savedPeriods = (manualByDate[dateKey] ?: emptyList()).map { entity ->
                val src = if (entity.source == SessionSource.LIVE_TIMER.name) {
                    SessionSource.LIVE_TIMER
                } else {
                    SessionSource.MANUAL_LOG
                }
                GamePlayPeriod(
                    id = "db_${entity.id}",
                    packageName = entity.packageName,
                    gameName = entity.gameName,
                    startTimeMillis = entity.startTimeMillis,
                    endTimeMillis = entity.endTimeMillis,
                    source = src,
                    isOngoing = false,
                    dbId = entity.id
                )
            }

            val allPeriods = (usagePeriods + savedPeriods)
                .sortedByDescending { it.startTimeMillis }

            val totalMillis = allPeriods.sumOf { it.durationMillis }
            val breakdown = allPeriods
                .groupBy { it.gameName }
                .map { (name, periods) ->
                    GameBreakdownItem(
                        packageName = periods.first().packageName,
                        gameName = name,
                        totalMillis = periods.sumOf { it.durationMillis },
                        sessionCount = periods.size
                    )
                }
                .sortedByDescending { it.totalMillis }

            DailyGameSummary(
                dateKey = dateKey,
                dateLabel = if (isToday) "Today" else dayLabelFormat.format(Date(dayStart)),
                dayOfWeekShort = if (isToday) "Today" else dowFormat.format(Date(dayStart)),
                totalDurationMillis = totalMillis,
                periods = allPeriods,
                perGameTotals = breakdown
            )
        }
    }

    suspend fun saveSession(
        packageName: String,
        gameName: String,
        startTimeMillis: Long,
        endTimeMillis: Long,
        source: SessionSource
    ) {
        if (endTimeMillis <= startTimeMillis) return
        val dateKey = UsageStatsReader.dateKeyForMillis(startTimeMillis)
        sessionDao.insertSession(
            GameSessionEntity(
                packageName = packageName,
                gameName = gameName,
                startTimeMillis = startTimeMillis,
                endTimeMillis = endTimeMillis,
                dateKey = dateKey,
                source = source.name
            )
        )
    }

    suspend fun deleteManualSession(dbId: Long) {
        sessionDao.deleteSessionById(dbId)
    }

    suspend fun setDailyLimitMinutes(minutes: Int) = prefsRepo.setDailyLimitMinutes(minutes)
    suspend fun setEarlyWarningPercent(percent: Int) = prefsRepo.setEarlyWarningPercent(percent)
    suspend fun setBackgroundGuardEnabled(enabled: Boolean) = prefsRepo.setBackgroundGuardEnabled(enabled)
    suspend fun setVibrationAlertEnabled(enabled: Boolean) = prefsRepo.setVibrationAlertEnabled(enabled)
    suspend fun setInAppPopupEnabled(enabled: Boolean) = prefsRepo.setInAppPopupEnabled(enabled)

    suspend fun setAppTracked(packageName: String, isDefaultGame: Boolean, tracked: Boolean) =
        prefsRepo.setAppTracked(packageName, isDefaultGame, tracked)

    suspend fun getCurrentSettings(): LimitSettings = prefsRepo.getCurrentSettings()

    suspend fun updateWarningState(dateKey: String, level: Int) =
        prefsRepo.updateWarningState(dateKey, level)

    companion object {
        fun evaluateLimitStatus(
            playedMillis: Long,
            limitMinutes: Int,
            earlyWarningPercent: Int
        ): LimitStatus {
            val limitMillis = limitMinutes.toLong() * 60_000L
            if (limitMillis <= 0L) return LimitStatus.SAFE
            if (playedMillis >= limitMillis) return LimitStatus.EXCEEDED
            if (earlyWarningPercent > 0) {
                val thresholdMillis = (limitMillis * earlyWarningPercent) / 100L
                if (playedMillis >= thresholdMillis) return LimitStatus.APPROACHING
            }
            return LimitStatus.SAFE
        }
    }
}
