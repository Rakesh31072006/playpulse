package com.example

import com.example.data.repository.GamingRepository
import com.example.data.usage.LimitStatus
import com.example.data.usage.RawUsageEvent
import com.example.data.usage.UsageStatsReader
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayPulseLogicTest {

    @Test
    fun evaluateLimitStatus_detectsSafeApproachingAndExceeded() {
        val limitMinutes = 60
        val earlyPct = 80

        assertEquals(
            LimitStatus.SAFE,
            GamingRepository.evaluateLimitStatus(30 * 60_000L, limitMinutes, earlyPct)
        )
        assertEquals(
            LimitStatus.APPROACHING,
            GamingRepository.evaluateLimitStatus(48 * 60_000L, limitMinutes, earlyPct)
        )
        assertEquals(
            LimitStatus.EXCEEDED,
            GamingRepository.evaluateLimitStatus(60 * 60_000L, limitMinutes, earlyPct)
        )
        assertEquals(
            LimitStatus.EXCEEDED,
            GamingRepository.evaluateLimitStatus(75 * 60_000L, limitMinutes, earlyPct)
        )
    }

    @Test
    fun evaluateLimitStatus_respectsDisabledEarlyWarning() {
        assertEquals(
            LimitStatus.SAFE,
            GamingRepository.evaluateLimitStatus(55 * 60_000L, 60, 0)
        )
        assertEquals(
            LimitStatus.EXCEEDED,
            GamingRepository.evaluateLimitStatus(61 * 60_000L, 60, 0)
        )
    }

    @Test
    fun extractPlayPeriods_mergesShortGapsAndClampsMidnight() {
        val dayStart = 1_000_000L
        val rangeEnd = dayStart + 3_600_000L
        val pkg = "com.game.test"
        val labels = mapOf(pkg to "Test Game")

        val events = listOf(
            // Started before midnight, paused 10 minutes after midnight
            RawUsageEvent(pkg, UsageStatsReader.EVENT_FOREGROUND, dayStart - 300_000L),
            RawUsageEvent(pkg, UsageStatsReader.EVENT_BACKGROUND, dayStart + 600_000L),
            // Short 15s pause then resumed for 20 minutes -> should merge into single period
            RawUsageEvent(pkg, UsageStatsReader.EVENT_FOREGROUND, dayStart + 615_000L),
            RawUsageEvent(pkg, UsageStatsReader.EVENT_BACKGROUND, dayStart + 1_815_000L)
        )

        val periods = UsageStatsReader.extractPlayPeriodsFromRawEvents(
            rawEvents = events,
            dayStartMillis = dayStart,
            rangeEndMillis = rangeEnd,
            packageLabels = labels,
            isToday = false
        )

        assertEquals(1, periods.size)
        assertEquals(dayStart, periods[0].startTimeMillis)
        assertEquals(dayStart + 1_815_000L, periods[0].endTimeMillis)
        assertFalse(periods[0].isOngoing)
    }

    @Test
    fun extractPlayPeriods_handlesOngoingTodaySession() {
        val dayStart = 1_000_000L
        val now = dayStart + 900_000L
        val pkg = "com.game.live"
        val labels = mapOf(pkg to "Live Game")

        val events = listOf(
            RawUsageEvent(pkg, UsageStatsReader.EVENT_FOREGROUND, dayStart + 300_000L)
        )

        val periods = UsageStatsReader.extractPlayPeriodsFromRawEvents(
            rawEvents = events,
            dayStartMillis = dayStart,
            rangeEndMillis = now,
            packageLabels = labels,
            isToday = true
        )

        assertEquals(1, periods.size)
        assertEquals(600_000L, periods[0].durationMillis)
        assertTrue(periods[0].isOngoing)
    }
}
