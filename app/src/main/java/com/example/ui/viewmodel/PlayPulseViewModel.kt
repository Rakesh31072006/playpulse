package com.example.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.AppDatabase
import com.example.data.local.GameSessionEntity
import com.example.data.local.LimitSettings
import com.example.data.local.UserPreferencesRepository
import com.example.data.repository.GamingRepository
import com.example.data.usage.DailyGameSummary
import com.example.data.usage.GameBreakdownItem
import com.example.data.usage.GamePlayPeriod
import com.example.data.usage.InstalledAppInfo
import com.example.data.usage.LimitStatus
import com.example.data.usage.SessionSource
import com.example.data.usage.UsageStatsReader
import com.example.monitor.GameMonitorService
import com.example.monitor.LimitNotificationHelper
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

enum class PlayPulseTab {
    TODAY,
    TRENDS,
    LIMITS
}

data class ActiveLiveTimer(
    val gameName: String,
    val packageName: String,
    val startTimeMillis: Long,
    val elapsedMillis: Long = 0L
)

data class BreakTimerState(
    val isRunning: Boolean = false,
    val remainingSeconds: Int = 600
)

data class PlayPulseUiState(
    val selectedTab: PlayPulseTab = PlayPulseTab.TODAY,
    val isLoading: Boolean = true,
    val hasUsagePermission: Boolean = false,
    val hasNotificationPermission: Boolean = true,
    val settings: LimitSettings = LimitSettings(),
    val installedApps: List<InstalledAppInfo> = emptyList(),
    val appSearchQuery: String = "",
    val weeklySummaries: List<DailyGameSummary> = emptyList(),
    val selectedHistoryIndex: Int = 6,
    val activeLiveTimer: ActiveLiveTimer? = null,
    val breakTimer: BreakTimerState = BreakTimerState(),
    val showWarningDialog: Boolean = false,
    val warningDialogDismissedForToday: Boolean = false,
    val showLogSessionDialog: Boolean = false
) {
    val todayBaseSummary: DailyGameSummary?
        get() = weeklySummaries.lastOrNull()

    val todayTotalMillis: Long
        get() = (todayBaseSummary?.totalDurationMillis ?: 0L) + (activeLiveTimer?.elapsedMillis ?: 0L)

    val todayPeriods: List<GamePlayPeriod>
        get() {
            val base = todayBaseSummary?.periods ?: emptyList()
            val live = activeLiveTimer?.let { timer ->
                listOf(
                    GamePlayPeriod(
                        id = "live_active",
                        packageName = timer.packageName,
                        gameName = timer.gameName,
                        startTimeMillis = timer.startTimeMillis,
                        endTimeMillis = timer.startTimeMillis + timer.elapsedMillis,
                        source = SessionSource.LIVE_TIMER,
                        isOngoing = true
                    )
                )
            } ?: emptyList()
            return live + base
        }

    val todayBreakdown: List<GameBreakdownItem>
        get() {
            val periods = todayPeriods
            return periods
                .groupBy { it.gameName }
                .map { (name, list) ->
                    GameBreakdownItem(
                        packageName = list.first().packageName,
                        gameName = name,
                        totalMillis = list.sumOf { it.durationMillis },
                        sessionCount = list.size
                    )
                }
                .sortedByDescending { it.totalMillis }
        }

    val todayLimitStatus: LimitStatus
        get() = GamingRepository.evaluateLimitStatus(
            playedMillis = todayTotalMillis,
            limitMinutes = settings.dailyLimitMinutes,
            earlyWarningPercent = settings.earlyWarningPercent
        )

    val limitMillis: Long
        get() = settings.dailyLimitMinutes.toLong() * 60_000L

    val progressFraction: Float
        get() {
            val limit = limitMillis
            if (limit <= 0L) return 0f
            return (todayTotalMillis.toFloat() / limit.toFloat()).coerceAtLeast(0f)
        }

    val filteredApps: List<InstalledAppInfo>
        get() {
            val q = appSearchQuery.trim().lowercase()
            return if (q.isEmpty()) installedApps
            else installedApps.filter {
                it.appName.lowercase().contains(q) || it.packageName.lowercase().contains(q)
            }
        }
}

class PlayPulseViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    private val usageReader = UsageStatsReader(appContext)
    private val database = AppDatabase.getInstance(appContext)
    private val prefsRepo = UserPreferencesRepository(appContext)
    private val repository = GamingRepository(usageReader, database.gameSessionDao(), prefsRepo)

    private val _uiState = MutableStateFlow(PlayPulseUiState())
    val uiState: StateFlow<PlayPulseUiState> = _uiState.asStateFlow()

    private var latestSettings = LimitSettings()
    private var latestManualSessions: List<GameSessionEntity> = emptyList()
    private var cachedInstalledApps: List<InstalledAppInfo> = emptyList()

    private var liveTimerJob: Job? = null
    private var breakTimerJob: Job? = null

    init {
        observeData()
        startForegroundPollingWhileOpen()
    }

    private fun observeData() {
        viewModelScope.launch {
            combine(
                repository.settingsFlow,
                repository.observeManualSessionsLast7Days()
            ) { settings, manualSessions ->
                settings to manualSessions
            }.collect { (settings, manualSessions) ->
                latestSettings = settings
                latestManualSessions = manualSessions
                cachedInstalledApps = repository.getInstalledApps(settings)
                refreshUsageData()
                syncMonitorServiceState(settings)
            }
        }
    }

    private fun startForegroundPollingWhileOpen() {
        viewModelScope.launch {
            while (isActive) {
                delay(15_000L)
                refreshUsageData()
            }
        }
    }

    fun refreshPermissionsAndData() {
        viewModelScope.launch {
            cachedInstalledApps = repository.getInstalledApps(latestSettings)
            refreshUsageData()
            syncMonitorServiceState(latestSettings)
        }
    }

    private suspend fun refreshUsageData() {
        val hasUsage = repository.hasUsageStatsPermission()
        val hasNotif = LimitNotificationHelper.hasNotificationPermission(appContext)
        val summaries = repository.loadWeeklySummaries(
            settings = latestSettings,
            installedApps = cachedInstalledApps,
            manualSessions = latestManualSessions
        )

        _uiState.update { current ->
            val updated = current.copy(
                isLoading = false,
                hasUsagePermission = hasUsage,
                hasNotificationPermission = hasNotif,
                settings = latestSettings,
                installedApps = cachedInstalledApps,
                weeklySummaries = summaries
            )
            val shouldAutoPopup = updated.todayLimitStatus == LimitStatus.EXCEEDED &&
                latestSettings.inAppPopupEnabled &&
                !current.warningDialogDismissedForToday
            updated.copy(
                showWarningDialog = current.showWarningDialog || shouldAutoPopup
            )
        }

        evaluateAndNotifyIfNeeded()
    }

    private suspend fun evaluateAndNotifyIfNeeded() {
        val state = _uiState.value
        val todayKey = state.todayBaseSummary?.dateKey ?: return
        val totalPlayed = state.todayTotalMillis
        val status = state.todayLimitStatus
        val alreadyWarnedLevel = if (latestSettings.lastWarnedDateKey == todayKey) {
            latestSettings.lastWarnedLevel
        } else {
            0
        }

        when (status) {
            LimitStatus.EXCEEDED -> {
                if (alreadyWarnedLevel < 2) {
                    LimitNotificationHelper.postExceededWarning(
                        context = appContext,
                        playedMillis = totalPlayed,
                        limitMinutes = latestSettings.dailyLimitMinutes,
                        vibrate = latestSettings.vibrationAlertEnabled
                    )
                    repository.updateWarningState(todayKey, 2)
                }
            }
            LimitStatus.APPROACHING -> {
                if (alreadyWarnedLevel < 1) {
                    val limitMs = (latestSettings.dailyLimitMinutes * 60_000L).coerceAtLeast(1L)
                    val pct = ((totalPlayed * 100L) / limitMs).toInt().coerceIn(1, 99)
                    LimitNotificationHelper.postApproachingWarning(
                        context = appContext,
                        playedMillis = totalPlayed,
                        limitMinutes = latestSettings.dailyLimitMinutes,
                        percentUsed = pct,
                        vibrate = latestSettings.vibrationAlertEnabled
                    )
                    repository.updateWarningState(todayKey, 1)
                }
            }
            LimitStatus.SAFE -> Unit
        }
    }

    private fun syncMonitorServiceState(settings: LimitSettings) {
        if (settings.backgroundGuardEnabled && repository.hasUsageStatsPermission()) {
            GameMonitorService.start(appContext)
        } else {
            GameMonitorService.stop(appContext)
        }
    }

    fun selectTab(tab: PlayPulseTab) {
        _uiState.update { it.copy(selectedTab = tab) }
    }

    fun selectHistoryDay(index: Int) {
        _uiState.update { it.copy(selectedHistoryIndex = index.coerceIn(0, 6)) }
    }

    fun updateAppSearchQuery(query: String) {
        _uiState.update { it.copy(appSearchQuery = query) }
    }

    fun startLiveTimer(gameName: String = "Active Game Session", packageName: String = "manual.live.timer") {
        if (_uiState.value.activeLiveTimer != null) return
        val startMillis = System.currentTimeMillis()
        _uiState.update {
            it.copy(
                activeLiveTimer = ActiveLiveTimer(
                    gameName = gameName,
                    packageName = packageName,
                    startTimeMillis = startMillis,
                    elapsedMillis = 0L
                )
            )
        }
        liveTimerJob?.cancel()
        liveTimerJob = viewModelScope.launch {
            while (isActive) {
                delay(1_000L)
                val now = System.currentTimeMillis()
                _uiState.update { state ->
                    val active = state.activeLiveTimer ?: return@update state
                    val updated = state.copy(
                        activeLiveTimer = active.copy(elapsedMillis = (now - active.startTimeMillis).coerceAtLeast(0L))
                    )
                    val exceededNow = updated.todayLimitStatus == LimitStatus.EXCEEDED &&
                        latestSettings.inAppPopupEnabled &&
                        !updated.warningDialogDismissedForToday
                    updated.copy(showWarningDialog = updated.showWarningDialog || exceededNow)
                }
                evaluateAndNotifyIfNeeded()
            }
        }
    }

    fun stopAndSaveLiveTimer() {
        liveTimerJob?.cancel()
        liveTimerJob = null
        val active = _uiState.value.activeLiveTimer ?: return
        val endMillis = System.currentTimeMillis()
        _uiState.update { it.copy(activeLiveTimer = null) }
        if (endMillis - active.startTimeMillis >= 1_000L) {
            viewModelScope.launch {
                repository.saveSession(
                    packageName = active.packageName,
                    gameName = active.gameName,
                    startTimeMillis = active.startTimeMillis,
                    endTimeMillis = endMillis,
                    source = SessionSource.LIVE_TIMER
                )
            }
        }
    }

    fun logManualSession(gameName: String, durationMinutes: Int, minutesAgoEnded: Int) {
        val endMillis = System.currentTimeMillis() - (minutesAgoEnded.toLong() * 60_000L)
        val startMillis = endMillis - (durationMinutes.toLong() * 60_000L)
        val cleanName = gameName.trim().ifEmpty { "Gaming Session" }
        viewModelScope.launch {
            repository.saveSession(
                packageName = "manual.${cleanName.lowercase().replace(" ", "_")}",
                gameName = cleanName,
                startTimeMillis = startMillis,
                endTimeMillis = endMillis,
                source = SessionSource.MANUAL_LOG
            )
            _uiState.update { it.copy(showLogSessionDialog = false) }
        }
    }

    fun deleteManualSession(dbId: Long) {
        viewModelScope.launch {
            repository.deleteManualSession(dbId)
        }
    }

    fun startBreakTimer(minutes: Int = 10) {
        breakTimerJob?.cancel()
        _uiState.update {
            it.copy(
                breakTimer = BreakTimerState(isRunning = true, remainingSeconds = minutes * 60),
                showWarningDialog = false,
                warningDialogDismissedForToday = true
            )
        }
        breakTimerJob = viewModelScope.launch {
            while (isActive) {
                delay(1_000L)
                var finished = false
                _uiState.update { state ->
                    val next = state.breakTimer.remainingSeconds - 1
                    if (next <= 0) {
                        finished = true
                        state.copy(breakTimer = BreakTimerState(isRunning = false, remainingSeconds = 0))
                    } else {
                        state.copy(breakTimer = state.breakTimer.copy(remainingSeconds = next))
                    }
                }
                if (finished) break
            }
        }
    }

    fun stopBreakTimer() {
        breakTimerJob?.cancel()
        breakTimerJob = null
        _uiState.update { it.copy(breakTimer = BreakTimerState(isRunning = false, remainingSeconds = 600)) }
    }

    fun setLogSessionDialogVisible(visible: Boolean) {
        _uiState.update { it.copy(showLogSessionDialog = visible) }
    }

    fun dismissWarningDialog() {
        _uiState.update {
            it.copy(showWarningDialog = false, warningDialogDismissedForToday = true)
        }
    }

    fun triggerWarningPreview() {
        val state = _uiState.value
        val previewPlayed = maxOf(
            state.todayTotalMillis,
            (state.settings.dailyLimitMinutes + 12) * 60_000L
        )
        LimitNotificationHelper.postExceededWarning(
            context = appContext,
            playedMillis = previewPlayed,
            limitMinutes = state.settings.dailyLimitMinutes,
            vibrate = state.settings.vibrationAlertEnabled
        )
        _uiState.update { it.copy(showWarningDialog = true) }
    }

    fun setDailyLimitMinutes(minutes: Int) {
        viewModelScope.launch {
            repository.setDailyLimitMinutes(minutes)
            _uiState.update { it.copy(warningDialogDismissedForToday = false) }
        }
    }

    fun setEarlyWarningPercent(percent: Int) {
        viewModelScope.launch {
            repository.setEarlyWarningPercent(percent)
        }
    }

    fun setBackgroundGuardEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.setBackgroundGuardEnabled(enabled)
        }
    }

    fun setVibrationAlertEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.setVibrationAlertEnabled(enabled)
        }
    }

    fun setInAppPopupEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.setInAppPopupEnabled(enabled)
        }
    }

    fun toggleAppTracked(app: InstalledAppInfo, tracked: Boolean) {
        viewModelScope.launch {
            repository.setAppTracked(app.packageName, app.isSystemGame, tracked)
        }
    }

    override fun onCleared() {
        liveTimerJob?.cancel()
        breakTimerJob?.cancel()
        super.onCleared()
    }
}
