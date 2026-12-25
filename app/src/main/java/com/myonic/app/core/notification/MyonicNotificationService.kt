package com.myonic.app.core.notification

import android.app.AlarmManager
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.myonic.app.MainActivity
import com.myonic.app.R
import com.myonic.app.data.preferences.AppPreferences
import com.myonic.app.data.repository.BodyMeasurementRepository
import com.myonic.app.data.repository.ScheduleRepository
import com.myonic.app.data.repository.WorkoutSessionRepository
import com.myonic.app.domain.model.NotificationCategory
import com.myonic.app.domain.notification.NotificationScheduleInput
import com.myonic.app.domain.notification.NotificationScheduler
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.LocalDate
import java.time.ZonedDateTime
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class MyonicNotificationService @Inject constructor(
    @ApplicationContext private val context: Context,
    private val preferences: AppPreferences,
    private val scheduleRepo: ScheduleRepository,
    private val sessionRepo: WorkoutSessionRepository,
    private val measurementRepo: BodyMeasurementRepository,
) {
    private val syncMutex = Mutex()

    suspend fun syncScheduledReminders() = syncMutex.withLock {
        NotificationChannels.ensureAll(context)
        val settings = preferences.settings.first()
        cancelScheduledReminders()

        if (!settings.enableUpcomingReminders && !settings.enableMissedReminders && !settings.enableWeightReminders) {
            return@withLock
        }

        val now = ZonedDateTime.now()
        val today: LocalDate = now.toLocalDate()
        val tomorrow: LocalDate = today.plusDays(1)

        val plan = NotificationScheduler.buildPlan(
            NotificationScheduleInput(
                now = now,
                enableUpcoming = settings.enableUpcomingReminders,
                upcomingMinutesOfDay = settings.upcomingReminderMinutes,
                enableMissed = settings.enableMissedReminders,
                missedMinutesOfDay = settings.missedReminderMinutes,
                enableWeight = settings.enableWeightReminders,
                weightMinutesOfDay = settings.weightReminderMinutes,
                todayPlannedNames = scheduleRepo.getPlannedWorkoutNamesForDate(today),
                tomorrowPlannedNames = scheduleRepo.getPlannedWorkoutNamesForDate(tomorrow),
                hasFinishedWorkoutToday = sessionRepo.hasFinishedWorkoutOn(today),
                hasMeasurementToday = measurementRepo.hasMeasurementOn(today),
            )
        )

        val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return@withLock
        plan.forEach { item ->
            if (item.triggerAtEpochMillis <= System.currentTimeMillis() + 1500L) return@forEach
            val intent = Intent(context, NotificationAlarmReceiver::class.java).apply {
                putExtra(EXTRA_ID, item.category.id)
                putExtra(EXTRA_TITLE, item.title)
                putExtra(EXTRA_BODY, item.body)
                putExtra(EXTRA_CHANNEL, channelFor(item.category))
            }
            val pending = PendingIntent.getBroadcast(
                context,
                item.category.id,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            runCatching {
                if (alarmManager.canScheduleExactAlarms()) {
                    alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, item.triggerAtEpochMillis, pending)
                } else {
                    alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, item.triggerAtEpochMillis, pending)
                }
            }.onFailure {
                runCatching {
                    alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, item.triggerAtEpochMillis, pending)
                }
            }
        }
    }

    fun cancelScheduledReminders() {
        val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return
        listOf(
            NotificationCategory.UPCOMING_WORKOUT,
            NotificationCategory.MISSED_WORKOUT,
            NotificationCategory.WEIGHT_REMINDER,
        ).forEach { cat ->
            val intent = Intent(context, NotificationAlarmReceiver::class.java)
            val pending = PendingIntent.getBroadcast(
                context,
                cat.id,
                intent,
                PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE,
            )
            if (pending != null) {
                alarmManager.cancel(pending)
                pending.cancel()
            }
        }
    }

    fun canPostNotifications(): Boolean {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return false
        return manager.areNotificationsEnabled()
    }

    fun canScheduleExactAlarms(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            context.getSystemService(AlarmManager::class.java)?.canScheduleExactAlarms() == true
        } else {
            true
        }
    }

    fun showImmediate(
        id: Int = NotificationCategory.GENERAL.id,
        title: String,
        body: String,
        channelId: String = NotificationChannels.GENERAL,
    ) {
        NotificationChannels.ensureAll(context)
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        if (!manager.areNotificationsEnabled()) return
        val tapIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val tapPending = PendingIntent.getActivity(
            context,
            id,
            tapIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_notification_myonic)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setContentIntent(tapPending)
            .setAutoCancel(true)
            .setPriority(
                if (channelId == NotificationChannels.WORKOUTS || channelId == NotificationChannels.MISSED) {
                    NotificationCompat.PRIORITY_HIGH
                } else {
                    NotificationCompat.PRIORITY_DEFAULT
                }
            )
            .build()
        manager.notify(id, notification)
    }

    companion object {
        const val EXTRA_ID = "notif_id"
        const val EXTRA_TITLE = "notif_title"
        const val EXTRA_BODY = "notif_body"
        const val EXTRA_CHANNEL = "notif_channel"

        fun channelFor(category: NotificationCategory): String = when (category) {
            NotificationCategory.UPCOMING_WORKOUT -> NotificationChannels.WORKOUTS
            NotificationCategory.MISSED_WORKOUT -> NotificationChannels.MISSED
            NotificationCategory.WEIGHT_REMINDER -> NotificationChannels.MEASUREMENTS
            NotificationCategory.REST_FINISHED -> NotificationChannels.REST
            NotificationCategory.GENERAL -> NotificationChannels.GENERAL
        }
    }
}
