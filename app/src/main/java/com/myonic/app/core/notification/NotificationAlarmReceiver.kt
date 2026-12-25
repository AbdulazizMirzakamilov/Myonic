package com.myonic.app.core.notification

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.myonic.app.MainActivity
import com.myonic.app.R
import com.myonic.app.data.preferences.AppPreferences
import com.myonic.app.domain.model.NotificationCategory
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class NotificationAlarmReceiver : BroadcastReceiver() {

    @Inject
    lateinit var preferences: AppPreferences

    @Inject
    lateinit var notificationService: MyonicNotificationService

    override fun onReceive(context: Context, intent: Intent) {
        val pendingResult = goAsync()
        val id = intent.getIntExtra(MyonicNotificationService.EXTRA_ID, NotificationCategory.GENERAL.id)
        val title = intent.getStringExtra(MyonicNotificationService.EXTRA_TITLE) ?: "Myonic"
        val body = intent.getStringExtra(MyonicNotificationService.EXTRA_BODY) ?: ""
        val channelId = intent.getStringExtra(MyonicNotificationService.EXTRA_CHANNEL)
            ?: NotificationChannels.GENERAL

        CoroutineScope(Dispatchers.IO).launch {
            try {
                // Consistent default=false across preferences & receiver (fixes MAUI mismatch!)
                val settings = preferences.settings.first()
                val allowed = when (id) {
                    NotificationCategory.UPCOMING_WORKOUT.id -> settings.enableUpcomingReminders
                    NotificationCategory.MISSED_WORKOUT.id -> settings.enableMissedReminders
                    NotificationCategory.WEIGHT_REMINDER.id -> settings.enableWeightReminders
                    else -> true
                }
                if (allowed) {
                    NotificationChannels.ensureAll(context)
                    val manager = context.getSystemService(NotificationManager::class.java)
                    if (manager?.areNotificationsEnabled() == true) {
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
                            .setPriority(NotificationCompat.PRIORITY_HIGH)
                            .build()
                        manager.notify(id, notification)
                    }
                }
                // Schedule next day's reminder cleanly
                notificationService.syncScheduledReminders()
            } finally {
                pendingResult.finish()
            }
        }
    }
}
