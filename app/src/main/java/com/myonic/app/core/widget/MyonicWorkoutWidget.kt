package com.myonic.app.core.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.myonic.app.MainActivity
import com.myonic.app.R
import com.myonic.app.core.format.RussianPlural
import com.myonic.app.core.i18n.LocaleHelper
import com.myonic.app.core.notification.MyonicNotificationService
import com.myonic.app.core.time.DateTimeUtils
import com.myonic.app.data.local.MyonicDatabase
import com.myonic.app.data.repository.ScheduleRepository
import com.myonic.app.domain.analysis.WorkoutStreakCalculator
import com.myonic.app.domain.model.ScheduledWorkoutStatus
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.time.LocalDate

class MyonicWorkoutWidget : AppWidgetProvider() {

    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface WidgetEntryPoint {
        fun database(): MyonicDatabase
        fun scheduleRepository(): ScheduleRepository
    }

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        if (appWidgetIds.isEmpty()) return
        val pendingResult = goAsync()
        val appContext = context.applicationContext
        widgetScope.launch {
            try {
                withTimeoutOrNull(8_000L) {
                    val data = loadWidgetData(appContext)
                    appWidgetIds.forEach { id ->
                        appWidgetManager.updateAppWidget(id, buildRemoteViews(appContext, data))
                    }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    private data class WidgetData(
        val title: String,
        val subtitle: String,
        val streakText: String,
        val buttonLabel: String,
        val activeSessionId: Long = 0L,
        val programWorkoutId: Long = 0L,
        val scheduledWorkoutId: Long = 0L,
    )

    private suspend fun loadWidgetData(context: Context): WidgetData {
        val locCtx = LocaleHelper.localizedContext(context)
        val locale = LocaleHelper.currentLocale(locCtx)
        val entry = EntryPointAccessors.fromApplication(context, WidgetEntryPoint::class.java)
        val db = entry.database()
        val scheduleRepo = entry.scheduleRepository()
        val today = LocalDate.now()

        val finishTimestamps = runCatching { db.sessionDao().getCompletedFinishTimestamps() }
            .getOrDefault(emptyList())
        val streak = WorkoutStreakCalculator.computeWeekStreak(finishTimestamps, today)
        val streakText = locCtx.getString(R.string.feat_prof_streak_weeks, streak)

        val activeSession = runCatching { db.sessionDao().getActiveSessions().firstOrNull() }.getOrNull()
        if (activeSession != null) {
            return WidgetData(
                title = activeSession.title.ifBlank { locCtx.getString(R.string.dom_free_workout) },
                subtitle = locCtx.getString(R.string.feat_widget_active_subtitle),
                streakText = streakText,
                buttonLabel = locCtx.getString(R.string.feat_widget_resume),
                activeSessionId = activeSession.id,
            )
        }

        val end = today.plusDays(LOOKAHEAD_DAYS)
        runCatching { scheduleRepo.ensureScheduledForRange(today, end, today) }

        val activePrograms = db.programDao().getActivePrograms().let { list ->
            val primary = list.filter { it.isActive }
            primary.ifEmpty { list }
        }
        val activeProgramIds = activePrograms.map { it.id }.toSet()
        val programsById = activePrograms.associateBy { it.id }
        val workoutsById = db.programDao().getAllWorkouts().associateBy { it.id }

        val completedSessions = db.sessionDao().getCompletedSessions()
        val completedScheduledIds = completedSessions.mapNotNull { it.scheduledWorkoutId }.toSet()

        val nextScheduled = db.scheduleDao()
            .getForRange(today.toEpochDay(), end.toEpochDay())
            .asSequence()
            .filter { sw ->
                sw.status == ScheduledWorkoutStatus.PLANNED.dbValue &&
                    sw.id !in completedScheduledIds &&
                    workoutsById[sw.programWorkoutId]?.programId in activeProgramIds
            }
            .sortedWith(compareBy({ it.dateEpochDay }, { it.id }))
            .firstOrNull()

        if (nextScheduled != null) {
            val pw = workoutsById[nextScheduled.programWorkoutId]
            if (pw != null) {
                val date = LocalDate.ofEpochDay(nextScheduled.dateEpochDay)
                val dateLabel = when (date) {
                    today -> locCtx.getString(R.string.feat_widget_today)
                    today.plusDays(1) -> locCtx.getString(R.string.feat_widget_tomorrow)
                    else -> "${DateTimeUtils.dayOfWeekShort(date.dayOfWeek, locale)}, ${DateTimeUtils.formatShortDate(date, locale)}"
                }
                val exCount = db.programDao().getExercisesForWorkout(pw.id).size
                val programName = programsById[pw.programId]?.name
                val subtitle = buildString {
                    append(dateLabel)
                    if (exCount > 0) {
                        append(" • ")
                        append(RussianPlural.exercises(exCount, locale))
                    } else if (!programName.isNullOrBlank()) {
                        append(" • ")
                        append(programName)
                    }
                }
                return WidgetData(
                    title = pw.name,
                    subtitle = subtitle,
                    streakText = streakText,
                    buttonLabel = locCtx.getString(R.string.action_start),
                    programWorkoutId = pw.id,
                    scheduledWorkoutId = nextScheduled.id,
                )
            }
        }

        return WidgetData(
            title = locCtx.getString(R.string.feat_widget_empty_title),
            subtitle = locCtx.getString(R.string.feat_widget_empty_subtitle),
            streakText = streakText,
            buttonLabel = locCtx.getString(R.string.action_start),
        )
    }

    private fun buildRemoteViews(context: Context, data: WidgetData): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_myonic)
        views.setTextViewText(R.id.widget_streak_text, data.streakText)
        views.setTextViewText(R.id.widget_title, data.title)
        views.setTextViewText(R.id.widget_subtitle, data.subtitle)
        views.setTextViewText(R.id.widget_start_text, data.buttonLabel)

        val openAppIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val openAppPending = PendingIntent.getActivity(
            context,
            REQ_OPEN_APP,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        views.setOnClickPendingIntent(R.id.widget_root, openAppPending)

        val startIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            when {
                data.activeSessionId > 0L -> {
                    putExtra(MyonicNotificationService.EXTRA_OPEN_SESSION_ID, data.activeSessionId)
                }
                data.programWorkoutId > 0L -> {
                    putExtra(EXTRA_QUICK_START_WORKOUT_ID, data.programWorkoutId)
                    putExtra(EXTRA_QUICK_START_SCHEDULED_ID, data.scheduledWorkoutId)
                }
                else -> {
                    putExtra(EXTRA_QUICK_START_FREE, true)
                }
            }
        }
        val startPending = PendingIntent.getActivity(
            context,
            REQ_QUICK_START,
            startIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        views.setOnClickPendingIntent(R.id.widget_start_btn, startPending)
        return views
    }

    companion object {
        const val EXTRA_QUICK_START_WORKOUT_ID = "widget_quick_start_workout_id"
        const val EXTRA_QUICK_START_SCHEDULED_ID = "widget_quick_start_scheduled_id"
        const val EXTRA_QUICK_START_FREE = "widget_quick_start_free"

        private const val LOOKAHEAD_DAYS = 14L
        private const val REQ_OPEN_APP = 4100
        private const val REQ_QUICK_START = 4101

        private val widgetScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

        fun refreshAll(context: Context) {
            runCatching {
                val appContext = context.applicationContext
                val manager = AppWidgetManager.getInstance(appContext) ?: return
                val ids = manager.getAppWidgetIds(ComponentName(appContext, MyonicWorkoutWidget::class.java))
                if (ids.isEmpty()) return
                val intent = Intent(appContext, MyonicWorkoutWidget::class.java).apply {
                    action = AppWidgetManager.ACTION_APPWIDGET_UPDATE
                    putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids)
                }
                appContext.sendBroadcast(intent)
            }
        }
    }
}
