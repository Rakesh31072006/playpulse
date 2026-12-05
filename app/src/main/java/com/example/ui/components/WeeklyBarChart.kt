package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.usage.DailyGameSummary
import com.example.ui.theme.LocalPlayPulseStatusColors

@Composable
fun WeeklyBarChart(
    summaries: List<DailyGameSummary>,
    dailyLimitMinutes: Int,
    selectedIndex: Int,
    onSelectDay: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val statusColors = LocalPlayPulseStatusColors.current
    val limitMillis = (dailyLimitMinutes.toLong() * 60_000L).coerceAtLeast(60_000L)
    val maxDayMillis = summaries.maxOfOrNull { it.totalDurationMillis } ?: 0L
    val chartCeilingMillis = maxOf(limitMillis * 1.25f, maxDayMillis.toFloat() * 1.15f).coerceAtLeast(60_000f)

    val gridColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)
    val limitLineColor = statusColors.caution
    val selectedHighlight = MaterialTheme.colorScheme.surfaceVariant

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.trends_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Canvas(modifier = Modifier.size(16.dp, 4.dp)) {
                        drawLine(
                            color = limitLineColor,
                            start = Offset(0f, size.height / 2f),
                            end = Offset(size.width, size.height / 2f),
                            strokeWidth = 2.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 4f))
                        )
                    }
                    Text(
                        text = stringResource(
                            R.string.trends_limit_line,
                            TimeFormatters.formatMinutesLabel(dailyLimitMinutes)
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = statusColors.caution
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(175.dp)
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val count = summaries.size.coerceAtLeast(1)
                    val colWidth = size.width / count
                    val barWidth = (colWidth * 0.48f).coerceAtMost(34.dp.toPx())
                    val topPad = 10.dp.toPx()
                    val usableHeight = size.height - topPad

                    // Subtle horizontal grid lines
                    for (step in listOf(0.25f, 0.5f, 0.75f, 1f)) {
                        val y = topPad + usableHeight * (1f - step)
                        drawLine(
                            color = gridColor,
                            start = Offset(0f, y),
                            end = Offset(size.width, y),
                            strokeWidth = 1.dp.toPx()
                        )
                    }

                    // Selected column highlight
                    if (selectedIndex in summaries.indices) {
                        drawRoundRect(
                            color = selectedHighlight,
                            topLeft = Offset(selectedIndex * colWidth + colWidth * 0.12f, 0f),
                            size = Size(colWidth * 0.76f, size.height),
                            cornerRadius = CornerRadius(12.dp.toPx(), 12.dp.toPx())
                        )
                    }

                    // Bars
                    summaries.forEachIndexed { index, day ->
                        val ratio = (day.totalDurationMillis.toFloat() / chartCeilingMillis).coerceIn(0f, 1f)
                        val barHeight = (usableHeight * ratio).coerceAtLeast(
                            if (day.totalDurationMillis > 0L) 6.dp.toPx() else 2.dp.toPx()
                        )
                        val left = index * colWidth + (colWidth - barWidth) / 2f
                        val top = size.height - barHeight
                        val exceeded = day.totalDurationMillis >= limitMillis
                        val barColor = when {
                            day.totalDurationMillis == 0L -> gridColor
                            exceeded -> statusColors.exceeded
                            else -> statusColors.safe
                        }
                        drawRoundRect(
                            color = barColor,
                            topLeft = Offset(left, top),
                            size = Size(barWidth, barHeight),
                            cornerRadius = CornerRadius(8.dp.toPx(), 8.dp.toPx())
                        )
                    }

                    // Dashed Daily Limit Threshold Line
                    val limitRatio = (limitMillis.toFloat() / chartCeilingMillis).coerceIn(0f, 1f)
                    val limitY = size.height - (usableHeight * limitRatio)
                    drawLine(
                        color = limitLineColor,
                        start = Offset(0f, limitY),
                        end = Offset(size.width, limitY),
                        strokeWidth = 2.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f))
                    )
                }

                // Tappable overlay columns for accessibility & day selection
                Row(modifier = Modifier.fillMaxSize()) {
                    summaries.forEachIndexed { index, _ ->
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxSize()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onSelectDay(index) }
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(modifier = Modifier.fillMaxWidth()) {
                summaries.forEachIndexed { index, day ->
                    val isSelected = index == selectedIndex
                    Text(
                        text = day.dayOfWeekShort,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                        ),
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { onSelectDay(index) }
                            .padding(vertical = 4.dp)
                    )
                }
            }
        }
    }
}
