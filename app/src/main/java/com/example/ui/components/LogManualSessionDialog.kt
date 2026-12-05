package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.usage.InstalledAppInfo
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LogManualSessionDialog(
    trackedApps: List<InstalledAppInfo>,
    onConfirm: (gameName: String, durationMinutes: Int, minutesAgoEnded: Int) -> Unit,
    onDismiss: () -> Unit
) {
    var gameName by remember {
        mutableStateOf(trackedApps.firstOrNull()?.appName ?: "Gaming Session")
    }
    var durationMinutes by remember { mutableIntStateOf(30) }
    var minutesAgoEnded by remember { mutableIntStateOf(0) }

    val durationPresets = listOf(15, 30, 45, 60, 90)
    val endedPresets = listOf(0 to "Just now", 30 to "30m ago", 60 to "1h ago", 120 to "2h ago")

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Log Gaming Period",
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = gameName,
                    onValueChange = { gameName = it },
                    label = { Text("Game title") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("manual_game_name_input")
                )

                if (trackedApps.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        trackedApps.take(4).forEach { app ->
                            FilterChip(
                                selected = gameName == app.appName,
                                onClick = { gameName = app.appName },
                                label = { Text(app.appName) }
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))
                Text(
                    text = "Duration: ${TimeFormatters.formatMinutesLabel(durationMinutes)}",
                    style = MaterialTheme.typography.titleMedium
                )
                Slider(
                    value = durationMinutes.toFloat(),
                    onValueChange = { durationMinutes = it.roundToInt().coerceIn(5, 240) },
                    valueRange = 5f..180f
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    durationPresets.forEach { preset ->
                        FilterChip(
                            selected = durationMinutes == preset,
                            onClick = { durationMinutes = preset },
                            label = { Text(TimeFormatters.formatMinutesLabel(preset)) }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = "Ended",
                    style = MaterialTheme.typography.titleMedium
                )
                Spacer(modifier = Modifier.height(4.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    endedPresets.forEach { (ago, label) ->
                        FilterChip(
                            selected = minutesAgoEnded == ago,
                            onClick = { minutesAgoEnded = ago },
                            label = { Text(label) }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(gameName, durationMinutes, minutesAgoEnded) },
                modifier = Modifier.testTag("confirm_log_session_button")
            ) {
                Text("Save Period")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
