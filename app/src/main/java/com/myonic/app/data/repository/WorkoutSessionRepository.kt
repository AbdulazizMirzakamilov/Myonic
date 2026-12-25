package com.myonic.app.data.repository

import androidx.room.withTransaction
import com.myonic.app.R
import com.myonic.app.core.format.Formatters
import com.myonic.app.core.i18n.AppStrings
import com.myonic.app.core.time.DateTimeUtils
import com.myonic.app.data.local.MyonicDatabase
import com.myonic.app.data.local.dao.ExerciseDao
import com.myonic.app.data.local.dao.PersonalRecordDao
import com.myonic.app.data.local.dao.ProgramDao
import com.myonic.app.data.local.dao.ScheduleDao
import com.myonic.app.data.local.dao.SessionDao
import com.myonic.app.data.local.entity.SetEntryEntity
import com.myonic.app.data.local.entity.WorkoutExerciseEntity
import com.myonic.app.data.local.entity.WorkoutSessionEntity
import com.myonic.app.domain.model.AnalyticsPeriod
import com.myonic.app.domain.model.AnalyticsSummary
import com.myonic.app.domain.model.CycleAdvancePrompt
import com.myonic.app.domain.model.ExerciseType
import com.myonic.app.domain.model.MuscleGroup
import com.myonic.app.domain.model.MuscleGroupDistributionItem
import com.myonic.app.domain.model.PreviousSetHint
import com.myonic.app.domain.model.ScheduledWorkoutStatus
import com.myonic.app.domain.model.SessionListItem
import com.myonic.app.domain.model.WeeklyVolumePoint
import com.myonic.app.domain.model.WorkoutExerciseDetail
import com.myonic.app.domain.model.WorkoutSessionFull
import com.myonic.app.domain.program.ProgramExerciseValidator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.roundToInt

data class AddSetResult(
    val setId: Long,
    val isPr: Boolean,
    val restSecondsSuggested: Int?,
)

data class FinishSessionResult(
    val sessionId: Long,
    val cyclePrompt: CycleAdvancePrompt?,
)

data class ExerciseSessionHistoryItem(
    val sessionId: Long,
    val title: String,
    val finishedAtMillis: Long,
    val maxWeightKg: Double,
    val totalVolumeKg: Double,
    val sets: List<com.myonic.app.domain.model.SetEntryModel>,
)

