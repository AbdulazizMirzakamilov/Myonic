package com.myonic.app.ui.state

import android.app.NotificationManager
import android.content.Context
import androidx.core.app.NotificationCompat
import com.myonic.app.R
import com.myonic.app.core.haptics.HapticController
import com.myonic.app.core.notification.NotificationChannels
import com.myonic.app.data.repository.WorkoutSessionRepository
import com.myonic.app.domain.model.NotificationCategory
import com.myonic.app.ui.navigation.ActiveWorkoutBannerState
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

data class RestTimerState(
    val remainingSeconds: Int = 0,
    val totalSeconds: Int = 0,
    val isPaused: Boolean = false,
) {
    val isRunning: Boolean get() = remainingSeconds > 0
}

/**
 * Single global controller for the active workout session elapsed timer and rest timer.
 * Eliminates MAUI's dual 1-second timer bug and feeds both ActiveWorkoutMiniPill and ActiveWorkoutScreen.
 */
@Singleton
class ActiveWorkoutController @Inject constructor(
    @ApplicationContext private val context: Context,
    private val sessionRepository: WorkoutSessionRepository,
    private val haptics: HapticController,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _bannerState = MutableStateFlow<ActiveWorkoutBannerState?>(null)
    val bannerState: StateFlow<ActiveWorkoutBannerState?> = _bannerState.asStateFlow()

    private val _restTimer = MutableStateFlow(RestTimerState())
    val restTimer: StateFlow<RestTimerState> = _restTimer.asStateFlow()

    private var activeSessionId: Long = 0L
    private var activeTitle: String = ""
    private var activeStartedAtMillis: Long = 0L
    private var restEndAtMillis: Long = 0L
    private var tickerJob: Job? = null

    init {
        scope.launch {
            sessionRepository.observeActiveSessionSummary().collect { entity ->
                if (entity == null) {
                    activeSessionId = 0L
                    activeTitle = ""
                    activeStartedAtMillis = 0L
                    _restTimer.value = RestTimerState()
                    restEndAtMillis = 0L
                    _bannerState.value = null
                    stopTickerIfIdle()
                } else {
                    activeSessionId = entity.id
                    activeTitle = entity.title
                    activeStartedAtMillis = entity.startedAtMillis
                    emitNow()
                    ensureTicker()
                }
            }
        }
    }

    fun startRestTimer(seconds: Int) {
        val clamped = seconds.coerceIn(5, 600)
        restEndAtMillis = System.currentTimeMillis() + clamped * 1000L
        _restTimer.value = RestTimerState(remainingSeconds = clamped, totalSeconds = clamped, isPaused = false)
        emitNow()
        ensureTicker()
    }

    fun adjustRestTimer(deltaSeconds: Int) {
        val current = _restTimer.value
        if (current.totalSeconds <= 0 && deltaSeconds <= 0) return
        if (!current.isRunning) {
            if (deltaSeconds > 0) startRestTimer(deltaSeconds)
            return
        }
        val nextTotal = (current.totalSeconds + deltaSeconds).coerceAtLeast(15)
        if (current.isPaused) {
            val nextRem = (current.remainingSeconds + deltaSeconds).coerceAtLeast(0)
            if (nextRem == 0) {
                skipRestTimer()
            } else {
                _restTimer.value = current.copy(remainingSeconds = nextRem, totalSeconds = maxOf(nextTotal, nextRem))
                emitNow()
            }
        } else {
            restEndAtMillis += deltaSeconds * 1000L
            val nextRem = ((restEndAtMillis - System.currentTimeMillis() + 999L) / 1000L).toInt().coerceAtLeast(0)
            if (nextRem == 0) {
                skipRestTimer()
            } else {
                _restTimer.value = RestTimerState(remainingSeconds = nextRem, totalSeconds = maxOf(nextTotal, nextRem), isPaused = false)
                emitNow()
            }
        }
    }

    fun toggleRestPause() {
        val current = _restTimer.value
        if (!current.isRunning) return
        if (current.isPaused) {
            restEndAtMillis = System.currentTimeMillis() + current.remainingSeconds * 1000L
            _restTimer.value = current.copy(isPaused = false)
            ensureTicker()
        } else {
            val rem = ((restEndAtMillis - System.currentTimeMillis() + 999L) / 1000L).toInt().coerceAtLeast(0)
            _restTimer.value = current.copy(remainingSeconds = rem, isPaused = true)
        }
        emitNow()
    }

    fun skipRestTimer() {
        restEndAtMillis = 0L
        _restTimer.value = RestTimerState()
        emitNow()
        stopTickerIfIdle()
    }

    fun syncOnResume() {
        if (activeSessionId > 0L || _restTimer.value.isRunning) {
            tick()
            ensureTicker()
        }
    }

    private fun ensureTicker() {
        if (tickerJob?.isActive == true) return
        tickerJob = scope.launch {
            while (isActive && (activeSessionId > 0L || (_restTimer.value.isRunning && !_restTimer.value.isPaused))) {
                delay(1000L)
                tick()
            }
        }
    }

    private fun stopTickerIfIdle() {
        if (activeSessionId == 0L && (!_restTimer.value.isRunning || _restTimer.value.isPaused)) {
            tickerJob?.cancel()
            tickerJob = null
        }
    }

    private fun tick() {
        val currentRest = _restTimer.value
        if (currentRest.isRunning && !currentRest.isPaused) {
            val rem = ((restEndAtMillis - System.currentTimeMillis() + 999L) / 1000L).toInt()
            if (rem <= 0) {
                restEndAtMillis = 0L
                _restTimer.value = RestTimerState()
                onRestFinished()
            } else {
                _restTimer.value = currentRest.copy(remainingSeconds = rem)
            }
        }
        emitNow()
        stopTickerIfIdle()
    }

    private fun onRestFinished() {
        haptics.timerDone()
        runCatching {
            val manager = context.getSystemService(NotificationManager::class.java) ?: return
            if (!manager.areNotificationsEnabled()) return
            val notification = NotificationCompat.Builder(context, NotificationChannels.REST)
                .setSmallIcon(R.drawable.ic_notification_myonic)
                .setContentTitle("Отдых завершён")
                .setContentText("Пора выполнять следующий подход!")
                .setAutoCancel(true)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .build()
            manager.notify(NotificationCategory.REST_FINISHED.id, notification)
        }
    }

    private fun emitNow() {
        if (activeSessionId == 0L) {
            _bannerState.value = null
            return
        }
        val elapsed = ((System.currentTimeMillis() - activeStartedAtMillis) / 1000L).coerceAtLeast(0L)
        val rest = _restTimer.value
        _bannerState.update {
            ActiveWorkoutBannerState(
                sessionId = activeSessionId,
                title = activeTitle,
                elapsedSeconds = elapsed,
                restRemainingSeconds = rest.remainingSeconds,
                restTotalSeconds = rest.totalSeconds,
                isRestPaused = rest.isPaused,
            )
        }
    }
}
