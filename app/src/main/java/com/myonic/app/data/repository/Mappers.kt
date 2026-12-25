package com.myonic.app.data.repository

import com.myonic.app.core.i18n.LocaleHelper
import com.myonic.app.core.time.DateTimeUtils
import com.myonic.app.data.local.entity.BodyMeasurementEntity
import com.myonic.app.data.local.entity.ExerciseEntity
import com.myonic.app.data.local.entity.GoalEntity
import com.myonic.app.data.local.entity.PersonalRecordEntity
import com.myonic.app.data.local.entity.ProgramCycleEntity
import com.myonic.app.data.local.entity.ProgramExerciseEntity
import com.myonic.app.data.local.entity.ProgramWorkoutEntity
import com.myonic.app.data.local.entity.ScheduledWorkoutEntity
import com.myonic.app.data.local.entity.SetEntryEntity
import com.myonic.app.data.local.entity.TrainingProgramEntity
import com.myonic.app.data.local.entity.UserProfileEntity
import com.myonic.app.domain.model.BodyMeasurementModel
import com.myonic.app.domain.model.ExerciseModel
import com.myonic.app.domain.model.ExerciseType
import com.myonic.app.domain.model.GoalModel
import com.myonic.app.domain.model.GoalStatus
import com.myonic.app.domain.model.GoalType
import com.myonic.app.domain.model.MuscleGroup
import com.myonic.app.domain.model.PersonalRecordModel
import com.myonic.app.domain.model.ProgramCycleModel
import com.myonic.app.domain.model.ProgramExerciseModel
import com.myonic.app.domain.model.ProgramWorkoutModel
import com.myonic.app.domain.model.RecordType
import com.myonic.app.domain.model.ScheduledWorkoutModel
import com.myonic.app.domain.model.ScheduledWorkoutStatus
import com.myonic.app.domain.model.SetEntryModel
import com.myonic.app.domain.model.TrainingProgramModel
import com.myonic.app.domain.model.UserProfileModel
import java.time.LocalDate

fun ExerciseEntity.toDomain() = ExerciseModel(
    id = id,
    name = name,
    description = description,
    type = ExerciseType.fromDb(type),
    muscleGroup = MuscleGroup.fromDb(muscleGroup),
    secondaryMuscleGroup = secondaryMuscleGroup?.let { MuscleGroup.fromDb(it) }?.takeIf { it != MuscleGroup.NONE },
    notes = notes,
    isCustom = isCustom,
    isArchived = isArchived,
)

fun TrainingProgramEntity.toDomain() = TrainingProgramModel(
    id = id,
    name = name,
    description = description,
    isArchived = isArchived,
    isActive = isActive,
)

fun ProgramWorkoutEntity.toDomain() = ProgramWorkoutModel(
    id = id,
    programId = programId,
    name = name,
    order = orderIndex,
    defaultDayOfWeek = DateTimeUtils.dayOfWeekFromDb(defaultDayOfWeek),
)

fun ProgramExerciseEntity.toDomain(exercise: ExerciseEntity?) = ProgramExerciseModel(
    id = id,
    programWorkoutId = programWorkoutId,
    exerciseId = exerciseId,
    exerciseName = exercise?.name ?: if (LocaleHelper.isRussian()) "Упражнение" else "Exercise",
    muscleGroup = exercise?.muscleGroup?.let { MuscleGroup.fromDb(it) } ?: MuscleGroup.NONE,
    order = orderIndex,
    sets = sets,
    reps = reps,
    repsMax = repsMax,
    weight = weight,
    rpe = rpe,
    rpeMax = rpeMax,
    restSeconds = restSeconds,
    notes = notes,
)

fun ProgramCycleEntity.toDomain() = ProgramCycleModel(
    id = id,
    programId = programId,
    cycleType = cycleType,
    currentWeekIndex = currentWeekIndex,
    totalWeeks = totalWeeks,
    configJson = configJson,
    updatedAtEpochMillis = updatedAtMillis,
)

fun ScheduledWorkoutEntity.toDomain() = ScheduledWorkoutModel(
    id = id,
    programWorkoutId = programWorkoutId,
    date = LocalDate.ofEpochDay(dateEpochDay),
    originalDate = originalDateEpochDay?.let { LocalDate.ofEpochDay(it) },
    status = ScheduledWorkoutStatus.fromDb(status),
)

fun SetEntryEntity.toDomain(isPr: Boolean = false) = SetEntryModel(
    id = id,
    workoutExerciseId = workoutExerciseId,
    setNumber = setNumber,
    weight = weight,
    reps = reps,
    rpe = rpe,
    restSeconds = restSeconds,
    comment = comment,
    completedAtEpochMillis = completedAtMillis,
    isPr = isPr,
)

fun PersonalRecordEntity.toDomain(exercise: ExerciseEntity?) = PersonalRecordModel(
    id = id,
    exerciseId = exerciseId,
    exerciseName = exercise?.name ?: if (LocaleHelper.isRussian()) "Упражнение" else "Exercise",
    muscleGroup = exercise?.muscleGroup?.let { MuscleGroup.fromDb(it) } ?: MuscleGroup.NONE,
    type = RecordType.fromDb(type),
    weight = weight,
    reps = reps,
    achievedAtEpochMillis = achievedAtMillis,
    setEntryId = setEntryId,
)

fun BodyMeasurementEntity.toDomain() = BodyMeasurementModel(
    id = id,
    date = LocalDate.ofEpochDay(dateEpochDay),
    weightKg = weightKg,
    bodyFatPercentage = bodyFatPercentage,
    neckCm = neckCm,
    chestCm = chestCm,
    waistCm = waistCm,
    hipsCm = hipsCm,
    bicepsCm = bicepsCm,
    thighCm = thighCm,
    calfCm = calfCm,
    notes = notes,
    createdAtEpochMillis = createdAtMillis,
)

fun GoalEntity.toDomain() = GoalModel(
    id = id,
    title = title,
    type = GoalType.fromDb(type),
    exerciseId = exerciseId,
    exerciseName = exerciseName,
    bodyPart = bodyPart,
    startValue = startValue,
    targetValue = targetValue,
    currentValue = currentValue,
    targetDate = targetDateEpochDay?.let { LocalDate.ofEpochDay(it) },
    status = GoalStatus.fromDb(status),
    notes = notes,
    createdAtEpochMillis = createdAtMillis,
    achievedAtEpochMillis = achievedAtMillis,
)

fun UserProfileEntity.toDomain() = UserProfileModel(
    name = name,
    birthDate = birthDateEpochDay?.let { LocalDate.ofEpochDay(it) },
    heightCm = heightCm,
    updatedAtEpochMillis = updatedAtMillis,
)

fun String.normalizeKey(): String = trim().lowercase().replace('ё', 'е')