@Singleton
class WorkoutSessionRepository @Inject constructor(
    private val db: MyonicDatabase,
    private val sessionDao: SessionDao,
    private val exerciseDao: ExerciseDao,
    private val programDao: ProgramDao,
    private val scheduleDao: ScheduleDao,
    private val recordDao: PersonalRecordDao,
    private val recordRepo: PersonalRecordRepository,
    private val programRepo: ProgramRepository,
    private val goalSync: GoalSyncCoordinator,
    private val appStrings: AppStrings,
) {
    fun observeActiveSessionSummary(): Flow<WorkoutSessionEntity?> = sessionDao.observeActiveSession()

    fun observeCompletedCount(): Flow<Int> = sessionDao.observeCompletedCount()

    fun observeCompletedSessionList(): Flow<List<SessionListItem>> =
        sessionDao.observeCompletedSessions().map { sessions ->
            val allWe = sessionDao.getAllWorkoutExercises().groupBy { it.workoutSessionId }
            val allSets = sessionDao.getAllSets().groupBy { it.workoutExerciseId }
            sessions.map { s ->
                val weList = allWe[s.id].orEmpty()
                val sets = weList.flatMap { allSets[it.id].orEmpty() }
                val finished = s.finishedAtMillis ?: s.startedAtMillis
                SessionListItem(
                    sessionId = s.id,
                    title = s.title,
                    startedAtEpochMillis = s.startedAtMillis,
                    finishedAtEpochMillis = finished,
                    durationMinutes = ((finished - s.startedAtMillis) / 60_000L).coerceAtLeast(0L),
                    exercisesCount = weList.size,
                    setsCount = sets.size,
                    totalVolumeKg = sets.sumOf { it.weight * it.reps },
                    comment = s.comment,
                )
            }
        }

    fun observeSessionFull(sessionId: Long): Flow<WorkoutSessionFull?> {
        val hintCache = HashMap<Long, PreviousSetHint?>()
        var cachedExercises: Map<Long, com.myonic.app.data.local.entity.ExerciseEntity> = emptyMap()
        return combine(
            sessionDao.observeSessionById(sessionId),
            sessionDao.observeExercisesForSession(sessionId),
            sessionDao.observeSetsForSession(sessionId),
            recordDao.observeAll(),
        ) { session, weList, sets, records ->
            if (session == null) return@combine null
            val needsExRefresh = cachedExercises.isEmpty() || weList.any { it.exerciseId !in cachedExercises }
            if (needsExRefresh) {
                cachedExercises = exerciseDao.getAll().associateBy { it.id }
            }
            val exById = cachedExercises
            val prSetIds = records.mapNotNull { it.setEntryId }.toSet()
            val setsByWe = sets.groupBy { it.workoutExerciseId }

            val exercises = weList.sortedBy { it.orderIndex }.map { we ->
                val ex = exById[we.exerciseId]
                val prevHint = if (hintCache.containsKey(we.exerciseId)) {
                    hintCache[we.exerciseId]
                } else {
                    buildPreviousHint(we.exerciseId, session.id).also { hintCache[we.exerciseId] = it }
                }
                WorkoutExerciseDetail(
                    id = we.id,
                    sessionId = we.workoutSessionId,
                    exerciseId = we.exerciseId,
                    exerciseName = ex?.name ?: appStrings.get(R.string.dom_default_exercise),
                    muscleGroup = ex?.muscleGroup?.let { MuscleGroup.fromDb(it) } ?: MuscleGroup.NONE,
                    order = we.orderIndex,
                    plannedSets = we.plannedSets,
                    plannedReps = we.plannedReps,
                    plannedRepsMax = we.plannedRepsMax,
                    plannedWeight = we.plannedWeight,
                    plannedRpe = we.plannedRpe,
                    plannedRpeMaxDouble = we.plannedRpeMax,
                    plannedRestSeconds = we.plannedRestSeconds,
                    isSkipped = we.isSkipped,
                    notes = we.notes,
                    sets = setsByWe[we.id].orEmpty().sortedBy { it.setNumber }.map { s ->
                        s.toDomain(isPr = s.id in prSetIds)
                    },
                    previousHint = prevHint,
                )
            }

            WorkoutSessionFull(
                id = session.id,
                scheduledWorkoutId = session.scheduledWorkoutId,
                title = session.title,
                startedAtEpochMillis = session.startedAtMillis,
                finishedAtEpochMillis = session.finishedAtMillis,
                comment = session.comment,
                exercises = exercises,
            )
        }.flowOn(Dispatchers.IO)
    }

    private suspend fun buildPreviousHint(exerciseId: Long, excludeSessionId: Long): PreviousSetHint? {
        val prevSets = sessionDao.getPreviousCompletedSetsForExercise(exerciseId, excludeSessionId)
        if (prevSets.isEmpty()) return null
        val latestWeId = prevSets.first().workoutExerciseId
        val group = prevSets.filter { it.workoutExerciseId == latestWeId }.sortedBy { it.setNumber }
        if (group.isEmpty()) return null
        val locale = appStrings.locale()
        val date = DateTimeUtils.instantToLocalDate(group.first().completedAtMillis)
        val summary = group.joinToString(", ") { "${Formatters.numberCompact(it.weight, locale)}×${it.reps}" }
        return PreviousSetHint(
            dateLabel = DateTimeUtils.formatShortDate(date, locale),
            setsSummary = summary,
            lastWeight = group.last().weight,
            lastReps = group.last().reps,
        )
    }

    suspend fun getActiveSession(): WorkoutSessionEntity? = sessionDao.getActiveSessions().firstOrNull()

    suspend fun startEmptySession(title: String = ""): Long = db.withTransaction {
        // Ensure at most one active session — caller checks conflict dialog before calling if desired.
        val now = System.currentTimeMillis()
        sessionDao.insertSession(
            WorkoutSessionEntity(
                scheduledWorkoutId = null,
                title = title.trim().ifEmpty { appStrings.get(R.string.dom_free_workout) },
                startedAtMillis = now,
                finishedAtMillis = null,
            )
        )
    }

    suspend fun startFromProgramWorkout(
        programWorkoutId: Long,
        scheduledWorkoutId: Long? = null,
    ): Long = db.withTransaction {
        val pw = programDao.getWorkoutById(programWorkoutId) ?: error(appStrings.get(R.string.dom_err_workout_not_found))
        val resolvedScheduledId = scheduledWorkoutId
            ?: scheduleDao.getByWorkoutAndDate(programWorkoutId, LocalDate.now().toEpochDay())
                ?.takeIf { it.status == ScheduledWorkoutStatus.PLANNED.dbValue }
                ?.id
        val now = System.currentTimeMillis()
        val sessionId = sessionDao.insertSession(
            WorkoutSessionEntity(
                scheduledWorkoutId = resolvedScheduledId,
                title = pw.name,
                startedAtMillis = now,
                finishedAtMillis = null,
            )
        )
        val pExercises = programDao.getExercisesForWorkout(programWorkoutId).sortedBy { it.orderIndex }
        if (pExercises.isNotEmpty()) {
            sessionDao.insertWorkoutExercises(
                pExercises.mapIndexed { idx, pe ->
                    WorkoutExerciseEntity(
                        workoutSessionId = sessionId,
                        exerciseId = pe.exerciseId,
                        orderIndex = idx + 1,
                        plannedSets = pe.sets,
                        plannedReps = pe.reps,
                        plannedRepsMax = pe.repsMax,
                        plannedWeight = pe.weight,
                        plannedRpe = pe.rpe,
                        plannedRpeMax = pe.rpeMax,
                        plannedRestSeconds = pe.restSeconds,
                        notes = pe.notes,
                    )
                }
            )
        }
        sessionId
    }

    suspend fun addExerciseToSession(sessionId: Long, exerciseId: Long): Long = db.withTransaction {
        val existing = sessionDao.getExercisesForSession(sessionId)
        val nextOrder = (existing.maxOfOrNull { it.orderIndex } ?: 0) + 1
        sessionDao.insertWorkoutExercise(
            WorkoutExerciseEntity(
                workoutSessionId = sessionId,
                exerciseId = exerciseId,
                orderIndex = nextOrder,
            )
        )
    }

    suspend fun removeExerciseFromSession(workoutExerciseId: Long) {
        val affectedExerciseId = db.withTransaction {
            val target = sessionDao.getWorkoutExerciseById(workoutExerciseId) ?: return@withTransaction null
            val setIds = sessionDao.getSetsForWorkoutExercise(workoutExerciseId).map { it.id }
            if (setIds.isNotEmpty()) {
                recordDao.deleteBySetEntryIds(setIds)
            }
            sessionDao.deleteWorkoutExerciseById(workoutExerciseId)
            val remaining = sessionDao.getExercisesForSession(target.workoutSessionId).sortedBy { it.orderIndex }
            remaining.forEachIndexed { idx, we ->
                if (we.orderIndex != idx + 1) {
                    sessionDao.updateWorkoutExercise(we.copy(orderIndex = idx + 1))
                }
            }
            target.exerciseId
        }
        if (affectedExerciseId != null) {
            recordRepo.recalculateAfterDeletion(setOf(affectedExerciseId))
        }
    }

    suspend fun toggleExerciseSkipped(workoutExerciseId: Long, skipped: Boolean) = db.withTransaction {
        val target = sessionDao.getWorkoutExerciseById(workoutExerciseId) ?: return@withTransaction
        sessionDao.updateWorkoutExercise(target.copy(isSkipped = skipped))
    }

    suspend fun addSet(
        workoutExerciseId: Long,
        weightKg: Double,
        reps: Int,
        rpe: Double?,
        comment: String = "",
    ): AddSetResult {
        require(weightKg.isFinite() && weightKg >= 0.0) { appStrings.get(R.string.dom_err_weight_negative) }
        require(reps > 0) { appStrings.get(R.string.dom_err_reps_positive) }
        require(ProgramExerciseValidator.isValidRpe(rpe)) { appStrings.get(R.string.dom_err_rpe_range) }

        val (setId, exerciseId, restSuggested, completedAt) = db.withTransaction {
            val we = sessionDao.getWorkoutExerciseById(workoutExerciseId) ?: error(appStrings.get(R.string.dom_err_exercise_not_found))
            val existing = sessionDao.getSetsForWorkoutExercise(workoutExerciseId)
            val nextNumber = (existing.maxOfOrNull { it.setNumber } ?: 0) + 1
            val now = System.currentTimeMillis()
            val id = sessionDao.insertSet(
                SetEntryEntity(
                    workoutExerciseId = workoutExerciseId,
                    setNumber = nextNumber,
                    weight = weightKg,
                    reps = reps,
                    rpe = rpe,
                    restSeconds = we.plannedRestSeconds,
                    comment = comment.trim(),
                    completedAtMillis = now,
                )
            )
            Quad(id, we.exerciseId, we.plannedRestSeconds, now)
        }
        val isPr = recordRepo.checkAndRecordForSet(
            exerciseId = exerciseId,
            setEntryId = setId,
            weightKg = weightKg,
            reps = reps,
            achievedAtMillis = completedAt,
        )
        return AddSetResult(setId, isPr, restSuggested)
    }

    suspend fun updateSet(
        setId: Long,
        weightKg: Double,
        reps: Int,
        rpe: Double?,
        comment: String? = null,
    ) {
        require(weightKg.isFinite() && weightKg >= 0.0) { appStrings.get(R.string.dom_err_weight_negative) }
        require(reps > 0) { appStrings.get(R.string.dom_err_reps_positive) }
        require(ProgramExerciseValidator.isValidRpe(rpe)) { appStrings.get(R.string.dom_err_rpe_range) }

        val affected = db.withTransaction {
            val existing = sessionDao.getSetById(setId) ?: return@withTransaction null
            val we = sessionDao.getWorkoutExerciseById(existing.workoutExerciseId) ?: return@withTransaction null
            val session = sessionDao.getSessionById(we.workoutSessionId)
            recordDao.deleteBySetEntryId(setId)
            sessionDao.updateSet(
                existing.copy(
                    weight = weightKg,
                    reps = reps,
                    rpe = rpe,
                    comment = comment?.trim() ?: existing.comment,
                )
            )
            Triple(we.exerciseId, session?.finishedAtMillis == null, existing.completedAtMillis)
        }
        if (affected != null) {
            val (exerciseId, isActiveSession, completedAtMillis) = affected
            recordRepo.recalculateAfterDeletion(setOf(exerciseId))
            if (isActiveSession) {
                recordRepo.checkAndRecordForSet(
                    exerciseId = exerciseId,
                    setEntryId = setId,
                    weightKg = weightKg,
                    reps = reps,
                    achievedAtMillis = completedAtMillis,
                )
            }
        }
    }

    suspend fun deleteSet(setId: Long) {
        val affectedExerciseId = db.withTransaction {
            val set = sessionDao.getSetById(setId) ?: return@withTransaction null
            val we = sessionDao.getWorkoutExerciseById(set.workoutExerciseId) ?: return@withTransaction null
            recordDao.deleteBySetEntryId(setId)
            sessionDao.deleteSetById(setId)
            val remaining = sessionDao.getSetsForWorkoutExercise(set.workoutExerciseId).sortedBy { it.setNumber }
            remaining.forEachIndexed { idx, s ->
                if (s.setNumber != idx + 1) {
                    sessionDao.updateSet(s.copy(setNumber = idx + 1))
                }
            }
            we.exerciseId
        }
        if (affectedExerciseId != null) {
            recordRepo.recalculateAfterDeletion(setOf(affectedExerciseId))
        }
    }

    suspend fun updateSessionComment(sessionId: Long, comment: String) = db.withTransaction {
        val session = sessionDao.getSessionById(sessionId) ?: return@withTransaction
        sessionDao.updateSession(session.copy(comment = comment.trim()))
    }

    suspend fun finishSession(sessionId: Long, comment: String? = null): FinishSessionResult {
        val (affectedExercises, cyclePrompt) = db.withTransaction {
            val session = sessionDao.getSessionById(sessionId) ?: error(appStrings.get(R.string.dom_err_workout_not_found))
            val now = System.currentTimeMillis()
            sessionDao.updateSession(
                session.copy(
                    finishedAtMillis = session.finishedAtMillis ?: now,
                    comment = comment?.trim() ?: session.comment,
                )
            )
            var prompt: CycleAdvancePrompt? = null
            session.scheduledWorkoutId?.let { swId ->
                scheduleDao.updateStatus(swId, ScheduledWorkoutStatus.COMPLETED.dbValue)
                val sw = scheduleDao.getById(swId)
                if (sw != null) {
                    prompt = programRepo.getCyclePromptForProgramWorkout(sw.programWorkoutId)
                }
            }
            val exIds = sessionDao.getExercisesForSession(sessionId).map { it.exerciseId }.toSet()
            exIds to prompt
        }
        recordRepo.recalculateAfterDeletion(affectedExercises)
        goalSync.syncWorkoutFrequencyGoals(revertAchievedIfUnmet = false)
        return FinishSessionResult(sessionId, cyclePrompt)
    }

    suspend fun discardSession(sessionId: Long) {
        val affectedExerciseIds = db.withTransaction {
            val weList = sessionDao.getExercisesForSession(sessionId)
            val setIds = if (weList.isEmpty()) emptyList() else {
                sessionDao.getSetsForWorkoutExercises(weList.map { it.id }).map { it.id }
            }
            if (setIds.isNotEmpty()) {
                recordDao.deleteBySetEntryIds(setIds)
            }
            sessionDao.deleteSessionById(sessionId)
            weList.map { it.exerciseId }.toSet()
        }
        recordRepo.recalculateAfterDeletion(affectedExerciseIds)
        goalSync.syncWorkoutFrequencyGoals(revertAchievedIfUnmet = true)
    }

    suspend fun hasFinishedWorkoutOn(date: LocalDate): Boolean {
        val zone = ZoneId.systemDefault()
        val startMillis = DateTimeUtils.startOfDayEpochMillis(date, zone)
        val endMillis = DateTimeUtils.startOfDayEpochMillis(date.plusDays(1), zone) - 1
        return sessionDao.getCompletedInRange(startMillis, endMillis).isNotEmpty()
    }

    suspend fun getExerciseHistory(exerciseId: Long): List<ExerciseSessionHistoryItem> {
        val weList = sessionDao.getWorkoutExercisesByExerciseId(exerciseId)
        if (weList.isEmpty()) return emptyList()
        val allSessions = sessionDao.getCompletedSessions().associateBy { it.id }
        val prSetIds = recordDao.getForExercise(exerciseId).mapNotNull { it.setEntryId }.toSet()
        val setsByWe = sessionDao.getSetsForWorkoutExercises(weList.map { it.id }).groupBy { it.workoutExerciseId }

        return weList.mapNotNull { we ->
            val session = allSessions[we.workoutSessionId] ?: return@mapNotNull null
            val sets = setsByWe[we.id].orEmpty().sortedBy { it.setNumber }
            if (sets.isEmpty()) return@mapNotNull null
            ExerciseSessionHistoryItem(
                sessionId = session.id,
                title = session.title,
                finishedAtMillis = session.finishedAtMillis ?: session.startedAtMillis,
                maxWeightKg = sets.maxOf { it.weight },
                totalVolumeKg = sets.sumOf { it.weight * it.reps },
                sets = sets.map { it.toDomain(isPr = it.id in prSetIds) },
            )
        }.sortedByDescending { it.finishedAtMillis }
    }

    /**
     * Consistent analytics summary: buckets weekly points by the SAME finishedAt local date used for filtering.
     */
    suspend fun getAnalyticsSummary(period: AnalyticsPeriod): AnalyticsSummary {
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        val fromDate = if (period.days > 0) today.minusDays(period.days.toLong() - 1) else null
        val fromMillis = fromDate?.let { DateTimeUtils.startOfDayEpochMillis(it, zone) } ?: 0L

        val sessions = sessionDao.getCompletedSessions().filter { (it.finishedAtMillis ?: 0L) >= fromMillis }
        val exById = exerciseDao.getAll().associateBy { it.id }
        val allWe = sessionDao.getAllWorkoutExercises().groupBy { it.workoutSessionId }
        val allSets = sessionDao.getAllSets().groupBy { it.workoutExerciseId }

        var totalSets = 0
        var totalReps = 0
        var totalVolume = 0.0
        var compoundSets = 0
        var isolationSets = 0
        val durations = mutableListOf<Long>()
        val muscleVolumes = mutableMapOf<MuscleGroup, Double>()
        val muscleSets = mutableMapOf<MuscleGroup, Int>()
        val weeklyMap = mutableMapOf<LocalDate, Pair<Double, Int>>()

        sessions.forEach { session ->
            val finishedMillis = session.finishedAtMillis ?: session.startedAtMillis
            val durMin = ((finishedMillis - session.startedAtMillis) / 60_000L).coerceAtLeast(0L)
            if (durMin > 0L) durations += durMin

            val finishedDate = DateTimeUtils.instantToLocalDate(finishedMillis, zone)
            val weekStart = finishedDate.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
            var sessionVolume = 0.0

            allWe[session.id].orEmpty().forEach { we ->
                val ex = exById[we.exerciseId]
                val group = ex?.muscleGroup?.let { MuscleGroup.fromDb(it) } ?: MuscleGroup.NONE
                val isCompound = ex?.type == ExerciseType.COMPOUND.dbValue
                val sets = allSets[we.id].orEmpty()
                sets.forEach { s ->
                    val vol = s.weight * s.reps
                    totalSets++
                    totalReps += s.reps
                    totalVolume += vol
                    sessionVolume += vol
                    if (isCompound) compoundSets++ else isolationSets++
                    muscleVolumes[group] = (muscleVolumes[group] ?: 0.0) + vol
                    muscleSets[group] = (muscleSets[group] ?: 0) + 1
                }
            }

            val prev = weeklyMap[weekStart] ?: (0.0 to 0)
            weeklyMap[weekStart] = (prev.first + sessionVolume) to (prev.second + 1)
        }

        val firstWeek = (fromDate ?: sessions.minOfOrNull {
            DateTimeUtils.instantToLocalDate(it.finishedAtMillis ?: it.startedAtMillis, zone)
        } ?: today).with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val lastWeek = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

        val weeklyPoints = mutableListOf<WeeklyVolumePoint>()
        var w = firstWeek
        while (!w.isAfter(lastWeek)) {
            val (vol, count) = weeklyMap[w] ?: (0.0 to 0)
            weeklyPoints += WeeklyVolumePoint(
                weekStart = w,
                label = w.format(DateTimeUtils.dayMonthNumericFormatter),
                volumeKg = vol,
                workoutsCount = count,
            )
            w = w.plusWeeks(1)
        }

        val totalWeeks = weeklyPoints.size.coerceAtLeast(1)
        val totalMuscleVol = muscleVolumes.values.sum().takeIf { it > 0 } ?: 1.0
        val muscleDist = muscleVolumes.entries
            .filter { it.key != MuscleGroup.NONE || it.value > 0 }
            .map { (group, vol) ->
                MuscleGroupDistributionItem(
                    muscleGroup = group,
                    volumeKg = vol,
                    setsCount = muscleSets[group] ?: 0,
                    percentage = ((vol / totalMuscleVol) * 100.0).roundToInt().coerceIn(0, 100),
                )
            }
            .sortedByDescending { it.volumeKg }

        val prCount = recordDao.countSince(fromMillis)

        return AnalyticsSummary(
            totalWorkouts = sessions.size,
            totalSets = totalSets,
            totalReps = totalReps,
            totalVolumeKg = totalVolume,
            avgDurationMinutes = if (durations.isEmpty()) 0 else durations.average().roundToInt(),
            workoutsPerWeek = sessions.size.toDouble() / totalWeeks.toDouble(),
            prCount = prCount,
            compoundSets = compoundSets,
            isolationSets = isolationSets,
            weeklyPoints = weeklyPoints.takeLast(12),
            muscleDistribution = muscleDist,
        )
    }

    private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)
}
