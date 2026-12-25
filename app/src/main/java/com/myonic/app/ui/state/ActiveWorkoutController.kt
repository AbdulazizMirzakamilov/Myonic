package com.myonic.app.ui.state

import android.content.Context
import android.os.SystemClock
import com.myonic.app.core.haptics.HapticController
import com.myonic.app.core.notification.MyonicNotificationService
import com.myonic.app.data.repository.WorkoutSessionRepository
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
 * Uses SystemClock.elapsedRealtime() + AlarmManager backup so rest finishes accurately even in Doze.
 */
@Singleton
class ActiveWorkoutController @Inject constructor(
    @ApplicationContext private val context: Context,
    private val sessionRepository: WorkoutSessionRepository,
    private val haptics: HapticController,
    private val notificationService: MyonicNotificationService,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val restPrefs by lazy {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    private val _bannerState = MutableStateFlow<ActiveWorkoutBannerState?>(null)
    val bannerState: StateFlow<ActiveWorkoutBannerState?> = _bannerState.asStateFlow()

    private val _restTimer = MutableStateFlow(RestTimerState())
    val restTimer: StateFlow<RestTimerState> = _restTimer.asStateFlow()

    private var activeSessionId: Long = 0L
    private var activeTitle: String = ""
    private var activeStartedAtMillis: Long = 0L
    private var restEndElapsedRealtime: Long = 0L
    @Volatile private var lastFiredRestEndRealtime: Long = 0L
    @Volatile private var isForeground: Boolean = true
    private var tickerJob: Job? = null

    init {
        restoreRestTimerState()
        scope.launch {
            sessionRepository.observeActiveSessionSummary().collect { entity ->
                if (entity == null) {
                    activeSessionId = 0L
                    activeTitle = ""
                    activeStartedAtMillis = 0L
                    _restTimer.value = RestTimerState()
                    restEndElapsedRealtime = 0L
                    persistRestTimerState(0L, 0, false, 0)
                    notificationService.cancelRestFinishedAlarm()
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
        restEndElapsedRealtime = SystemClock.elapsedRealtime() + clamped * 1000L
        _restTimer.value = RestTimerState(remainingSeconds = clamped, totalSeconds = clamped, isPaused = false)
        persistRestTimerState(restEndElapsedRealtime, clamped, false, 0)
        notificationService.scheduleRestFinishedAlarm(restEndElapsedRealtime, activeSessionId)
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
                val resolvedTotal = maxOf(nextTotal, nextRem)
                _restTimer.value = current.copy(remainingSeconds = nextRem, totalSeconds = resolvedTotal)
                persistRestTimerState(0L, resolvedTotal, true, nextRem)
                emitNow()
            }
        } else {
            restEndElapsedRealtime += deltaSeconds * 1000L
            val nextRem = ((restEndElapsedRealtime - SystemClock.elapsedRealtime() + 999L) / 1000L)
                .toInt()
                .coerceAtLeast(0)
            if (nextRem == 0) {
                skipRestTimer()
            } else {
                val resolvedTotal = maxOf(nextTotal, nextRem)
                _restTimer.value = RestTimerState(
                    remainingSeconds = nextRem,
                    totalSeconds = resolvedTotal,
                    isPaused = false,
                )
                persistRestTimerState(restEndElapsedRealtime, resolvedTotal, false, 0)
                notificationService.scheduleRestFinishedAlarm(restEndElapsedRealtime, activeSessionId)
                emitNow()
            }
        }
    }

    fun toggleRestPause() {
        val current = _restTimer.value
        if (!current.isRunning) return
        if (current.isPaused) {
            restEndElapsedRealtime = SystemClock.elapsedRealtime() + current.remainingSeconds * 1000L
            _restTimer.value = current.copy(isPaused = false)
            persistRestTimerState(restEndElapsedRealtime, current.totalSeconds, false, 0)
            notificationService.scheduleRestFinishedAlarm(restEndElapsedRealtime, activeSessionId)
            ensureTicker()
        } else {
            val rem = ((restEndElapsedRealtime - SystemClock.elapsedRealtime() + 999L) / 1000L)
                .toInt()
                .coerceAtLeast(0)
            notificationService.cancelRestFinishedAlarm()
            _restTimer.value = current.copy(remainingSeconds = rem, isPaused = true)
            persistRestTimerState(0L, current.totalSeconds, true, rem)
        }
        emitNow()
    }

    fun skipRestTimer() {
        restEndElapsedRealtime = 0L
        notificationService.cancelRestFinishedAlarm()
        _restTimer.value = RestTimerState()
        persistRestTimerState(0L, 0, false, 0)
        emitNow()
        stopTickerIfIdle()
    }

    fun setForeground(inForeground: Boolean) {
        isForeground = inForeground
        if (inForeground) {
            syncOnResume()
        } else {
            tickerJob?.cancel()
            tickerJob = null
        }
    }

    fun syncOnResume() {
        if (activeSessionId > 0L || _restTimer.value.isRunning) {
            tick()
            ensureTicker()
        }
    }

    /**
     * Ensures AlarmManager and the foreground 1Hz ticker cannot double-fire haptics/notification.
     */
    fun tryClaimRestFinished(endElapsedRealtime: Long): Boolean {
        if (endElapsedRealtime > 0L && lastFiredRestEndRealtime == endElapsedRealtime) return false
        lastFiredRestEndRealtime = if (endElapsedRealtime > 0L) endElapsedRealtime else SystemClock.elapsedRealtime()
        return true
    }

    private fun restoreRestTimerState() {
        val total = restPrefs.getInt(KEY_TOTAL_SEC, 0)
        val paused = restPrefs.getBoolean(KEY_PAUSED, false)
        if (paused) {
            val pausedRem = restPrefs.getInt(KEY_PAUSED_REM, 0)
            if (pausedRem > 0 && total > 0) {
                _restTimer.value = RestTimerState(remainingSeconds = pausedRem, totalSeconds = total, isPaused = true)
            }
            return
        }
        val endElapsed = restPrefs.getLong(KEY_END_ELAPSED, 0L)
        if (endElapsed > 0L && total > 0) {
            val rem = ((endElapsed - SystemClock.elapsedRealtime() + 999L) / 1000L).toInt()
            if (rem > 0) {
                restEndElapsedRealtime = endElapsed
                _restTimer.value = RestTimerState(remainingSeconds = rem, totalSeconds = total, isPaused = false)
            } else {
                persistRestTimerState(0L, 0, false, 0)
            }
        }
    }

    private fun persistRestTimerState(endElapsed: Long, totalSec: Int, paused: Boolean, pausedRem: Int) {
        restPrefs.edit()
            .putLong(KEY_END_ELAPSED, endElapsed)
            .putInt(KEY_TOTAL_SEC, totalSec)
            .putBoolean(KEY_PAUSED, paused)
            .putInt(KEY_PAUSED_REM, pausedRem)
            .apply()
    }

    private fun ensureTicker() {
        if (!isForeground) return
        if (tickerJob?.isActive == true) return
        tickerJob = scope.launch {
            while (isActive && isForeground && (activeSessionId > 0L || (_restTimer.value.isRunning && !_restTimer.value.isPaused))) {
                delay(1000L)
                tick()
            }
        }
    }

    private fun stopTickerIfIdle() {
        if (!isForeground || (activeSessionId == 0L && (!_restTimer.value.isRunning || _restTimer.value.isPaused))) {
            tickerJob?.cancel()
            tickerJob = null
        }
    }

    private fun tick() {
        val currentRest = _restTimer.value
        if (currentRest.isRunning && !currentRest.isPaused) {
            val finishedEnd = restEndElapsedRealtime
            val rem = ((finishedEnd - SystemClock.elapsedRealtime() + 999L) / 1000L).toInt()
            if (rem <= 0) {
                restEndElapsedRealtime = 0L
                _restTimer.value = RestTimerState()
                persistRestTimerState(0L, 0, false, 0)
                notificationService.cancelRestFinishedAlarm()
                if (tryClaimRestFinished(finishedEnd)) {
                    haptics.timerDone()
                    notificationService.showRestFinishedNotification(activeSessionId)
                }
            } else {
                _restTimer.value = currentRest.copy(remainingSeconds = rem)
            }
        }
        emitNow()
        stopTickerIfIdle()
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

    companion object {
        private const val PREFS_NAME = "myonic_rest_timer"
        private const val KEY_END_ELAPSED = "rest_end_elapsed"
        private const val KEY_TOTAL_SEC = "rest_total_sec"
        private const val KEY_PAUSED = "rest_paused"
        private const val KEY_PAUSED_REM = "rest_paused_rem"
    }
}
