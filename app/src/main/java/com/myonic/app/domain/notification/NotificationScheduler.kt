package com.myonic.app.domain.notification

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
    val todayPlannedNames: List<String>,
    val tomorrowPlannedNames: List<String>,
    val hasFinishedWorkoutToday: Boolean,
    val hasMeasurementToday: Boolean,
)

object NotificationScheduler {
    fun buildPlan(input: NotificationScheduleInput): List<NotificationPlanItem> {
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

        if (input.enableUpcoming) {
            val todayTrigger = at(today, input.upcomingMinutesOfDay)
            if (input.todayPlannedNames.isNotEmpty() && !input.hasFinishedWorkoutToday && nowMillis < todayTrigger) {
                items += NotificationPlanItem(
                    category = NotificationCategory.UPCOMING_WORKOUT,
                    title = "Сегодня тренировка",
                    body = input.todayPlannedNames.joinToString(", "),
                    triggerAtEpochMillis = todayTrigger,
                )
            } else if (input.tomorrowPlannedNames.isNotEmpty()) {
                val tomorrowTrigger = at(tomorrow, input.upcomingMinutesOfDay)
                if (tomorrowTrigger > nowMillis) {
                    items += NotificationPlanItem(
                        category = NotificationCategory.UPCOMING_WORKOUT,
                        title = "Завтра тренировка",
                        body = input.tomorrowPlannedNames.joinToString(", "),
                        triggerAtEpochMillis = tomorrowTrigger,
                    )
                }
            }
        }

        if (input.enableMissed && input.todayPlannedNames.isNotEmpty() && !input.hasFinishedWorkoutToday) {
            val missedTrigger = at(today, input.missedMinutesOfDay)
            if (missedTrigger > nowMillis) {
                items += NotificationPlanItem(
                    category = NotificationCategory.MISSED_WORKOUT,
                    title = "Тренировка ещё не записана",
                    body = "По плану сегодня: ${input.todayPlannedNames.joinToString(", ")}",
                    triggerAtEpochMillis = missedTrigger,
                )
            }
        }

        if (input.enableWeight) {
            val todayWeight = at(today, input.weightMinutesOfDay)
            if (!input.hasMeasurementToday && todayWeight > nowMillis) {
                items += NotificationPlanItem(
                    category = NotificationCategory.WEIGHT_REMINDER,
                    title = "Время взвеситься",
                    body = "Запишите утренний вес, чтобы следить за динамикой",
                    triggerAtEpochMillis = todayWeight,
                )
            } else {
                val tomorrowWeight = at(tomorrow, input.weightMinutesOfDay)
                if (tomorrowWeight > nowMillis) {
                    items += NotificationPlanItem(
                        category = NotificationCategory.WEIGHT_REMINDER,
                        title = "Время взвеситься",
                        body = "Запишите утренний вес, чтобы следить за динамикой",
                        triggerAtEpochMillis = tomorrowWeight,
                    )
                }
            }
        }

        return items
    }
}
