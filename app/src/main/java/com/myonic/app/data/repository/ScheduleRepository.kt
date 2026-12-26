package com.myonic.app.data.repository

import androidx.room.withTransaction
import com.myonic.app.R
import com.myonic.app.core.format.Formatters
import com.myonic.app.core.format.RussianPlural
import com.myonic.app.core.i18n.AppStrings
import com.myonic.app.core.time.DateTimeUtils
import com.myonic.app.data.local.MyonicDatabase
import com.myonic.app.data.local.dao.ExerciseDao
import com.myonic.app.data.local.dao.ProgramDao
import com.myonic.app.data.local.dao.ScheduleDao
import com.myonic.app.data.local.dao.SessionDao
import com.myonic.app.data.local.entity.ScheduledWorkoutEntity
import com.myonic.app.domain.model.CalendarDayIndicators
import com.myonic.app.domain.model.CalendarWorkoutItem
import com.myonic.app.domain.model.CalendarWorkoutStatus
import com.myonic.app.domain.model.ScheduledWorkoutStatus
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Handles workout schedule generation, rescheduling, cancellation, and calendar day items.
 * Fixes MAUI bugs:
 *  - Completed workouts match strictly by ScheduledWorkoutId (no false title collision with free workouts).
 *  - Indicators allow simultaneous Completed + Planned/Missed dots on multi-workout days.
 *  - Schedule queries strictly respect IsArchived = 0 and primary IsActive = 1 precedence.
 */
