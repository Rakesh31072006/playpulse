package com.example.ui.screens

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.usage.InstalledAppInfo
import com.example.ui.components.TimeFormatters
import com.example.ui.viewmodel.PlayPulseUiState
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LimitsScreen(
    state: PlayPulseUiState,
    onSetDailyLimitMinutes: (Int) -> Unit,
    onSetEarlyWarningPercent: (Int) -> Unit,
    onSetBackgroundGuard: (Boolean) -> Unit,
    onSetVibrationAlert: (Boolean) -> Unit,
    onSetInAppPopup: (Boolean) -> Unit,
    onTestWarning: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onToggleAppTracked: (InstalledAppInfo, Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val limitMinutes = state.settings.dailyLimitMinutes
    val limitPresets = listOf(30, 45, 60, 90, 120, 180)
    val earlyThresholds = listOf(75 to "75%", 80 to "80%", 90 to "90%", 0 to "Off")

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 640.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Self-Set Daily Gaming Limit Card
            item(key = "daily_limit_card") {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 2.dp
                ) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Text(
                            text = stringResource(R.string.limits_daily_title),
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(10.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = TimeFormatters.formatMinutesLabel(limitMinutes),
                                style = MaterialTheme.typography.displayMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                IconButton(
                                    onClick = { onSetDailyLimitMinutes((limitMinutes - 15).coerceAtLeast(15)) },
                                    modifier = Modifier.testTag("decrease_limit_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Remove,
                                        contentDescription = "Decrease limit by 15 minutes"
                                    )
                                }
                                IconButton(
                                    onClick = { onSetDailyLimitMinutes((limitMinutes + 15).coerceAtMost(360)) },
                                    modifier = Modifier.testTag("increase_limit_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Add,
                                        contentDescription = "Increase limit by 15 minutes"
                                    )
                                }
                            }
                        }

                        Slider(
                            value = limitMinutes.toFloat(),
                            onValueChange = {
                                val stepped = ((it / 5f).roundToInt() * 5).coerceIn(15, 360)
                                onSetDailyLimitMinutes(stepped)
                            },
                            valueRange = 15f..360f,
                            modifier = Modifier.testTag("daily_limit_slider")
                        )

                        Spacer(modifier = Modifier.height(6.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            limitPresets.forEach { preset ->
                                FilterChip(
                                    selected = limitMinutes == preset,
                                    onClick = { onSetDailyLimitMinutes(preset) },
                                    label = { Text(TimeFormatters.formatMinutesLabel(preset)) },
                                    modifier = Modifier.testTag("limit_preset_$preset")
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(16.dp))
                        HorizontalDivider()
                        Spacer(modifier = Modifier.height(14.dp))

                        Text(
                            text = stringResource(R.string.limits_warning_threshold_title),
                            style = MaterialTheme.typography.titleMedium
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            earlyThresholds.forEach { (pct, label) ->
                                FilterChip(
                                    selected = state.settings.earlyWarningPercent == pct,
                                    onClick = { onSetEarlyWarningPercent(pct) },
                                    label = { Text(label) }
                                )
                            }
                        }
                    }
                }
            }

            // Warning & Guard Settings Card
            item(key = "alert_toggles_card") {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 1.dp
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        SettingSwitchRow(
                            title = stringResource(R.string.limits_bg_guard_title),
                            subtitle = stringResource(R.string.limits_bg_guard_desc),
                            checked = state.settings.backgroundGuardEnabled,
                            testTag = "bg_guard_switch",
                            onCheckedChange = onSetBackgroundGuard
                        )
                        HorizontalDivider()
                        SettingSwitchRow(
                            title = stringResource(R.string.limits_vibrate_title),
                            subtitle = stringResource(R.string.limits_vibrate_desc),
                            checked = state.settings.vibrationAlertEnabled,
                            testTag = "vibration_alert_switch",
                            onCheckedChange = onSetVibrationAlert
                        )
                        HorizontalDivider()
                        SettingSwitchRow(
                            title = stringResource(R.string.limits_popup_title),
                            subtitle = stringResource(R.string.limits_popup_desc),
                            checked = state.settings.inAppPopupEnabled,
                            testTag = "in_app_popup_switch",
                            onCheckedChange = onSetInAppPopup
                        )

                        Spacer(modifier = Modifier.height(4.dp))
                        OutlinedButton(
                            onClick = onTestWarning,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("preview_warning_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.NotificationsActive,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(text = stringResource(R.string.limits_test_warning))
                        }
                    }
                }
            }

            // Tracked Games Header & Search
            item(key = "tracked_apps_header") {
                Column(modifier = Modifier.padding(top = 4.dp)) {
                    Text(
                        text = stringResource(R.string.limits_tracked_apps_title),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.limits_tracked_apps_desc),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedTextField(
                        value = state.appSearchQuery,
                        onValueChange = onSearchQueryChange,
                        leadingIcon = {
                            Icon(imageVector = Icons.Filled.Search, contentDescription = null)
                        },
                        placeholder = { Text(stringResource(R.string.limits_search_apps)) },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("search_apps_input")
                    )
                }
            }

            if (state.filteredApps.isEmpty()) {
                item(key = "apps_empty") {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surface
                    ) {
                        Text(
                            text = "No matching installed apps found.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(18.dp)
                        )
                    }
                }
            } else {
                items(
                    items = state.filteredApps,
                    key = { it.packageName }
                ) { app ->
                    TrackedAppRow(
                        app = app,
                        onToggle = { checked -> onToggleAppTracked(app, checked) }
                    )
                }
            }

            item(key = "bottom_spacer") {
                Spacer(modifier = Modifier.height(12.dp))
            }
        }
    }
}

@Composable
private fun SettingSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    testTag: String,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag)
        )
    }
}

@Composable
private fun TrackedAppRow(
    app: InstalledAppInfo,
    onToggle: (Boolean) -> Unit
) {
    val iconBitmap = remember(app.packageName, app.icon) {
        app.icon?.toSafeImageBitmap()
    }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (iconBitmap != null) {
                Image(
                    bitmap = iconBitmap,
                    contentDescription = null,
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(10.dp))
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.SportsEsports,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = app.appName,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (app.isSystemGame) "Detected Game" else "App",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (app.isSystemGame) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
            }

            Switch(
                checked = app.isTracked,
                onCheckedChange = onToggle
            )
        }
    }
}

private fun Drawable.toSafeImageBitmap(): ImageBitmap {
    if (this is BitmapDrawable && bitmap != null) {
        return bitmap.asImageBitmap()
    }
    val w = intrinsicWidth.takeIf { it > 0 } ?: 96
    val h = intrinsicHeight.takeIf { it > 0 } ?: 96
    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)
    setBounds(0, 0, canvas.width, canvas.height)
    draw(canvas)
    return bmp.asImageBitmap()
}
