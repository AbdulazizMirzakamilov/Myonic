package com.myonic.app.domain.notification

import com.myonic.app.core.i18n.LocaleHelper
import com.myonic.app.domain.model.NotificationCategory
import com.myonic.app.domain.model.NotificationPlanItem
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

data class NotificationScheduleInput(
    val now: ZonedDateTime,
    val enableUpcoming: Boolean,
    val upcomingMinutesOfDay: Int,
    val enableMissed: Boolean,
    val missedMinutesOfDay: Int,
    val enableWeight: Boolean,
    val weightMinutesOfDay: Int,
    val todayPlannedNames: List<String> = emptyList(),
    val tomorrowPlannedNames: List<String> = emptyList(),
    val upcomingDaysPlanned: Map<LocalDate, List<String>> = emptyMap(),
    val hasFinishedWorkoutToday: Boolean = false,
    val hasMeasurementToday: Boolean = false,
)

object NotificationScheduler {
    const val LOOKAHEAD_DAYS = 14L

    fun buildPlan(input: NotificationScheduleInput): List<NotificationPlanItem> {
        val ru = LocaleHelper.isRussian()
        val items = mutableListOf<NotificationPlanItem>()
        val zone: ZoneId = input.now.zone
        val today: LocalDate = input.now.toLocalDate()
        val tomorrow: LocalDate = today.plusDays(1)
        val nowMillis = input.now.toInstant().toEpochMilli()

        fun at(date: LocalDate, minutesOfDay: Int): Long {
            val clamped = minutesOfDay.coerceIn(0, 23 * 60 + 59)
            val time = LocalTime.of(clamped / 60, clamped % 60)
            return ZonedDateTime.of(date, time, zone).toInstant().toEpochMilli()
        }

        fun plannedNamesFor(date: LocalDate): List<String> {
            if (input.upcomingDaysPlanned.isNotEmpty()) {
                return input.upcomingDaysPlanned[date].orEmpty()
            }
            return when (date) {
                today -> input.todayPlannedNames
                tomorrow -> input.tomorrowPlannedNames
                else -> emptyList()
            }
        }

        if (input.enableUpcoming) {
            for (offset in 0L..LOOKAHEAD_DAYS) {
                val date = today.plusDays(offset)
                val names = plannedNamesFor(date)
                if (names.isEmpty()) continue
                if (offset == 0L && input.hasFinishedWorkoutToday) continue
                val trigger = at(date, input.upcomingMinutesOfDay)
                if (trigger <= nowMillis) continue
                items += NotificationPlanItem(
                    category = NotificationCategory.UPCOMING_WORKOUT,
                    title = if (ru) "Сегодня тренировка" else "Workout today",
                    body = names.joinToString(", "),
                    triggerAtEpochMillis = trigger,
                )
                break
            }
        }

        if (input.enableMissed) {
            for (offset in 0L..LOOKAHEAD_DAYS) {
                val date = today.plusDays(offset)
                val names = plannedNamesFor(date)
                if (names.isEmpty()) continue
                if (offset == 0L && input.hasFinishedWorkoutToday) continue
                val trigger = at(date, input.missedMinutesOfDay)
                if (trigger <= nowMillis) continue
                items += NotificationPlanItem(
                    category = NotificationCategory.MISSED_WORKOUT,
                    title = if (ru) "Тренировка ещё не записана" else "Workout not logged yet",
                    body = if (ru) {
                        "По плану сегодня: ${names.joinToString(", ")}"
                    } else {
                        "Planned today: ${names.joinToString(", ")}"
                    },
                    triggerAtEpochMillis = trigger,
                )
                break
            }
        }

        if (input.enableWeight) {
            val weightTitle = if (ru) "Время взвеситься" else "Time to weigh in"
            val weightBody = if (ru) {
                "Запишите утренний вес, чтобы следить за динамикой"
            } else {
                "Log your morning weight to track progress"
            }
            val todayWeight = at(today, input.weightMinutesOfDay)
            if (!input.hasMeasurementToday && todayWeight > nowMillis) {
                items += NotificationPlanItem(
                    category = NotificationCategory.WEIGHT_REMINDER,
                    title = weightTitle,
                    body = weightBody,
                    triggerAtEpochMillis = todayWeight,
                )
            } else {
                val tomorrowWeight = at(tomorrow, input.weightMinutesOfDay)
                if (tomorrowWeight > nowMillis) {
                    items += NotificationPlanItem(
                        category = NotificationCategory.WEIGHT_REMINDER,
                        title = weightTitle,
                        body = weightBody,
                        triggerAtEpochMillis = tomorrowWeight,
                    )
                }
            }
        }

        return items
    }
}