@Singleton
class ScheduleRepository @Inject constructor(
    private val db: MyonicDatabase,
    private val programDao: ProgramDao,
    private val scheduleDao: ScheduleDao,
    private val sessionDao: SessionDao,
    private val exerciseDao: ExerciseDao,
    private val appStrings: AppStrings,
) {
    private suspend fun activeProgramsForSchedule() =
        programDao.getActivePrograms().let { active ->
            val primary = active.filter { it.isActive }
            primary.ifEmpty { active }
        }

    suspend fun ensureScheduledForRange(
        start: LocalDate,
        end: LocalDate,
        today: LocalDate = LocalDate.now(),
    ) = db.withTransaction {
        val effectiveStart = if (start.isBefore(today)) today else start
        if (end.isBefore(effectiveStart)) return@withTransaction
        val programs = activeProgramsForSchedule()
        if (programs.isEmpty()) return@withTransaction
        val programsById = programs.associateBy { it.id }
        val workouts = programDao.getAllWorkouts().filter {
            it.programId in programsById.keys && it.defaultDayOfWeek != null
        }
        if (workouts.isEmpty()) return@withTransaction

        val touching = scheduleDao.getTouchingRange(effectiveStart.toEpochDay(), end.toEpochDay())
        val occupied = mutableSetOf<Pair<Long, Long>>()
        touching.forEach { sw ->
            occupied += sw.programWorkoutId to sw.dateEpochDay
            sw.originalDateEpochDay?.let { occupied += sw.programWorkoutId to it }
        }

        var date = effectiveStart
        while (!date.isAfter(end)) {
            val dayValue = date.dayOfWeek.value
            val epochDay = date.toEpochDay()
            workouts.forEach { pw ->
                val createdDay = programsById[pw.programId]?.createdAtEpochDay ?: 0L
                if (
                    pw.defaultDayOfWeek == dayValue &&
                    epochDay >= createdDay &&
                    (pw.id to epochDay) !in occupied
                ) {
                    scheduleDao.insertIgnore(
                        ScheduledWorkoutEntity(
                            programWorkoutId = pw.id,
                            dateEpochDay = epochDay,
                            originalDateEpochDay = epochDay,
                            status = ScheduledWorkoutStatus.PLANNED.dbValue,
                        )
                    )
                    occupied += pw.id to epochDay
                }
            }
            date = date.plusDays(1)
        }
    }

    suspend fun getIndicatorsForRange(
        start: LocalDate,
        end: LocalDate,
        today: LocalDate = LocalDate.now(),
    ): Map<LocalDate, CalendarDayIndicators> {
        ensureScheduledForRange(start, end, today)
        val zone = ZoneId.systemDefault()
        val startMillis = DateTimeUtils.startOfDayEpochMillis(start, zone)
        val endMillis = DateTimeUtils.startOfDayEpochMillis(end.plusDays(1), zone) - 1

        val activePrograms = activeProgramsForSchedule().associateBy { it.id }
        val workoutsById = programDao.getAllWorkouts()
            .filter { it.programId in activePrograms.keys }
            .associateBy { it.id }

        val completedSessions = sessionDao.getCompletedInRange(startMillis, endMillis)
        val completedDays = completedSessions
            .map { DateTimeUtils.instantToLocalDate(it.finishedAtMillis ?: it.startedAtMillis, zone) }
            .toSet()
        val completedScheduledIds = completedSessions.mapNotNull { it.scheduledWorkoutId }.toSet()

        val scheduled = scheduleDao.getForRange(start.toEpochDay(), end.toEpochDay())
            .filter { sw ->
                val pw = workoutsById[sw.programWorkoutId] ?: return@filter false
                val program = activePrograms[pw.programId] ?: return@filter false
                val isPhantomPast = sw.status == ScheduledWorkoutStatus.PLANNED.dbValue &&
                    sw.dateEpochDay < program.createdAtEpochDay &&
                    (sw.originalDateEpochDay == null || sw.originalDateEpochDay < program.createdAtEpochDay)
                sw.status != ScheduledWorkoutStatus.CANCELLED.dbValue && !isPhantomPast
            }

        val map = mutableMapOf<LocalDate, CalendarDayIndicators>()
        var d = start
        while (!d.isAfter(end)) {
            val epochDay = d.toEpochDay()
            val dayScheduled = scheduled.filter {
                it.dateEpochDay == epochDay &&
                    it.status != ScheduledWorkoutStatus.COMPLETED.dbValue &&
                    it.id !in completedScheduledIds
            }
            val hasCompleted = d in completedDays
            val hasMissed = dayScheduled.isNotEmpty() && d.isBefore(today)
            val hasPlanned = dayScheduled.isNotEmpty() && !d.isBefore(today)
            if (hasCompleted || hasMissed || hasPlanned) {
                map[d] = CalendarDayIndicators(
                    date = d,
                    hasCompleted = hasCompleted,
                    hasPlanned = hasPlanned,
                    hasMissed = hasMissed,
                )
            }
            d = d.plusDays(1)
        }
        return map
    }

    suspend fun getWorkoutsForDate(
        date: LocalDate,
        today: LocalDate = LocalDate.now(),
    ): List<CalendarWorkoutItem> {
        ensureScheduledForRange(date, date, today)
        val zone = ZoneId.systemDefault()
        val startMillis = DateTimeUtils.startOfDayEpochMillis(date, zone)
        val endMillis = DateTimeUtils.startOfDayEpochMillis(date.plusDays(1), zone) - 1

        val exById = exerciseDao.getAll().associateBy { it.id }
        val activePrograms = activeProgramsForSchedule().associateBy { it.id }
        val workoutsById = programDao.getAllWorkouts().associateBy { it.id }
        val allPeByWorkout = programDao.getAllProgramExercises().groupBy { it.programWorkoutId }

        val completedSessions = sessionDao.getCompletedInRange(startMillis, endMillis)
        val completedScheduledIds = completedSessions.mapNotNull { it.scheduledWorkoutId }.toSet()

        val locale = appStrings.locale()
        val items = mutableListOf<CalendarWorkoutItem>()

        // Completed sessions (batched to avoid N+1 queries)
        val completedIds = completedSessions.map { it.id }
        val weBySession = if (completedIds.isEmpty()) emptyMap() else {
            sessionDao.getExercisesForSessions(completedIds).groupBy { it.workoutSessionId }
        }
        val allCompletedWeIds = weBySession.values.flatten().map { it.id }
        val setsByWe = if (allCompletedWeIds.isEmpty()) emptyMap() else {
            sessionDao.getSetsForWorkoutExercises(allCompletedWeIds).groupBy { it.workoutExerciseId }
        }
        completedSessions.forEach { session ->
            val weList = weBySession[session.id].orEmpty()
            val sets = weList.flatMap { setsByWe[it.id].orEmpty() }
            val finishedAt = session.finishedAtMillis ?: session.startedAtMillis
            val durationMin = ((finishedAt - session.startedAtMillis) / 60_000L).coerceAtLeast(0L)
            val totalVolume = sets.sumOf { it.weight * it.reps }
            val preview = weList.take(4).map { we ->
                val name = exById[we.exerciseId]?.let { appStrings.exerciseName(it.name) }
                    ?: appStrings.get(R.string.dom_default_exercise)
                val count = setsByWe[we.id].orEmpty().size
                "$name • ${RussianPlural.sets(count, locale)}"
            }
            items += CalendarWorkoutItem(
                key = "session_${session.id}",
                date = date,
                status = CalendarWorkoutStatus.COMPLETED,
                title = session.title,
                subtitle = "${DateTimeUtils.instantToTimeText(session.startedAtMillis, zone)} • ${Formatters.durationHuman(durationMin, locale)}",
                sessionId = session.id,
                scheduledWorkoutId = session.scheduledWorkoutId,
                startedAtEpochMillis = session.startedAtMillis,
                finishedAtEpochMillis = finishedAt,
                durationMinutes = durationMin,
                totalSets = sets.size,
                totalVolumeKg = totalVolume,
                previewLines = preview,
            )
        }

        // Planned / Missed workouts
        val scheduled = scheduleDao.getForRange(date.toEpochDay(), date.toEpochDay())
            .filter { sw ->
                val pw = workoutsById[sw.programWorkoutId] ?: return@filter false
                val program = activePrograms[pw.programId] ?: return@filter false
                val isPhantomPast = sw.dateEpochDay < program.createdAtEpochDay &&
                    (sw.originalDateEpochDay == null || sw.originalDateEpochDay < program.createdAtEpochDay)
                sw.status == ScheduledWorkoutStatus.PLANNED.dbValue &&
                    sw.id !in completedScheduledIds &&
                    !isPhantomPast
            }

        scheduled.forEach { sw ->
            val pw = workoutsById[sw.programWorkoutId] ?: return@forEach
            val program = activePrograms[pw.programId]
            val peList = allPeByWorkout[pw.id].orEmpty().sortedBy { it.orderIndex }
            val status = if (date.isBefore(today)) CalendarWorkoutStatus.MISSED else CalendarWorkoutStatus.PLANNED
            val preview = peList.take(4).map { pe ->
                val name = exById[pe.exerciseId]?.let { appStrings.exerciseName(it.name) }
                    ?: appStrings.get(R.string.dom_default_exercise)
                val weightText = pe.weight?.takeIf { it > 0 }?.let { " • ${Formatters.weight(it, locale)}" }.orEmpty()
                "$name (${pe.sets}×${pe.reps}$weightText)"
            }
            items += CalendarWorkoutItem(
                key = "sched_${sw.id}",
                date = date,
                status = status,
                title = pw.name,
                subtitle = buildString {
                    append(program?.name ?: appStrings.get(R.string.dom_default_program))
                    append(" • ")
                    append(RussianPlural.exercises(peList.size, locale))
                },
                scheduledWorkoutId = sw.id,
                programWorkoutId = pw.id,
                previewLines = preview,
            )
        }

        return items
    }

    suspend fun getPlannedWorkoutNamesForRange(
        start: LocalDate,
        end: LocalDate,
    ): Map<LocalDate, List<String>> {
        if (end.isBefore(start)) return emptyMap()
        ensureScheduledForRange(start, end)
        val activeProgramIds = activeProgramsForSchedule().map { it.id }.toSet()
        if (activeProgramIds.isEmpty()) return emptyMap()
        val workoutsById = programDao.getAllWorkouts().associateBy { it.id }
        return scheduleDao.getForRange(start.toEpochDay(), end.toEpochDay())
            .asSequence()
            .filter { it.status == ScheduledWorkoutStatus.PLANNED.dbValue }
            .mapNotNull { sw ->
                val pw = workoutsById[sw.programWorkoutId] ?: return@mapNotNull null
                if (pw.programId in activeProgramIds) {
                    LocalDate.ofEpochDay(sw.dateEpochDay) to pw.name
                } else {
                    null
                }
            }
            .groupBy(keySelector = { it.first }, valueTransform = { it.second })
    }

    suspend fun getPlannedWorkoutNamesForDate(date: LocalDate): List<String> =
        getPlannedWorkoutNamesForRange(date, date)[date].orEmpty()

    suspend fun reschedule(scheduledWorkoutId: Long, targetDate: LocalDate) = db.withTransaction {
        val current = scheduleDao.getById(scheduledWorkoutId) ?: return@withTransaction
        val targetDay = targetDate.toEpochDay()
        if (current.dateEpochDay == targetDay) return@withTransaction

        val conflict = scheduleDao.getByWorkoutAndDate(current.programWorkoutId, targetDay)
        if (conflict != null) {
            if (conflict.status == ScheduledWorkoutStatus.CANCELLED.dbValue) {
                scheduleDao.update(
                    conflict.copy(
                        status = ScheduledWorkoutStatus.PLANNED.dbValue,
                        originalDateEpochDay = current.originalDateEpochDay ?: current.dateEpochDay,
                    )
                )
                sessionDao.repointScheduledWorkout(current.id, conflict.id)
            } else if (conflict.status != ScheduledWorkoutStatus.COMPLETED.dbValue) {
                sessionDao.repointScheduledWorkout(current.id, conflict.id)
            }
            scheduleDao.updateStatus(current.id, ScheduledWorkoutStatus.CANCELLED.dbValue)
        } else {
            scheduleDao.update(
                current.copy(
                    dateEpochDay = targetDay,
                    originalDateEpochDay = current.originalDateEpochDay ?: current.dateEpochDay,
                    status = ScheduledWorkoutStatus.PLANNED.dbValue,
                )
            )
        }
    }

    suspend fun cancelScheduled(scheduledWorkoutId: Long) = db.withTransaction {
        scheduleDao.updateStatus(scheduledWorkoutId, ScheduledWorkoutStatus.CANCELLED.dbValue)
    }
}
