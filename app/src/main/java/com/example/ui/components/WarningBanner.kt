package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.SelfImprovement
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.usage.LimitStatus
import com.example.ui.theme.LocalPlayPulseStatusColors
import com.example.ui.viewmodel.BreakTimerState

@Composable
fun LimitWarningBanner(
    limitStatus: LimitStatus,
    todayTotalMillis: Long,
    limitMinutes: Int,
    onStartBreak: () -> Unit,
    onAdjustLimit: () -> Unit,
    modifier: Modifier = Modifier
) {
    val statusColors = LocalPlayPulseStatusColors.current
    val limitMillis = (limitMinutes.toLong() * 60_000L).coerceAtLeast(1L)

    AnimatedVisibility(visible = limitStatus != LimitStatus.SAFE) {
        val isExceeded = limitStatus == LimitStatus.EXCEEDED
        val accent = if (isExceeded) statusColors.exceeded else statusColors.caution
        val container = if (isExceeded) statusColors.exceededContainer else statusColors.cautionContainer

        val infiniteTransition = rememberInfiniteTransition(label = "pulseWarning")
        val iconAlpha by infiniteTransition.animateFloat(
            initialValue = 1f,
            targetValue = if (isExceeded) 0.45f else 0.8f,
            animationSpec = infiniteRepeatable(
                animation = tween(750),
                repeatMode = RepeatMode.Reverse
            ),
            label = "iconPulse"
        )

        Surface(
            modifier = modifier
                .fillMaxWidth()
                .testTag(if (isExceeded) "exceeded_warning_banner" else "approaching_warning_banner"),
            shape = MaterialTheme.shapes.medium,
            color = container,
            border = BorderStroke(1.dp, accent.copy(alpha = 0.55f))
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.WarningAmber,
                        contentDescription = "Limit warning",
                        tint = accent,
                        modifier = Modifier
                            .size(26.dp)
                            .alpha(iconAlpha)
                    )
                    Text(
                        text = if (isExceeded) {
                            stringResource(R.string.status_exceeded_limit)
                        } else {
                            stringResource(R.string.status_approaching_limit)
                        },
                        style = MaterialTheme.typography.titleMedium,
                        color = accent
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                val descText = if (isExceeded) {
                    val overage = (todayTotalMillis - limitMillis).coerceAtLeast(0L)
                    val overLabel = if (overage > 0) TimeFormatters.formatDurationCompact(overage) else "0m"
                    stringResource(
                        R.string.warning_exceeded_desc,
                        overLabel,
                        TimeFormatters.formatMinutesLabel(limitMinutes)
                    )
                } else {
                    val pct = ((todayTotalMillis * 100L) / limitMillis).toInt().coerceIn(1, 99)
                    val remaining = (limitMillis - todayTotalMillis).coerceAtLeast(0L)
                    stringResource(
                        R.string.warning_approaching_desc,
                        pct,
                        TimeFormatters.formatDurationCompact(remaining)
                    )
                }

                Text(
                    text = descText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )

                if (isExceeded) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = onStartBreak,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = accent,
                                contentColor = MaterialTheme.colorScheme.surface
                            ),
                            modifier = Modifier.testTag("banner_start_break_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.SelfImprovement,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(text = stringResource(R.string.break_timer_start))
                        }
                        OutlinedButton(
                            onClick = onAdjustLimit,
                            border = BorderStroke(1.dp, accent.copy(alpha = 0.6f))
                        ) {
                            Text(
                                text = stringResource(R.string.warning_dialog_adjust),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun BreakTimerBanner(
    breakTimer: BreakTimerState,
    onStopBreak: () -> Unit,
    modifier: Modifier = Modifier
) {
    val statusColors = LocalPlayPulseStatusColors.current
    AnimatedVisibility(visible = breakTimer.isRunning) {
        Surface(
            modifier = modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.medium,
            color = statusColors.safeContainer,
            border = BorderStroke(1.dp, statusColors.safe.copy(alpha = 0.4f))
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Timer,
                        contentDescription = "Eye rest break timer",
                        tint = statusColors.safe,
                        modifier = Modifier.size(28.dp)
                    )
                    Column {
                        Text(
                            text = stringResource(R.string.break_timer_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = statusColors.safe
                        )
                        Text(
                            text = TimeFormatters.formatStopwatch(breakTimer.remainingSeconds * 1000L),
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
                TextButton(onClick = onStopBreak) {
                    Text(text = stringResource(R.string.break_timer_stop))
                }
            }
        }
    }
}

@Composable
fun LimitExceededAlertDialog(
    todayTotalMillis: Long,
    limitMinutes: Int,
    onStartBreak: () -> Unit,
    onAdjustLimit: () -> Unit,
    onDismiss: () -> Unit
) {
    val statusColors = LocalPlayPulseStatusColors.current
    val limitMillis = (limitMinutes.toLong() * 60_000L).coerceAtLeast(1L)
    val overage = (todayTotalMillis - limitMillis).coerceAtLeast(0L)
    val overLabel = if (overage > 0) TimeFormatters.formatDurationCompact(overage) else "0m"

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Filled.WarningAmber,
                contentDescription = "Limit exceeded warning",
                tint = statusColors.exceeded,
                modifier = Modifier.size(36.dp)
            )
        },
        title = {
            Text(
                text = stringResource(R.string.warning_dialog_title),
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Text(
                text = stringResource(
                    R.string.warning_exceeded_desc,
                    overLabel,
                    TimeFormatters.formatMinutesLabel(limitMinutes)
                ),
                style = MaterialTheme.typography.bodyLarge
            )
        },
        confirmButton = {
            Button(
                onClick = onStartBreak,
                colors = ButtonDefaults.buttonColors(
                    containerColor = statusColors.exceeded
                ),
                modifier = Modifier.testTag("dialog_take_break_button")
            ) {
                Text(text = stringResource(R.string.break_timer_start))
            }
        },
        dismissButton = {
            Row {
                TextButton(onClick = onAdjustLimit) {
                    Text(text = stringResource(R.string.warning_dialog_adjust))
                }
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("dialog_dismiss_warning_button")
                ) {
                    Text(text = stringResource(R.string.warning_dialog_ack))
                }
            }
        }
    )
}
