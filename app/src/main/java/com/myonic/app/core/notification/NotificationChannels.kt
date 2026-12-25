package com.myonic.app.core.notification

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import com.myonic.app.R
import com.myonic.app.core.i18n.LocaleHelper

object NotificationChannels {
    const val WORKOUTS = "channel_workouts"
    const val MISSED = "channel_missed"
    const val MEASUREMENTS = "channel_measurements"
    const val REST = "channel_rest"
    const val GENERAL = "channel_general"

    fun ensureAll(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val ctx = LocaleHelper.localizedContext(context)
        val channels = listOf(
            NotificationChannel(
                WORKOUTS,
                ctx.getString(R.string.notif_channel_workouts),
                NotificationManager.IMPORTANCE_HIGH,
            ).apply { description = ctx.getString(R.string.notif_channel_workouts_desc) },
            NotificationChannel(
                MISSED,
                ctx.getString(R.string.notif_channel_missed),
                NotificationManager.IMPORTANCE_HIGH,
            ).apply { description = ctx.getString(R.string.notif_channel_missed_desc) },
            NotificationChannel(
                MEASUREMENTS,
                ctx.getString(R.string.notif_channel_measurements),
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply { description = ctx.getString(R.string.notif_channel_measurements_desc) },
            NotificationChannel(
                REST,
                ctx.getString(R.string.notif_channel_rest),
                NotificationManager.IMPORTANCE_HIGH,
            ).apply { description = ctx.getString(R.string.notif_channel_rest_desc) },
            NotificationChannel(
                GENERAL,
                ctx.getString(R.string.notif_channel_general),
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply { description = ctx.getString(R.string.notif_channel_general_desc) },
        )
        manager.createNotificationChannels(channels)
    }
}
