package com.myonic.app.core.notification

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.myonic.app.core.haptics.HapticController
import com.myonic.app.data.preferences.AppPreferences
import com.myonic.app.data.repository.BodyMeasurementRepository
import com.myonic.app.data.repository.ScheduleRepository
import com.myonic.app.data.repository.WorkoutSessionRepository
import com.myonic.app.domain.model.NotificationCategory
import com.myonic.app.ui.state.ActiveWorkoutController
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.time.LocalDate
import javax.inject.Inject

@AndroidEntryPoint
class NotificationAlarmReceiver : BroadcastReceiver() {

    @Inject lateinit var preferences: AppPreferences
    @Inject lateinit var notificationService: MyonicNotificationService
    @Inject lateinit var scheduleRepo: ScheduleRepository
    @Inject lateinit var sessionRepo: WorkoutSessionRepository
    @Inject lateinit var measurementRepo: BodyMeasurementRepository
    @Inject lateinit var haptics: HapticController
    @Inject lateinit var activeWorkoutController: ActiveWorkoutController

    override fun onReceive(context: Context, intent: Intent) {
        val pendingResult = goAsync()
        val id = intent.getIntExtra(MyonicNotificationService.EXTRA_ID, NotificationCategory.GENERAL.id)
        val title = intent.getStringExtra(MyonicNotificationService.EXTRA_TITLE) ?: "Myonic"
        val body = intent.getStringExtra(MyonicNotificationService.EXTRA_BODY) ?: ""
        val channelId = intent.getStringExtra(MyonicNotificationService.EXTRA_CHANNEL)
            ?: NotificationChannels.GENERAL
        val openSessionId = intent.getLongExtra(MyonicNotificationService.EXTRA_OPEN_SESSION_ID, 0L)

        CoroutineScope(Dispatchers.IO).launch {
            try {
                withTimeoutOrNull(8_000L) {
                    if (id == NotificationCategory.REST_FINISHED.id) {
                        val endElapsed = intent.getLongExtra(MyonicNotificationService.EXTRA_REST_END_ELAPSED, 0L)
                        if (activeWorkoutController.tryClaimRestFinished(endElapsed)) {
                            haptics.timerDone()
                            notificationService.showRestFinishedNotification(openSessionId)
                        }
                        return@withTimeoutOrNull
                    }

                    val settings = preferences.settings.first()
                    val today = LocalDate.now()
                    val shouldShow = when (id) {
                        NotificationCategory.UPCOMING_WORKOUT.id -> {
                            settings.enableUpcomingReminders &&
                                !sessionRepo.hasFinishedWorkoutOn(today) &&
                                scheduleRepo.getPlannedWorkoutNamesForDate(today).isNotEmpty()
                        }
                        NotificationCategory.MISSED_WORKOUT.id -> {
                            settings.enableMissedReminders &&
                                !sessionRepo.hasFinishedWorkoutOn(today) &&
                                scheduleRepo.getPlannedWorkoutNamesForDate(today).isNotEmpty()
                        }
                        NotificationCategory.WEIGHT_REMINDER.id -> {
                            settings.enableWeightReminders && !measurementRepo.hasMeasurementOn(today)
                        }
                        else -> true
                    }

                    if (shouldShow) {
                        notificationService.showImmediate(
                            id = id,
                            title = title,
                            body = body,
                            channelId = channelId,
                            openSessionId = openSessionId,
                        )
                    }
                    // Always re-schedule the next upcoming day cleanly
                    notificationService.syncScheduledReminders()
                }
            } catch (t: Throwable) {
                Log.e("MyonicNotif", "Alarm handling failed for id=$id", t)
            } finally {
                pendingResult.finish()
            }
        }
    }
}
