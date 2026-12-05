package com.example.monitor

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.content.ContextCompat
import com.example.data.local.AppDatabase
import com.example.data.local.UserPreferencesRepository
import com.example.data.repository.GamingRepository
import com.example.data.usage.LimitStatus
import com.example.data.usage.UsageStatsReader
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class GameMonitorService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var monitorJob: Job? = null
    private lateinit var repository: GamingRepository

    override fun onCreate() {
        super.onCreate()
        val db = AppDatabase.getInstance(applicationContext)
        val prefs = UserPreferencesRepository(applicationContext)
        val reader = UsageStatsReader(applicationContext)
        repository = GamingRepository(reader, db.gameSessionDao(), prefs)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }

        val initialNotification = LimitNotificationHelper.buildMonitorNotification(
            context = this,
            playedMillis = 0L,
            limitMinutes = 60
        )

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                LimitNotificationHelper.NOTIF_ID_MONITOR,
                initialNotification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(LimitNotificationHelper.NOTIF_ID_MONITOR, initialNotification)
        }

        startMonitoringLoop()
        return START_STICKY
    }

    private fun startMonitoringLoop() {
        monitorJob?.cancel()
        monitorJob = serviceScope.launch {
            while (isActive) {
                runCatching {
                    val settings = repository.getCurrentSettings()
                    if (!settings.backgroundGuardEnabled) {
                        stopSelf()
                        return@launch
                    }

                    val now = System.currentTimeMillis()
                    val (todayStart, todayEnd) = UsageStatsReader.dayBoundsForOffset(0, now)
                    val todayKey = UsageStatsReader.dateKeyForMillis(todayStart)

                    val apps = repository.getInstalledApps(settings)
                    val trackedMap = apps.filter { it.isTracked }.associate { it.packageName to it.appName }
                    val usagePeriods = UsageStatsReader(applicationContext).queryPlayPeriodsForRange(
                        dayStartMillis = todayStart,
                        dayEndMillis = todayEnd,
                        trackedPackages = trackedMap,
                        isToday = true,
                        nowMillis = now
                    )

                    val manualToday = AppDatabase.getInstance(applicationContext)
                        .gameSessionDao()
                        .getSessionsForDate(todayKey)
                    val totalPlayedMillis = usagePeriods.sumOf { it.durationMillis } +
                        manualToday.sumOf { (it.endTimeMillis - it.startTimeMillis).coerceAtLeast(0L) }

                    // Update persistent foreground monitor notification
                    val notif = LimitNotificationHelper.buildMonitorNotification(
                        context = applicationContext,
                        playedMillis = totalPlayedMillis,
                        limitMinutes = settings.dailyLimitMinutes
                    )
                    val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? android.app.NotificationManager
                    nm?.notify(LimitNotificationHelper.NOTIF_ID_MONITOR, notif)

                    val status = GamingRepository.evaluateLimitStatus(
                        playedMillis = totalPlayedMillis,
                        limitMinutes = settings.dailyLimitMinutes,
                        earlyWarningPercent = settings.earlyWarningPercent
                    )

                    val alreadyLevelToday = if (settings.lastWarnedDateKey == todayKey) {
                        settings.lastWarnedLevel
                    } else {
                        0
                    }

                    when (status) {
                        LimitStatus.EXCEEDED -> {
                            if (alreadyLevelToday < 2) {
                                LimitNotificationHelper.postExceededWarning(
                                    context = applicationContext,
                                    playedMillis = totalPlayedMillis,
                                    limitMinutes = settings.dailyLimitMinutes,
                                    vibrate = settings.vibrationAlertEnabled
                                )
                                repository.updateWarningState(todayKey, 2)
                            }
                        }
                        LimitStatus.APPROACHING -> {
                            if (alreadyLevelToday < 1) {
                                val limitMillis = (settings.dailyLimitMinutes * 60_000L).coerceAtLeast(1L)
                                val pct = ((totalPlayedMillis * 100L) / limitMillis).toInt().coerceIn(1, 99)
                                LimitNotificationHelper.postApproachingWarning(
                                    context = applicationContext,
                                    playedMillis = totalPlayedMillis,
                                    limitMinutes = settings.dailyLimitMinutes,
                                    percentUsed = pct,
                                    vibrate = settings.vibrationAlertEnabled
                                )
                                repository.updateWarningState(todayKey, 1)
                            }
                        }
                        LimitStatus.SAFE -> Unit
                    }
                }
                delay(POLL_INTERVAL_MS)
            }
        }
    }

    override fun onDestroy() {
        monitorJob?.cancel()
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        private const val POLL_INTERVAL_MS = 20_000L
        private const val ACTION_STOP = "com.example.monitor.ACTION_STOP"

        fun start(context: Context) {
            val intent = Intent(context, GameMonitorService::class.java)
            runCatching {
                ContextCompat.startForegroundService(context, intent)
            }
        }

        fun stop(context: Context) {
            val intent = Intent(context, GameMonitorService::class.java).apply {
                action = ACTION_STOP
            }
            runCatching {
                context.stopService(intent)
            }
        }
    }
}
