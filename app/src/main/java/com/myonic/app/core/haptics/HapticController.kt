package com.myonic.app.core.haptics

import android.content.Context
import android.os.VibrationEffect
import android.os.VibratorManager
import android.provider.Settings
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class HapticController @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private fun vibrator() = context.getSystemService(VibratorManager::class.java)?.defaultVibrator

    private fun isSystemTouchHapticsEnabled(): Boolean = runCatching {
        Settings.System.getInt(
            context.contentResolver,
            Settings.System.HAPTIC_FEEDBACK_ENABLED,
            1,
        ) != 0
    }.getOrDefault(true)

    fun click() {
        if (!isSystemTouchHapticsEnabled()) return
        runCatching {
            vibrator()?.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_CLICK))
        }
    }

    fun tick() {
        if (!isSystemTouchHapticsEnabled()) return
        runCatching {
            vibrator()?.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_TICK))
        }
    }

    fun success() {
        if (!isSystemTouchHapticsEnabled()) return
        runCatching {
            vibrator()?.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_HEAVY_CLICK))
        }
    }

    fun timerDone() {
        runCatching {
            vibrator()?.vibrate(
                VibrationEffect.createWaveform(
                    longArrayOf(0, 120, 90, 180),
                    intArrayOf(0, 200, 0, 255),
                    -1,
                )
            )
        }
    }
}
