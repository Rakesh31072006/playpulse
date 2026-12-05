package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.components.PlayPeriodRow
import com.example.ui.components.TimeFormatters
import com.example.ui.components.WeeklyBarChart
import com.example.ui.theme.LocalPlayPulseStatusColors
import com.example.ui.viewmodel.PlayPulseUiState

@Composable
fun TrendsScreen(
    state: PlayPulseUiState,
    onSelectDay: (Int) -> Unit,
    onDeleteManualSession: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val statusColors = LocalPlayPulseStatusColors.current
    val summaries = state.weeklySummaries
    val limitMillis = state.limitMillis

    val avgMillis = if (summaries.isNotEmpty()) {
        summaries.sumOf { it.totalDurationMillis } / summaries.size
    } else 0L
    val withinLimitCount = summaries.count { it.totalDurationMillis < limitMillis }
    val peakMillis = summaries.maxOfOrNull { it.totalDurationMillis } ?: 0L
    val selectedDay = summaries.getOrNull(state.selectedHistoryIndex)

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
            item(key = "weekly_chart") {
                WeeklyBarChart(
                    summaries = summaries,
                    dailyLimitMinutes = state.settings.dailyLimitMinutes,
                    selectedIndex = state.selectedHistoryIndex,
                    onSelectDay = onSelectDay
                )
            }

            item(key = "stats_row") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    MetricChipCard(
                        label = stringResource(R.string.trends_avg_label),
                        value = TimeFormatters.formatDurationCompact(avgMillis),
                        accent = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f)
                    )
                    MetricChipCard(
                        label = stringResource(R.string.trends_streak_label),
                        value = "$withinLimitCount / ${summaries.size.coerceAtLeast(7)}d",
                        accent = statusColors.safe,
                        modifier = Modifier.weight(1f)
                    )
                    MetricChipCard(
                        label = stringResource(R.string.trends_peak_label),
                        value = TimeFormatters.formatDurationCompact(peakMillis),
                        accent = if (peakMillis >= limitMillis) statusColors.exceeded else statusColors.caution,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            if (selectedDay != null) {
                item(key = "selected_day_header") {
                    val exceeded = selectedDay.totalDurationMillis >= limitMillis
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.trends_selected_day_periods, selectedDay.dateLabel),
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = if (exceeded) statusColors.exceededContainer else statusColors.safeContainer
                        ) {
                            Text(
                                text = TimeFormatters.formatDurationCompact(selectedDay.totalDurationMillis),
                                style = MaterialTheme.typography.labelMedium,
                                color = if (exceeded) statusColors.exceeded else statusColors.safe,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
                }

                if (selectedDay.periods.isEmpty()) {
                    item(key = "selected_day_empty") {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.surface
                        ) {
                            Text(
                                text = "No gaming time periods recorded for ${selectedDay.dateLabel}.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(18.dp)
                            )
                        }
                    }
                } else {
                    items(
                        items = selectedDay.periods,
                        key = { "${selectedDay.dateKey}_${it.id}" }
                    ) { period ->
                        PlayPeriodRow(
                            period = period,
                            onDeleteManual = onDeleteManualSession
                        )
                    }
                }
            }

            item(key = "bottom_spacer") {
                Spacer(modifier = Modifier.height(12.dp))
            }
        }
    }
}

@Composable
private fun MetricChipCard(
    label: String,
    value: String,
    accent: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge,
                color = accent
            )
        }
    }
}
