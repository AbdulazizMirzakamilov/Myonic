package com.myonic.app.data.repository

import androidx.room.withTransaction
import com.myonic.app.R
import com.myonic.app.core.i18n.AppStrings
import com.myonic.app.core.time.DateTimeUtils
import com.myonic.app.data.local.MyonicDatabase
import com.myonic.app.data.local.dao.ExerciseDao
import com.myonic.app.data.local.dao.ProgramDao
import com.myonic.app.data.local.dao.ScheduleDao
import com.myonic.app.data.local.entity.ExerciseEntity
import com.myonic.app.data.local.entity.ProgramCycleEntity
import com.myonic.app.data.local.entity.ProgramExerciseEntity
import com.myonic.app.data.local.entity.ProgramWorkoutEntity
import com.myonic.app.data.local.entity.TrainingProgramEntity
import com.myonic.app.domain.model.CycleAdvancePrompt
import com.myonic.app.domain.model.ExerciseType
import com.myonic.app.domain.model.MuscleGroup
import com.myonic.app.domain.model.ProgramCycleModel
import com.myonic.app.domain.model.ProgramExerciseModel
import com.myonic.app.domain.model.ProgramWithWorkouts
import com.myonic.app.domain.model.ProgramWorkoutModel
import com.myonic.app.domain.model.ProgramWorkoutWithExercises
import com.myonic.app.domain.program.ProgramExerciseValidator
import com.myonic.app.domain.program.TexasMethodEngine
import com.myonic.app.domain.program.TexasMethodOptions
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.serialization.json.Json
import java.time.DayOfWeek
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ProgramRepository @Inject constructor(
    private val db: MyonicDatabase,
    private val programDao: ProgramDao,
    private val exerciseDao: ExerciseDao,
    private val scheduleDao: ScheduleDao,
    private val appStrings: AppStrings,
) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    fun observeActiveProgramCount(): Flow<Int> = programDao.observeActiveProgramCount()

    fun observeProgramsFull(): Flow<List<ProgramWithWorkouts>> = combine(
        programDao.observeActivePrograms(),
        programDao.observeAllWorkouts(),
        programDao.observeAllProgramExercises(),
        programDao.observeAllCycles(),
        exerciseDao.observeAll(),
    ) { programs, workouts, pExercises, cycles, exercises ->
        val exById = exercises.associateBy { it.id }
        val workoutsByProgram = workouts.groupBy { it.programId }
        val peByWorkout = pExercises.groupBy { it.programWorkoutId }
        val cycleByProgram = cycles.associateBy { it.programId }

        programs.map { prog ->
            val wList = workoutsByProgram[prog.id].orEmpty().sortedBy { it.orderIndex }.map { w ->
                val peList = peByWorkout[w.id].orEmpty().sortedBy { it.orderIndex }.map { pe ->
                    pe.toDomain(exById[pe.exerciseId])
                }
                ProgramWorkoutWithExercises(w.toDomain(), peList)
            }
            ProgramWithWorkouts(
                program = prog.toDomain(),
                workouts = wList,
                cycle = cycleByProgram[prog.id]?.toDomain(),
            )
        }
    }

    suspend fun getProgramById(id: Long) = programDao.getProgramById(id)?.toDomain()

    suspend fun getWorkoutById(id: Long): ProgramWorkoutModel? = programDao.getWorkoutById(id)?.toDomain()

    suspend fun getExercisesForWorkout(workoutId: Long): List<ProgramExerciseModel> {
        val exById = exerciseDao.getAll().associateBy { it.id }
        return programDao.getExercisesForWorkout(workoutId).map { it.toDomain(exById[it.exerciseId]) }
    }

    suspend fun getProgramExerciseById(id: Long): ProgramExerciseModel? {
        val entity = programDao.getProgramExerciseById(id) ?: return null
        val ex = exerciseDao.getById(entity.exerciseId)
        return entity.toDomain(ex)
    }

    suspend fun getCycleForProgram(programId: Long): ProgramCycleModel? =
        programDao.getCycleForProgram(programId)?.toDomain()

    suspend fun saveProgram(id: Long = 0L, name: String, description: String): Long = db.withTransaction {
        val trimmed = name.trim()
        require(trimmed.isNotEmpty()) { appStrings.get(R.string.dom_prog_err_empty_name) }
        val normalized = trimmed.normalizeKey()
        val duplicate = programDao.getActivePrograms().firstOrNull {
            it.id != id && it.name.normalizeKey() == normalized
        }
        require(duplicate == null) { appStrings.get(R.string.dom_prog_err_duplicate, trimmed) }

        if (id == 0L) {
            val hasPrimary = programDao.getPrimaryProgram() != null
            programDao.insertProgram(
                TrainingProgramEntity(
                    name = trimmed,
                    description = description.trim(),
                    isArchived = false,
                    isActive = !hasPrimary,
                    createdAtEpochDay = LocalDate.now().toEpochDay(),
                )
            )
        } else {
            val existing = programDao.getProgramById(id) ?: error(appStrings.get(R.string.dom_err_program_not_found))
            programDao.updateProgram(existing.copy(name = trimmed, description = description.trim()))
            id
        }
    }

    suspend fun setPrimaryProgram(programId: Long) = db.withTransaction {
        programDao.clearAllActiveFlags()
        programDao.setActiveFlag(programId)
    }

    suspend fun deleteProgram(programId: Long) = db.withTransaction {
        val target = programDao.getProgramById(programId) ?: return@withTransaction
        programDao.deleteProgramById(programId)
        if (target.isActive) {
            programDao.getActivePrograms().firstOrNull()?.let { next ->
                programDao.setActiveFlag(next.id)
            }
        }
    }

    suspend fun duplicateProgram(programId: Long): Pair<Long, String> = db.withTransaction {
        val source = programDao.getProgramById(programId) ?: error(appStrings.get(R.string.dom_err_program_not_found))
        val existingNames = programDao.getActivePrograms().map { it.name.normalizeKey() }.toSet()
        val copySuffix = appStrings.get(R.string.dom_copy_suffix)
        val baseName = source.name.trim().replace(Regex("\\s+(?:копия|copy)\\s+\\d+$", RegexOption.IGNORE_CASE), "")
        var copyIndex = 1
        var copyName = "$baseName $copySuffix $copyIndex"
        while (copyName.normalizeKey() in existingNames) {
            copyIndex++
            copyName = "$baseName $copySuffix $copyIndex"
        }

        val newProgramId = programDao.insertProgram(
            TrainingProgramEntity(
                name = copyName,
                description = source.description,
                isArchived = false,
                isActive = false,
                createdAtEpochDay = LocalDate.now().toEpochDay(),
            )
        )

        val workouts = programDao.getWorkoutsForProgram(programId).sortedBy { it.orderIndex }
        workouts.forEach { w ->
            val newWorkoutId = programDao.insertWorkout(
                ProgramWorkoutEntity(
                    programId = newProgramId,
                    name = w.name,
                    orderIndex = w.orderIndex,
                    defaultDayOfWeek = w.defaultDayOfWeek,
                )
            )
            val exercises = programDao.getExercisesForWorkout(w.id).sortedBy { it.orderIndex }
            if (exercises.isNotEmpty()) {
                programDao.insertProgramExercises(
                    exercises.map { pe ->
                        pe.copy(id = 0L, programWorkoutId = newWorkoutId)
                    }
                )
            }
        }

        programDao.getCycleForProgram(programId)?.let { cycle ->
            programDao.upsertCycle(
                cycle.copy(
                    id = 0L,
                    programId = newProgramId,
                    updatedAtMillis = System.currentTimeMillis(),
                )
            )
        }

        newProgramId to copyName
    }

    suspend fun saveWorkout(
        programId: Long,
        workoutId: Long = 0L,
        name: String,
        defaultDayOfWeek: DayOfWeek?,
    ): Long = db.withTransaction {
        val trimmed = name.trim()
        require(trimmed.isNotEmpty()) { appStrings.get(R.string.dom_prog_err_empty_day_name) }
        val dbDay = DateTimeUtils.dayOfWeekToDb(defaultDayOfWeek)

        if (workoutId == 0L) {
            val existing = programDao.getWorkoutsForProgram(programId)
            val nextOrder = (existing.maxOfOrNull { it.orderIndex } ?: 0) + 1
            programDao.insertWorkout(
                ProgramWorkoutEntity(
                    programId = programId,
                    name = trimmed,
                    orderIndex = nextOrder,
                    defaultDayOfWeek = dbDay,
                )
            )
        } else {
            val existing = programDao.getWorkoutById(workoutId) ?: error(appStrings.get(R.string.dom_err_workout_not_found))
            val dayChanged = existing.defaultDayOfWeek != dbDay
            programDao.updateWorkout(existing.copy(name = trimmed, defaultDayOfWeek = dbDay))
            if (dayChanged) {
                scheduleDao.deleteFuturePlannedForWorkout(workoutId, LocalDate.now().toEpochDay())
            }
            // Keep cyclic Texas Method config in sync so switching weeks never resets chosen weekdays
            val cycle = programDao.getCycleForProgram(programId)
            if (cycle != null && cycle.cycleType == ProgramCycleModel.TEXAS_METHOD_TYPE && dbDay != null) {
                runCatching {
                    val opts = json.decodeFromString(TexasMethodOptions.serializer(), cycle.configJson)
                    val updatedOpts = when (existing.orderIndex) {
                        1 -> opts.copy(day1OfWeek = dbDay)
                        2 -> opts.copy(day2OfWeek = dbDay)
                        3 -> opts.copy(day3OfWeek = dbDay)
                        else -> opts
                    }
                    if (updatedOpts != opts) {
                        programDao.upsertCycle(
                            cycle.copy(
                                configJson = json.encodeToString(TexasMethodOptions.serializer(), updatedOpts),
                                updatedAtMillis = System.currentTimeMillis(),
                            )
                        )
                    }
                }
            }
            workoutId
        }
    }

    suspend fun deleteWorkout(workoutId: Long) = db.withTransaction {
        val target = programDao.getWorkoutById(workoutId) ?: return@withTransaction
        programDao.deleteWorkoutById(workoutId)
        val remaining = programDao.getWorkoutsForProgram(target.programId).sortedBy { it.orderIndex }
        remaining.forEachIndexed { idx, w ->
            if (w.orderIndex != idx + 1) {
                programDao.updateWorkout(w.copy(orderIndex = idx + 1))
            }
        }
    }

    suspend fun saveProgramExercise(
        programExerciseId: Long = 0L,
        workoutId: Long,
        exerciseId: Long,
        sets: Int,
        reps: Int,
        repsMax: Int?,
        weight: Double?,
        rpe: Double?,
        rpeMax: Double?,
        restSeconds: Int?,
        notes: String,
    ): Long {
        appStrings.localizedContext()
        ProgramExerciseValidator.validate(sets, reps, repsMax, weight, rpe, rpeMax, restSeconds)
            ?.let { throw IllegalArgumentException(it) }

        return db.withTransaction {
            if (programExerciseId == 0L) {
                val existing = programDao.getExercisesForWorkout(workoutId)
                val nextOrder = (existing.maxOfOrNull { it.orderIndex } ?: 0) + 1
                programDao.insertProgramExercise(
                    ProgramExerciseEntity(
                        programWorkoutId = workoutId,
                        exerciseId = exerciseId,
                        orderIndex = nextOrder,
                        sets = sets,
                        reps = reps,
                        repsMax = repsMax,
                        weight = weight,
                        rpe = rpe,
                        rpeMax = rpeMax,
                        restSeconds = restSeconds,
                        notes = notes.trim(),
                    )
                )
            } else {
                val existing = programDao.getProgramExerciseById(programExerciseId)
                    ?: error(appStrings.get(R.string.dom_prog_err_ex_not_found))
                programDao.updateProgramExercise(
                    existing.copy(
                        sets = sets,
                        reps = reps,
                        repsMax = repsMax,
                        weight = weight,
                        rpe = rpe,
                        rpeMax = rpeMax,
                        restSeconds = restSeconds,
                        notes = notes.trim(),
                    )
                )
                programExerciseId
            }
        }
    }

    suspend fun removeProgramExercise(programExerciseId: Long) = db.withTransaction {
        val target = programDao.getProgramExerciseById(programExerciseId) ?: return@withTransaction
        programDao.deleteProgramExerciseById(programExerciseId)
        val remaining = programDao.getExercisesForWorkout(target.programWorkoutId).sortedBy { it.orderIndex }
        remaining.forEachIndexed { idx, pe ->
            if (pe.orderIndex != idx + 1) {
                programDao.updateProgramExercise(pe.copy(orderIndex = idx + 1))
            }
        }
    }

    suspend fun reorderProgramExercises(workoutId: Long, orderedIds: List<Long>) = db.withTransaction {
        val current = programDao.getExercisesForWorkout(workoutId).associateBy { it.id }
        val orderedIdSet = orderedIds.toSet()
        val ordered = orderedIds.mapNotNull { current[it] }
        val remaining = current.values.filter { it.id !in orderedIdSet }.sortedBy { it.orderIndex }
        (ordered + remaining).forEachIndexed { idx, pe ->
            if (pe.orderIndex != idx + 1) {
                programDao.updateProgramExercise(pe.copy(orderIndex = idx + 1))
            }
        }
    }

    /**
     * Creates or updates a Texas Method cyclic program in-place, preserving ProgramWorkout IDs
     * so scheduled workouts and past session snapshots remain intact.
     */
    suspend fun saveTexasMethodProgram(
        existingProgramId: Long = 0L,
        options: TexasMethodOptions,
        weekIndex: Int = 1,
    ): Long {
        appStrings.localizedContext()
        TexasMethodEngine.validate(options)?.let { throw IllegalArgumentException(it) }
        val clampedWeek = weekIndex.coerceIn(1, options.totalWeeks)
        val weekPlan = TexasMethodEngine.generateWeek(options, clampedWeek)
        val cycleDesc = appStrings.get(R.string.dom_texas_cycle_desc, options.totalWeeks, clampedWeek, weekPlan.phase.label)

        return db.withTransaction {
            val programId = if (existingProgramId > 0L && programDao.getProgramById(existingProgramId) != null) {
                val existing = programDao.getProgramById(existingProgramId)!!
                programDao.updateProgram(
                    existing.copy(
                        description = cycleDesc,
                    )
                )
                existingProgramId
            } else {
                val hasPrimary = programDao.getPrimaryProgram() != null
                val baseName = appStrings.get(R.string.dom_texas_program_name)
                val existingNames = programDao.getActivePrograms().map { it.name.normalizeKey() }.toSet()
                val uniqueName = if (baseName.normalizeKey() !in existingNames) {
                    baseName
                } else {
                    var n = 2
                    while ("$baseName ($n)".normalizeKey() in existingNames) n++
                    "$baseName ($n)"
                }
                programDao.insertProgram(
                    TrainingProgramEntity(
                        name = uniqueName,
                        description = cycleDesc,
                        isArchived = false,
                        isActive = !hasPrimary,
                        createdAtEpochDay = LocalDate.now().toEpochDay(),
                    )
                )
            }

            val allExercises = exerciseDao.getAll().associateBy { it.name.normalizeKey() }.toMutableMap()
            suspend fun resolveExerciseId(name: String): Long {
                val key = name.normalizeKey()
                allExercises[key]?.let { return it.id }
                val newId = exerciseDao.insert(
                    ExerciseEntity(
                        name = name.trim(),
                        type = ExerciseType.COMPOUND.dbValue,
                        muscleGroup = MuscleGroup.NONE.dbValue,
                        isCustom = true,
                        isArchived = false,
                    )
                )
                allExercises[key] = ExerciseEntity(id = newId, name = name.trim())
                return newId
            }

            val existingWorkouts = programDao.getWorkoutsForProgram(programId).associateBy { it.orderIndex }
            weekPlan.days.forEach { dayPlan ->
                val day = dayPlan.dayType
                val targetDayOfWeek = options.dayOfWeekFor(day).value
                val existingWorkout = existingWorkouts[day.order]
                val workoutId = if (existingWorkout != null) {
                    val dayChanged = existingWorkout.defaultDayOfWeek != targetDayOfWeek
                    if (existingWorkout.name != day.title || dayChanged) {
                        programDao.updateWorkout(
                            existingWorkout.copy(
                                name = day.title,
                                defaultDayOfWeek = targetDayOfWeek,
                            )
                        )
                        if (dayChanged) {
                            scheduleDao.deleteFuturePlannedForWorkout(existingWorkout.id, LocalDate.now().toEpochDay())
                        }
                    }
                    existingWorkout.id
                } else {
                    programDao.insertWorkout(
                        ProgramWorkoutEntity(
                            programId = programId,
                            name = day.title,
                            orderIndex = day.order,
                            defaultDayOfWeek = targetDayOfWeek,
                        )
                    )
                }

                programDao.deleteExercisesForWorkout(workoutId)
                val entities = dayPlan.exercises.mapIndexed { idx, exPlan ->
                    val exId = resolveExerciseId(exPlan.exerciseName)
                    ProgramExerciseEntity(
                        programWorkoutId = workoutId,
                        exerciseId = exId,
                        orderIndex = idx + 1,
                        sets = exPlan.sets,
                        reps = exPlan.reps,
                        repsMax = exPlan.repsMax,
                        weight = exPlan.weightKg,
                        rpe = exPlan.rpe,
                        rpeMax = exPlan.rpeMax,
                        restSeconds = exPlan.restSeconds,
                        notes = exPlan.notes,
                    )
                }
                programDao.insertProgramExercises(entities)
            }

            val existingCycle = programDao.getCycleForProgram(programId)
            programDao.upsertCycle(
                ProgramCycleEntity(
                    id = existingCycle?.id ?: 0L,
                    programId = programId,
                    cycleType = ProgramCycleModel.TEXAS_METHOD_TYPE,
                    currentWeekIndex = clampedWeek,
                    totalWeeks = options.totalWeeks,
                    configJson = json.encodeToString(TexasMethodOptions.serializer(), options),
                    updatedAtMillis = System.currentTimeMillis(),
                )
            )
            programId
        }
    }

    suspend fun setCycleWeek(programId: Long, weekIndex: Int) {
        val cycle = programDao.getCycleForProgram(programId) ?: return
        val options = runCatching {
            json.decodeFromString(TexasMethodOptions.serializer(), cycle.configJson)
        }.getOrElse {
            throw IllegalStateException(appStrings.get(R.string.dom_prog_err_cycle_read))
        }
        saveTexasMethodProgram(programId, options, weekIndex.coerceIn(1, options.totalWeeks))
    }

    fun decodeTexasOptions(configJson: String): TexasMethodOptions =
        runCatching {
            json.decodeFromString(TexasMethodOptions.serializer(), configJson)
        }.getOrElse { TexasMethodOptions() }

    /**
     * Strict ProgramWorkoutId matching via ScheduledWorkout (fixes MAUI's ambiguous title match).
     */
    suspend fun getCyclePromptForProgramWorkout(programWorkoutId: Long): CycleAdvancePrompt? {
        val pw = programDao.getWorkoutById(programWorkoutId) ?: return null
        if (pw.orderIndex != 3) return null
        val cycle = programDao.getCycleForProgram(pw.programId) ?: return null
        if (cycle.cycleType != ProgramCycleModel.TEXAS_METHOD_TYPE) return null
        if (cycle.currentWeekIndex >= cycle.totalWeeks) return null
        val program = programDao.getProgramById(pw.programId) ?: return null
        return CycleAdvancePrompt(
            programId = program.id,
            programName = program.name,
            currentWeek = cycle.currentWeekIndex,
            nextWeek = cycle.currentWeekIndex + 1,
            totalWeeks = cycle.totalWeeks,
        )
    }
}
