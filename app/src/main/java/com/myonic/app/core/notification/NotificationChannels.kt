package com.myonic.app.core.notification

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context

object NotificationChannels {
    const val WORKOUTS = "channel_workouts"
    const val MISSED = "channel_missed"
    const val MEASUREMENTS = "channel_measurements"
    const val REST = "channel_rest"
    const val GENERAL = "channel_general"

    fun ensureAll(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val channels = listOf(
            NotificationChannel(
                WORKOUTS,
                "Тренировки",
                NotificationManager.IMPORTANCE_HIGH,
            ).apply { description = "Напоминания о запланированных тренировках" },
            NotificationChannel(
                MISSED,
                "Пропущенные тренировки",
                NotificationManager.IMPORTANCE_HIGH,
            ).apply { description = "Напоминания, если тренировка сегодня ещё не выполнена" },
            NotificationChannel(
                MEASUREMENTS,
                "Замеры и вес",
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply { description = "Ежедневное напоминание о взвешивании" },
            NotificationChannel(
                REST,
                "Таймер отдыха",
                NotificationManager.IMPORTANCE_HIGH,
            ).apply { description = "Оповещение о завершении отдыха между подходами" },
            NotificationChannel(
                GENERAL,
                "Общие уведомления",
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply { description = "Системные уведомления Myonic" },
        )
        manager.createNotificationChannels(channels)
    }
}
