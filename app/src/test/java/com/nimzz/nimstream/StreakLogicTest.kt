package com.nimzz.nimstream

import com.nimzz.nimstream.data.local.WatchDailyEntity
import com.nimzz.nimstream.ui.streak.STREAK_MIN_WATCH_MS
import com.nimzz.nimstream.ui.streak.StreakState
import com.nimzz.nimstream.ui.streak.activeDays
import com.nimzz.nimstream.ui.streak.computeStreak
import java.util.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StreakLogicTest {
    private val today = 20_000

    @Test fun noActivityIsAnEmptyStreak() {
        val s = computeStreak(emptySet(), today)
        assertEquals(StreakState.Empty, s)
        assertFalse(s.atRisk)
    }

    @Test fun consecutiveDaysEndingTodayCount() {
        val s = computeStreak(setOf(today - 2, today - 1, today), today)
        assertEquals(3, s.current)
        assertTrue(s.activeToday)
        assertFalse(s.atRisk)
    }

    @Test fun streakSurvivesUntilMidnightWhenTodayIsEmpty() {
        val s = computeStreak(setOf(today - 3, today - 2, today - 1), today)
        assertEquals(3, s.current)
        assertFalse(s.activeToday)
        assertTrue(s.atRisk)
    }

    @Test fun aMissedDayBreaksTheStreakButKeepsTheBest() {
        val s = computeStreak(setOf(today - 9, today - 8, today - 7, today - 6, today - 2), today)
        assertEquals(0, s.current)
        assertEquals(4, s.best)
        assertFalse(s.atRisk)
    }

    @Test fun futureDaysAreIgnored() {
        val s = computeStreak(setOf(today, today + 1, today + 2), today)
        assertEquals(1, s.current)
        assertEquals(1, s.totalDays)
    }

    @Test fun weekFlagsEndToday() {
        val s = computeStreak(setOf(today - 6, today - 1, today), today)
        assertEquals(listOf(true, false, false, false, false, true, true), s.week)
    }

    @Test fun nextMilestoneIsTheFirstAboveCurrent() {
        assertEquals(3, computeStreak(emptySet(), today).nextMilestone)
        assertEquals(7, computeStreak((today - 3..today).toSet(), today).nextMilestone)
        assertNull(StreakState(1001, 1001, true, false, List(7) { true }, 1001).nextMilestone)
    }

    @Test fun shortWatchDoesNotCountButReadingDoes() {
        val utc = TimeZone.getTimeZone("UTC")
        val daily = listOf(WatchDailyEntity(100, STREAK_MIN_WATCH_MS - 1), WatchDailyEntity(101, STREAK_MIN_WATCH_MS))
        val readAt = listOf(102L * 86_400_000L + 5_000L, 0L)
        assertEquals(setOf(101, 102), activeDays(daily, readAt, utc))
    }

    @Test fun aWatchedEpisodeCountsEvenWithLittlePlayingTime() {
        val utc = TimeZone.getTimeZone("UTC")
        val daily = listOf(WatchDailyEntity(100, 0))
        val watchedAt = listOf(100L * 86_400_000L + 9_000L, 0L)
        assertEquals(setOf(100), activeDays(daily, emptyList(), utc, watchedAt))
    }
}
