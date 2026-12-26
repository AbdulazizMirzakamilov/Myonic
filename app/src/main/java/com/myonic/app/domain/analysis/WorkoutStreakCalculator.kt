package com.myonic.app.domain.analysis

import com.myonic.app.core.time.DateTimeUtils
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters

object WorkoutStreakCalculator {
    /**
     * Counts consecutive ISO calendar weeks (Mon-Sun) that contain at least one completed workout.
     * If the current week has no workout yet, counting starts from last week so active streaks
     * are preserved early in the week.
     */
    fun computeWeekStreak(
        finishedAtMillis: Collection<Long>,
        today: LocalDate = LocalDate.now(),
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): Int {
        if (finishedAtMillis.isEmpty()) return 0
        val weekStart = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val activeWeekStarts = finishedAtMillis
            .asSequence()
            .map { DateTimeUtils.instantToLocalDate(it, zoneId).with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)) }
            .toSet()
        var streak = 0
        var cursor = if (weekStart in activeWeekStarts) weekStart else weekStart.minusWeeks(1)
        while (cursor in activeWeekStarts) {
            streak++
            cursor = cursor.minusWeeks(1)
        }
        return streak
    }
}
