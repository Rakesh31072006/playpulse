package com.example.data.usage

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import android.os.Build
import android.os.Process
import com.example.data.local.LimitSettings
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

data class RawUsageEvent(
    val packageName: String,
    val eventType: Int,
    val timestampMillis: Long
)

class UsageStatsReader(private val context: Context) {

    fun hasUsageStatsPermission(): Boolean {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as? AppOpsManager ?: return false
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            appOps.unsafeCheckOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName
            )
        } else {
            @Suppress("DEPRECATION")
            appOps.checkOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName
            )
        }
        return mode == AppOpsManager.MODE_ALLOWED
    }

    fun getInstalledApps(settings: LimitSettings): List<InstalledAppInfo> {
        val pm = context.packageManager
        val launchIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        val resolveInfos = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(launchIntent, PackageManager.ResolveInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(launchIntent, 0)
        }

        val seenPackages = HashSet<String>()
        val result = mutableListOf<InstalledAppInfo>()

        for (resolveInfo in resolveInfos) {
            val activityInfo = resolveInfo.activityInfo ?: continue
            val pkg = activityInfo.packageName ?: continue
            if (pkg == context.packageName || !seenPackages.add(pkg)) continue

            val appInfo = activityInfo.applicationInfo
            val isSystemGame = isApplicationGame(appInfo)
            val isTracked = if (isSystemGame) {
                pkg !in settings.excludedPackages
            } else {
                pkg in settings.includedPackages
            }

            val label = runCatching {
                resolveInfo.loadLabel(pm).toString()
            }.getOrDefault(pkg)

            val icon = runCatching {
                resolveInfo.loadIcon(pm)
            }.getOrNull()

            result.add(
                InstalledAppInfo(
                    packageName = pkg,
                    appName = label,
                    isSystemGame = isSystemGame,
                    isTracked = isTracked,
                    icon = icon
                )
            )
        }

        return result.sortedWith(
            compareByDescending<InstalledAppInfo> { it.isTracked }
                .thenByDescending { it.isSystemGame }
                .thenBy { it.appName.lowercase(Locale.getDefault()) }
        )
    }

    fun loadAppIcon(packageName: String): Drawable? {
        return runCatching {
            context.packageManager.getApplicationIcon(packageName)
        }.getOrNull()
    }

    fun resolveAppName(packageName: String): String {
        val pm = context.packageManager
        return runCatching {
            val appInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getApplicationInfo(packageName, PackageManager.ApplicationInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.getApplicationInfo(packageName, 0)
            }
            pm.getApplicationLabel(appInfo).toString()
        }.getOrDefault(packageName)
    }

    fun queryPlayPeriodsForRange(
        dayStartMillis: Long,
        dayEndMillis: Long,
        trackedPackages: Map<String, String>,
        isToday: Boolean,
        nowMillis: Long = System.currentTimeMillis()
    ): List<GamePlayPeriod> {
        if (!hasUsageStatsPermission() || trackedPackages.isEmpty()) return emptyList()
        val usageStatsManager =
            context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager ?: return emptyList()

        // Look back 2 hours before midnight so sessions crossing midnight are captured
        val lookbackStart = (dayStartMillis - 2 * 60 * 60 * 1000L).coerceAtLeast(0L)
        val queryEnd = if (isToday) minOf(dayEndMillis, nowMillis) else dayEndMillis
        if (queryEnd <= dayStartMillis) return emptyList()

        val usageEvents = usageStatsManager.queryEvents(lookbackStart, queryEnd) ?: return emptyList()
        val rawEvents = mutableListOf<RawUsageEvent>()
        val event = UsageEvents.Event()
        while (usageEvents.hasNextEvent()) {
            usageEvents.getNextEvent(event)
            val pkg = event.packageName ?: continue
            if (pkg in trackedPackages) {
                rawEvents.add(
                    RawUsageEvent(
                        packageName = pkg,
                        eventType = event.eventType,
                        timestampMillis = event.timeStamp
                    )
                )
            }
        }

        return extractPlayPeriodsFromRawEvents(
            rawEvents = rawEvents,
            dayStartMillis = dayStartMillis,
            rangeEndMillis = queryEnd,
            packageLabels = trackedPackages,
            isToday = isToday
        )
    }

    companion object {
        // UsageEvents.Event constants consistent across Android API levels
        const val EVENT_FOREGROUND = 1 // MOVE_TO_FOREGROUND / ACTIVITY_RESUMED
        const val EVENT_BACKGROUND = 2 // MOVE_TO_BACKGROUND / ACTIVITY_PAUSED
        const val EVENT_ACTIVITY_STOPPED = 23
        const val EVENT_DEVICE_SHUTDOWN = 26

        private const val MERGE_GAP_MILLIS = 30_000L
        private const val MIN_SESSION_MILLIS = 5_000L

        fun isApplicationGame(appInfo: ApplicationInfo): Boolean {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
                appInfo.category == ApplicationInfo.CATEGORY_GAME
            ) {
                return true
            }
            @Suppress("DEPRECATION")
            return (appInfo.flags and ApplicationInfo.FLAG_IS_GAME) != 0
        }

        fun dateKeyForMillis(millis: Long): String {
            val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
            return sdf.format(Date(millis))
        }

        fun dayBoundsForOffset(daysAgo: Int, nowMillis: Long = System.currentTimeMillis()): Pair<Long, Long> {
            val cal = Calendar.getInstance().apply {
                timeInMillis = nowMillis
                add(Calendar.DAY_OF_YEAR, -daysAgo)
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            val start = cal.timeInMillis
            cal.add(Calendar.DAY_OF_YEAR, 1)
            val end = cal.timeInMillis - 1L
            return start to end
        }

        fun extractPlayPeriodsFromRawEvents(
            rawEvents: List<RawUsageEvent>,
            dayStartMillis: Long,
            rangeEndMillis: Long,
            packageLabels: Map<String, String>,
            isToday: Boolean
        ): List<GamePlayPeriod> {
            if (rawEvents.isEmpty() || rangeEndMillis <= dayStartMillis) return emptyList()

            val sorted = rawEvents.sortedBy { it.timestampMillis }
            val activeStarts = HashMap<String, Long>()
            val rawPeriods = mutableListOf<GamePlayPeriod>()

            for (ev in sorted) {
                when (ev.eventType) {
                    EVENT_FOREGROUND -> {
                        if (!activeStarts.containsKey(ev.packageName)) {
                            activeStarts[ev.packageName] = ev.timestampMillis
                        }
                    }
                    EVENT_BACKGROUND, EVENT_ACTIVITY_STOPPED -> {
                        val start = activeStarts.remove(ev.packageName) ?: continue
                        val clampedStart = maxOf(start, dayStartMillis)
                        val clampedEnd = minOf(ev.timestampMillis, rangeEndMillis)
                        if (clampedEnd > clampedStart) {
                            val label = packageLabels[ev.packageName] ?: ev.packageName
                            rawPeriods.add(
                                GamePlayPeriod(
                                    id = "usage_${ev.packageName}_$clampedStart",
                                    packageName = ev.packageName,
                                    gameName = label,
                                    startTimeMillis = clampedStart,
                                    endTimeMillis = clampedEnd,
                                    source = SessionSource.DEVICE_USAGE,
                                    isOngoing = false
                                )
                            )
                        }
                    }
                    EVENT_DEVICE_SHUTDOWN -> {
                        val entries = activeStarts.entries.toList()
                        activeStarts.clear()
                        for ((pkg, start) in entries) {
                            val clampedStart = maxOf(start, dayStartMillis)
                            val clampedEnd = minOf(ev.timestampMillis, rangeEndMillis)
                            if (clampedEnd > clampedStart) {
                                val label = packageLabels[pkg] ?: pkg
                                rawPeriods.add(
                                    GamePlayPeriod(
                                        id = "usage_${pkg}_$clampedStart",
                                        packageName = pkg,
                                        gameName = label,
                                        startTimeMillis = clampedStart,
                                        endTimeMillis = clampedEnd,
                                        source = SessionSource.DEVICE_USAGE,
                                        isOngoing = false
                                    )
                                )
                            }
                        }
                    }
                }
            }

            // Close any still-active foreground game session at rangeEndMillis
            for ((pkg, start) in activeStarts) {
                val clampedStart = maxOf(start, dayStartMillis)
                if (rangeEndMillis > clampedStart) {
                    val label = packageLabels[pkg] ?: pkg
                    rawPeriods.add(
                        GamePlayPeriod(
                            id = "usage_${pkg}_$clampedStart",
                            packageName = pkg,
                            gameName = label,
                            startTimeMillis = clampedStart,
                            endTimeMillis = rangeEndMillis,
                            source = SessionSource.DEVICE_USAGE,
                            isOngoing = isToday
                        )
                    )
                }
            }

            if (rawPeriods.isEmpty()) return emptyList()

            // Merge brief interruptions (< 30s) for the same package
            val ordered = rawPeriods.sortedBy { it.startTimeMillis }
            val merged = mutableListOf<GamePlayPeriod>()
            for (period in ordered) {
                val last = merged.lastOrNull()
                if (last != null &&
                    last.packageName == period.packageName &&
                    period.startTimeMillis - last.endTimeMillis <= MERGE_GAP_MILLIS
                ) {
                    merged[merged.lastIndex] = last.copy(
                        endTimeMillis = maxOf(last.endTimeMillis, period.endTimeMillis),
                        isOngoing = last.isOngoing || period.isOngoing
                    )
                } else {
                    merged.add(period)
                }
            }

            return merged.filter { it.isOngoing || it.durationMillis >= MIN_SESSION_MILLIS }
        }
    }
}
