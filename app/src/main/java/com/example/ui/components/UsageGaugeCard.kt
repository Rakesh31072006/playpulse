package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.usage.LimitStatus
import com.example.ui.theme.LocalPlayPulseStatusColors
import com.example.ui.viewmodel.ActiveLiveTimer
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun UsageGaugeCard(
    todayTotalMillis: Long,
    limitMinutes: Int,
    progressFraction: Float,
    limitStatus: LimitStatus,
    activeLiveTimer: ActiveLiveTimer?,
    onStartLiveTimer: () -> Unit,
    onStopLiveTimer: () -> Unit,
    onOpenLogManual: () -> Unit,
    modifier: Modifier = Modifier
) {
    val statusColors = LocalPlayPulseStatusColors.current
    val activeColor by animateColorAsState(
        targetValue = when (limitStatus) {
            LimitStatus.SAFE -> statusColors.safe
            LimitStatus.APPROACHING -> statusColors.caution
            LimitStatus.EXCEEDED -> statusColors.exceeded
        },
        label = "gaugeColor"
    )
    val activeContainer by animateColorAsState(
        targetValue = when (limitStatus) {
            LimitStatus.SAFE -> statusColors.safeContainer
            LimitStatus.APPROACHING -> statusColors.cautionContainer
            LimitStatus.EXCEEDED -> statusColors.exceededContainer
        },
        label = "gaugeContainer"
    )
    val animatedSweep by animateFloatAsState(
        targetValue = progressFraction.coerceIn(0f, 1f),
        animationSpec = spring(stiffness = Spring.StiffnessLow),
        label = "gaugeSweep"
    )

    val trackColor = MaterialTheme.colorScheme.surfaceContainerHigh
    val tickColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
    val limitMillis = limitMinutes.toLong() * 60_000L
    val remainingMillis = limitMillis - todayTotalMillis

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            activeColor.copy(alpha = 0.08f),
                            MaterialTheme.colorScheme.surface
                        )
                    )
                )
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Status Pill
            Surface(
                shape = CircleShape,
                color = activeContainer
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(activeColor)
                    )
                    Text(
                        text = when (limitStatus) {
                            LimitStatus.SAFE -> stringResource(R.string.status_within_limit)
                            LimitStatus.APPROACHING -> stringResource(R.string.status_approaching_limit)
                            LimitStatus.EXCEEDED -> stringResource(R.string.status_exceeded_limit)
                        },
                        style = MaterialTheme.typography.labelLarge,
                        color = activeColor
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Radial Arc Gauge
            Box(
                modifier = Modifier.size(220.dp),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val strokePx = 18.dp.toPx()
                    val inset = strokePx / 2f + 10.dp.toPx()
                    val arcSize = Size(size.width - inset * 2f, size.height - inset * 2f)
                    val topLeft = Offset(inset, inset)
                    val startAngle = 145f
                    val maxSweep = 250f

                    // Subtle tick marks along the outer perimeter
                    val center = Offset(size.width / 2f, size.height / 2f)
                    val tickOuter = (size.width / 2f) - 2.dp.toPx()
                    val tickInner = tickOuter - 5.dp.toPx()
                    for (i in 0..20) {
                        val angleDeg = startAngle + (maxSweep * i / 20f)
                        val angleRad = Math.toRadians(angleDeg.toDouble())
                        val p1 = Offset(
                            center.x + (tickInner * cos(angleRad)).toFloat(),
                            center.y + (tickInner * sin(angleRad)).toFloat()
                        )
                        val p2 = Offset(
                            center.x + (tickOuter * cos(angleRad)).toFloat(),
                            center.y + (tickOuter * sin(angleRad)).toFloat()
                        )
                        drawLine(
                            color = tickColor,
                            start = p1,
                            end = p2,
                            strokeWidth = if (i % 5 == 0) 2.dp.toPx() else 1.dp.toPx(),
                            cap = StrokeCap.Round
                        )
                    }

                    // Background track arc
                    drawArc(
                        color = trackColor,
                        startAngle = startAngle,
                        sweepAngle = maxSweep,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = strokePx, cap = StrokeCap.Round)
                    )

                    // Active progress arc
                    if (animatedSweep > 0.005f) {
                        drawArc(
                            color = activeColor,
                            startAngle = startAngle,
                            sweepAngle = maxSweep * animatedSweep,
                            useCenter = false,
                            topLeft = topLeft,
                            size = arcSize,
                            style = Stroke(width = strokePx, cap = StrokeCap.Round)
                        )
                    }
                }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(horizontal = 24.dp)
                ) {
                    Text(
                        text = if (todayTotalMillis == 0L) "0m" else TimeFormatters.formatDurationCompact(todayTotalMillis),
                        style = MaterialTheme.typography.displayLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "of ${TimeFormatters.formatMinutesLabel(limitMinutes)} limit",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = if (remainingMillis >= 0L) {
                            "${TimeFormatters.formatDurationCompact(remainingMillis)} left"
                        } else {
                            "+${TimeFormatters.formatDurationCompact(-remainingMillis)} over"
                        },
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = activeColor
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Live Timer / Manual Session Controls
            if (activeLiveTimer != null) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.SportsEsports,
                                contentDescription = null,
                                tint = activeColor
                            )
                            Column {
                                Text(
                                    text = stringResource(R.string.session_active_label),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = TimeFormatters.formatStopwatch(activeLiveTimer.elapsedMillis),
                                    style = MaterialTheme.typography.titleLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                        Button(
                            onClick = onStopLiveTimer,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = statusColors.exceeded,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            modifier = Modifier.testTag("stop_live_timer_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Stop,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(text = stringResource(R.string.session_stop))
                        }
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = onStartLiveTimer,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("start_live_timer_button"),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(text = stringResource(R.string.session_start))
                    }
                    FilledTonalButton(
                        onClick = onOpenLogManual,
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("open_log_session_button"),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Add,
                            contentDescription = "Log past gaming session",
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(text = "Log")
                    }
                }
            }
        }
    }
}
