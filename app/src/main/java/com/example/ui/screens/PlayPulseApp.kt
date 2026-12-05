package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.SportsEsports
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.R
import com.example.ui.components.LimitExceededAlertDialog
import com.example.ui.components.LogManualSessionDialog
import com.example.ui.viewmodel.PlayPulseTab
import com.example.ui.viewmodel.PlayPulseViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlayPulseApp(
    viewModel: PlayPulseViewModel = viewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    // Refresh permissions & usage events whenever user returns from System Settings
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshPermissionsAndData()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        viewModel.refreshPermissionsAndData()
    }

    val requestUsageAccess = {
        val intent = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        runCatching { context.startActivity(intent) }
        Unit
    }

    val requestNotificationPermission = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    if (state.selectedTab != PlayPulseTab.TODAY) {
        BackHandler {
            viewModel.selectTab(PlayPulseTab.TODAY)
        }
    }

    if (state.showWarningDialog) {
        LimitExceededAlertDialog(
            todayTotalMillis = state.todayTotalMillis,
            limitMinutes = state.settings.dailyLimitMinutes,
            onStartBreak = { viewModel.startBreakTimer(10) },
            onAdjustLimit = {
                viewModel.dismissWarningDialog()
                viewModel.selectTab(PlayPulseTab.LIMITS)
            },
            onDismiss = { viewModel.dismissWarningDialog() }
        )
    }

    if (state.showLogSessionDialog) {
        LogManualSessionDialog(
            trackedApps = state.installedApps.filter { it.isTracked },
            onConfirm = { name, durationMins, agoMins ->
                viewModel.logManualSession(name, durationMins, agoMins)
            },
            onDismiss = { viewModel.setLogSessionDialogVisible(false) }
        )
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets.statusBars,
            topBar = {
                CenterAlignedTopAppBar(
                    title = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Filled.SportsEsports,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.app_name),
                                style = MaterialTheme.typography.titleLarge
                            )
                        }
                    },
                    colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background
                    )
                )
            },
            bottomBar = {
                if (!useRail) {
                    NavigationBar(
                        windowInsets = WindowInsets.navigationBars,
                        containerColor = MaterialTheme.colorScheme.surface
                    ) {
                        PlayPulseNavItems(
                            selectedTab = state.selectedTab,
                            onSelectTab = viewModel::selectTab
                        ).forEach { item ->
                            NavigationBarItem(
                                selected = state.selectedTab == item.tab,
                                onClick = { viewModel.selectTab(item.tab) },
                                icon = {
                                    Icon(
                                        imageVector = if (state.selectedTab == item.tab) {
                                            item.selectedIcon
                                        } else {
                                            item.unselectedIcon
                                        },
                                        contentDescription = item.label
                                    )
                                },
                                label = { Text(item.label) },
                                modifier = Modifier.testTag(item.testTag)
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail(
                        modifier = Modifier.fillMaxHeight(),
                        containerColor = MaterialTheme.colorScheme.surface
                    ) {
                        PlayPulseNavItems(
                            selectedTab = state.selectedTab,
                            onSelectTab = viewModel::selectTab
                        ).forEach { item ->
                            NavigationRailItem(
                                selected = state.selectedTab == item.tab,
                                onClick = { viewModel.selectTab(item.tab) },
                                icon = {
                                    Icon(
                                        imageVector = if (state.selectedTab == item.tab) {
                                            item.selectedIcon
                                        } else {
                                            item.unselectedIcon
                                        },
                                        contentDescription = item.label
                                    )
                                },
                                label = { Text(item.label) },
                                modifier = Modifier.testTag(item.testTag)
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    when (state.selectedTab) {
                        PlayPulseTab.TODAY -> TodayScreen(
                            state = state,
                            onRequestUsageAccess = requestUsageAccess,
                            onRequestNotificationPermission = requestNotificationPermission,
                            onStartLiveTimer = { viewModel.startLiveTimer() },
                            onStopLiveTimer = { viewModel.stopAndSaveLiveTimer() },
                            onOpenLogManual = { viewModel.setLogSessionDialogVisible(true) },
                            onDeleteManualSession = viewModel::deleteManualSession,
                            onStartBreak = { viewModel.startBreakTimer(10) },
                            onStopBreak = viewModel::stopBreakTimer,
                            onGoToLimits = { viewModel.selectTab(PlayPulseTab.LIMITS) }
                        )
                        PlayPulseTab.TRENDS -> TrendsScreen(
                            state = state,
                            onSelectDay = viewModel::selectHistoryDay,
                            onDeleteManualSession = viewModel::deleteManualSession
                        )
                        PlayPulseTab.LIMITS -> LimitsScreen(
                            state = state,
                            onSetDailyLimitMinutes = viewModel::setDailyLimitMinutes,
                            onSetEarlyWarningPercent = viewModel::setEarlyWarningPercent,
                            onSetBackgroundGuard = viewModel::setBackgroundGuardEnabled,
                            onSetVibrationAlert = viewModel::setVibrationAlertEnabled,
                            onSetInAppPopup = viewModel::setInAppPopupEnabled,
                            onTestWarning = viewModel::triggerWarningPreview,
                            onSearchQueryChange = viewModel::updateAppSearchQuery,
                            onToggleAppTracked = viewModel::toggleAppTracked
                        )
                    }
                }
            }
        }
    }
}

private data class NavItemData(
    val tab: PlayPulseTab,
    val label: String,
    val selectedIcon: androidx.compose.ui.graphics.vector.ImageVector,
    val unselectedIcon: androidx.compose.ui.graphics.vector.ImageVector,
    val testTag: String
)

@Composable
private fun PlayPulseNavItems(
    selectedTab: PlayPulseTab,
    onSelectTab: (PlayPulseTab) -> Unit
): List<NavItemData> = listOf(
    NavItemData(
        tab = PlayPulseTab.TODAY,
        label = stringResource(R.string.nav_today),
        selectedIcon = Icons.Filled.SportsEsports,
        unselectedIcon = Icons.Outlined.SportsEsports,
        testTag = "nav_today"
    ),
    NavItemData(
        tab = PlayPulseTab.TRENDS,
        label = stringResource(R.string.nav_history),
        selectedIcon = Icons.Filled.BarChart,
        unselectedIcon = Icons.Outlined.BarChart,
        testTag = "nav_trends"
    ),
    NavItemData(
        tab = PlayPulseTab.LIMITS,
        label = stringResource(R.string.nav_limits),
        selectedIcon = Icons.Filled.Tune,
        unselectedIcon = Icons.Outlined.Tune,
        testTag = "nav_limits"
    )
)
