package com.myonic.app.core.notification

import android.app.AlarmManager
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationCompat
import com.myonic.app.MainActivity
import com.myonic.app.R
import com.myonic.app.core.i18n.AppStrings
import com.myonic.app.core.widget.MyonicWorkoutWidget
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
    @param:ApplicationContext private val context: Context,
    private val preferences: AppPreferences,
    private val scheduleRepo: ScheduleRepository,
    private val sessionRepo: WorkoutSessionRepository,
    private val measurementRepo: BodyMeasurementRepository,
    private val appStrings: AppStrings,
) {
    private val syncMutex = Mutex()

    suspend fun syncScheduledReminders() = syncMutex.withLock {
        MyonicWorkoutWidget.refreshAll(context)
        NotificationChannels.ensureAll(context)
        val settings = preferences.settings.first()
        cancelScheduledReminders()

        if (!settings.enableUpcomingReminders && !settings.enableMissedReminders && !settings.enableWeightReminders) {
            return@withLock
        }

        val now = ZonedDateTime.now()
        val today: LocalDate = now.toLocalDate()
        val upcomingDays = scheduleRepo.getPlannedWorkoutNamesForRange(
            start = today,
            end = today.plusDays(NotificationScheduler.LOOKAHEAD_DAYS),
        )

        appStrings.localizedContext()
        val plan = NotificationScheduler.buildPlan(
            NotificationScheduleInput(
                now = now,
                enableUpcoming = settings.enableUpcomingReminders,
                upcomingMinutesOfDay = settings.upcomingReminderMinutes,
                enableMissed = settings.enableMissedReminders,
                missedMinutesOfDay = settings.missedReminderMinutes,
                enableWeight = settings.enableWeightReminders,
                weightMinutesOfDay = settings.weightReminderMinutes,
                upcomingDaysPlanned = upcomingDays,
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
            scheduleAlarmCompat(alarmManager, AlarmManager.RTC_WAKEUP, item.triggerAtEpochMillis, pending)
        }
    }

    fun scheduleRestFinishedAlarm(triggerAtElapsedRealtime: Long, sessionId: Long) {
        val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return
        val intent = Intent(context, NotificationAlarmReceiver::class.java).apply {
            putExtra(EXTRA_ID, NotificationCategory.REST_FINISHED.id)
            putExtra(EXTRA_TITLE, appStrings.get(R.string.dom_notif_rest_finished_title))
            putExtra(EXTRA_BODY, appStrings.get(R.string.dom_notif_rest_finished_body))
            putExtra(EXTRA_CHANNEL, NotificationChannels.REST)
            putExtra(EXTRA_OPEN_SESSION_ID, sessionId)
            putExtra(EXTRA_REST_END_ELAPSED, triggerAtElapsedRealtime)
        }
        val pending = PendingIntent.getBroadcast(
            context,
            NotificationCategory.REST_FINISHED.id,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        scheduleAlarmCompat(alarmManager, AlarmManager.ELAPSED_REALTIME_WAKEUP, triggerAtElapsedRealtime, pending)
    }

    fun cancelRestFinishedAlarm() {
        val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return
        val intent = Intent(context, NotificationAlarmReceiver::class.java)
        val pending = PendingIntent.getBroadcast(
            context,
            NotificationCategory.REST_FINISHED.id,
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE,
        )
        if (pending != null) {
            alarmManager.cancel(pending)
            pending.cancel()
        }
    }

    private fun scheduleAlarmCompat(
        alarmManager: AlarmManager,
        type: Int,
        triggerAt: Long,
        pending: PendingIntent,
    ) {
        runCatching {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarmManager.canScheduleExactAlarms()) {
                alarmManager.setExactAndAllowWhileIdle(type, triggerAt, pending)
            } else {
                alarmManager.setAndAllowWhileIdle(type, triggerAt, pending)
            }
        }.onFailure {
            runCatching { alarmManager.setAndAllowWhileIdle(type, triggerAt, pending) }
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

    fun openExactAlarmSettings(activityContext: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching {
                activityContext.startActivity(
                    Intent(
                        Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                        Uri.parse("package:${activityContext.packageName}"),
                    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }
        }
    }

    fun showRestFinishedNotification(sessionId: Long) {
        showImmediate(
            id = NotificationCategory.REST_FINISHED.id,
            title = appStrings.get(R.string.dom_notif_rest_finished_title),
            body = appStrings.get(R.string.dom_notif_rest_finished_body),
            channelId = NotificationChannels.REST,
            openSessionId = sessionId,
        )
    }

    fun showImmediate(
        id: Int = NotificationCategory.GENERAL.id,
        title: String,
        body: String,
        channelId: String = NotificationChannels.GENERAL,
        openSessionId: Long = 0L,
    ) {
        NotificationChannels.ensureAll(context)
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        if (!manager.areNotificationsEnabled()) return
        val tapIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            if (openSessionId > 0L) {
                putExtra(EXTRA_OPEN_SESSION_ID, openSessionId)
            }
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
                if (
                    channelId == NotificationChannels.WORKOUTS ||
                    channelId == NotificationChannels.MISSED ||
                    channelId == NotificationChannels.REST
                ) {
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
        const val EXTRA_OPEN_SESSION_ID = "open_session_id"
        const val EXTRA_REST_END_ELAPSED = "rest_end_elapsed"

        fun channelFor(category: NotificationCategory): String = when (category) {
            NotificationCategory.UPCOMING_WORKOUT -> NotificationChannels.WORKOUTS
            NotificationCategory.MISSED_WORKOUT -> NotificationChannels.MISSED
            NotificationCategory.WEIGHT_REMINDER -> NotificationChannels.MEASUREMENTS
            NotificationCategory.REST_FINISHED -> NotificationChannels.REST
            NotificationCategory.GENERAL -> NotificationChannels.GENERAL
        }
    }
}
