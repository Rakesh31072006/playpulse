package com.example.monitor

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.ui.components.TimeFormatters

object LimitNotificationHelper {
    const val CHANNEL_WARNING_ID = "gaming_warning_channel"
    const val CHANNEL_MONITOR_ID = "gaming_monitor_channel"

    const val NOTIF_ID_MONITOR = 1001
    const val NOTIF_ID_WARNING = 1002

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                ?: return

            val warningChannel = NotificationChannel(
                CHANNEL_WARNING_ID,
                context.getString(R.string.notif_channel_warning_name),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = context.getString(R.string.notif_channel_warning_desc)
                enableVibration(true)
            }

            val monitorChannel = NotificationChannel(
                CHANNEL_MONITOR_ID,
                context.getString(R.string.notif_channel_monitor_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = context.getString(R.string.notif_channel_monitor_desc)
                setShowBadge(false)
            }

            manager.createNotificationChannel(warningChannel)
            manager.createNotificationChannel(monitorChannel)
        }
    }

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun buildMonitorNotification(
        context: Context,
        playedMillis: Long,
        limitMinutes: Int
    ): Notification {
        ensureChannels(context)
        val playedText = TimeFormatters.formatDurationCompact(playedMillis)
        val limitText = TimeFormatters.formatMinutesLabel(limitMinutes)
        val contentText = "Today: $playedText / $limitText limit"

        return NotificationCompat.Builder(context, CHANNEL_MONITOR_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("PlayPulse Guard Active")
            .setContentText(contentText)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(createLaunchPendingIntent(context))
            .build()
    }

    fun postApproachingWarning(
        context: Context,
        playedMillis: Long,
        limitMinutes: Int,
        percentUsed: Int,
        vibrate: Boolean
    ) {
        if (!hasNotificationPermission(context)) return
        ensureChannels(context)

        val remainingMillis = (limitMinutes.toLong() * 60_000L - playedMillis).coerceAtLeast(0L)
        val remainingText = TimeFormatters.formatDurationCompact(remainingMillis)
        val notification = NotificationCompat.Builder(context, CHANNEL_WARNING_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("Approaching Daily Gaming Limit ($percentUsed%)")
            .setContentText("$remainingText remaining in your ${TimeFormatters.formatMinutesLabel(limitMinutes)} limit.")
            .setStyle(
                NotificationCompat.BigTextStyle().bigText(
                    "You've reached $percentUsed% of your daily gaming limit (${TimeFormatters.formatDurationCompact(playedMillis)} played). $remainingText left today."
                )
            )
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(createLaunchPendingIntent(context))
            .build()

        runCatching {
            NotificationManagerCompat.from(context).notify(NOTIF_ID_WARNING, notification)
        }
        if (vibrate) triggerWarningVibration(context)
    }

    fun postExceededWarning(
        context: Context,
        playedMillis: Long,
        limitMinutes: Int,
        vibrate: Boolean
    ) {
        if (!hasNotificationPermission(context)) return
        ensureChannels(context)

        val limitMillis = limitMinutes.toLong() * 60_000L
        val overageMillis = (playedMillis - limitMillis).coerceAtLeast(0L)
        val overageText = if (overageMillis > 0) {
            "${TimeFormatters.formatDurationCompact(overageMillis)} over"
        } else {
            "reached"
        }
        val body = "You have $overageText your self-set ${TimeFormatters.formatMinutesLabel(limitMinutes)} daily gaming limit (${TimeFormatters.formatDurationCompact(playedMillis)} played today). Time for a break!"

        val notification = NotificationCompat.Builder(context, CHANNEL_WARNING_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("Daily Gaming Limit Exceeded")
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setAutoCancel(true)
            .setContentIntent(createLaunchPendingIntent(context))
            .build()

        runCatching {
            NotificationManagerCompat.from(context).notify(NOTIF_ID_WARNING, notification)
        }
        if (vibrate) triggerWarningVibration(context)
    }

    fun triggerWarningVibration(context: Context) {
        runCatching {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                vm?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            } ?: return

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator.vibrate(
                    VibrationEffect.createWaveform(longArrayOf(0, 180, 100, 220), -1)
                )
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(300L)
            }
        }
    }

    private fun createLaunchPendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(
            context,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
