package com.nimzz.nimstream.ui.streak

import com.nimzz.nimstream.data.local.WatchDailyEntity
import com.nimzz.nimstream.util.epochDay
import java.util.TimeZone

/** A day counts as watched once at least this much playback was recorded. Opening an episode (history) or a chapter counts on its own. */
const val STREAK_MIN_WATCH_MS = 30_000L

/** Streak milestones in days; the card shows progress toward the next one. */
val STREAK_MILESTONES = listOf(3, 7, 14, 30, 50, 100, 200, 365, 500, 1000)

data class StreakState(
    /** Consecutive active days up to today, or up to yesterday while today is still open. */
    val current: Int,
    val best: Int,
    val activeToday: Boolean,
    /** The streak is alive but today has no activity yet: it ends at midnight. */
    val atRisk: Boolean,
    /** Seven flags, oldest first, ending today. */
    val week: List<Boolean>,
    val totalDays: Int,
) {
    /** The first milestone above [current], or null once every milestone is passed. */
    val nextMilestone: Int? get() = STREAK_MILESTONES.firstOrNull { it > current }

    companion object {
        val Empty = StreakState(0, 0, activeToday = false, atRisk = false, week = List(7) { false }, totalDays = 0)
    }
}

/**
 * Epoch days (device time zone) on which something was watched or read.
 * [animeWatchedAt] are the history rows' timestamps: a row is only written once an episode played for a few
 * seconds, so a day on which an episode was seeked through (little real playing time) still counts, like a chapter.
 */
fun activeDays(
    daily: List<WatchDailyEntity>,
    mangaReadAt: List<Long>,
    tz: TimeZone = TimeZone.getDefault(),
    animeWatchedAt: List<Long> = emptyList(),
): Set<Int> {
    val days = HashSet<Int>()
    daily.forEach { if (it.watchedMs >= STREAK_MIN_WATCH_MS) days += it.day }
    mangaReadAt.forEach { if (it > 0) days += epochDay(it, tz) }
    animeWatchedAt.forEach { if (it > 0) days += epochDay(it, tz) }
    return days
}

/** Days after [today] (clock changes, restored backups) never count. */
fun computeStreak(active: Set<Int>, today: Int): StreakState {
    val days = active.filter { it <= today }.toSet()
    val activeToday = today in days
    var current = 0
    var d = if (activeToday) today else today - 1
    while (d in days) { current++; d-- }

    var best = 0
    var run = 0
    var prev = 0
    var first = true
    for (day in days.sorted()) {
        run = if (!first && day == prev + 1) run + 1 else 1
        if (run > best) best = run
        prev = day
        first = false
    }
    return StreakState(
        current = current,
        best = maxOf(best, current),
        activeToday = activeToday,
        atRisk = current > 0 && !activeToday,
        week = (today - 6..today).map { it in days },
        totalDays = days.size,
    )
}
