package com.myonic.app.core.haptics

import android.content.Context
import android.os.VibrationEffect
import android.os.VibratorManager
import com.myonic.app.data.preferences.AppPreferences
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class HapticController @Inject constructor(
    @ApplicationContext private val context: Context,
    private val preferences: AppPreferences,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var enabled: Boolean = true

    init {
        scope.launch {
            preferences.settings.collect { enabled = it.hapticsEnabled }
        }
    }

    private fun vibrator() = context.getSystemService(VibratorManager::class.java)?.defaultVibrator

    fun click() {
        if (!enabled) return
        runCatching {
            vibrator()?.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_CLICK))
        }
    }

    fun tick() {
        if (!enabled) return
        runCatching {
            vibrator()?.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_TICK))
        }
    }

    fun success() {
        if (!enabled) return
        runCatching {
            vibrator()?.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_HEAVY_CLICK))
        }
    }

    fun timerDone() {
        if (!enabled) return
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

    suspend fun refreshSync() {
        enabled = preferences.settings.first().hapticsEnabled
    }
}
