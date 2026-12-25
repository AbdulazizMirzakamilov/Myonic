package com.myonic.app.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "exercises",
    indices = [Index(value = ["muscleGroup"])],
)
data class ExerciseEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val description: String = "",
    val type: Int = 0, // ExerciseType.dbValue
    val muscleGroup: Int = 0, // MuscleGroup.dbValue
    val secondaryMuscleGroup: Int? = null,
    val notes: String = "",
    val isCustom: Boolean = false,
    val isArchived: Boolean = false,
)

@Entity(tableName = "training_programs")
data class TrainingProgramEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val description: String = "",
    val isArchived: Boolean = false,
    val isActive: Boolean = false,
    val createdAtEpochDay: Long = 0L,
)

@Entity(
    tableName = "program_workouts",
    foreignKeys = [
        ForeignKey(
            entity = TrainingProgramEntity::class,
            parentColumns = ["id"],
            childColumns = ["programId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index(value = ["programId"])],
)
data class ProgramWorkoutEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val programId: Long,
    val name: String,
    val orderIndex: Int,
    val defaultDayOfWeek: Int? = null, // ISO 1..7 (Mon..Sun)
)

@Entity(
    tableName = "program_exercises",
    foreignKeys = [
        ForeignKey(
            entity = ProgramWorkoutEntity::class,
            parentColumns = ["id"],
            childColumns = ["programWorkoutId"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = ExerciseEntity::class,
            parentColumns = ["id"],
            childColumns = ["exerciseId"],
            onDelete = ForeignKey.RESTRICT,
        ),
    ],
    indices = [
        Index(value = ["programWorkoutId"]),
        Index(value = ["exerciseId"]),
    ],
)
data class ProgramExerciseEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val programWorkoutId: Long,
    val exerciseId: Long,
    val orderIndex: Int,
    val sets: Int,
    val reps: Int,
    val repsMax: Int? = null,
    val weight: Double? = null,
    val rpe: Double? = null,
    val rpeMax: Double? = null,
    val restSeconds: Int? = null,
    val notes: String = "",
)

@Entity(
    tableName = "program_cycles",
    foreignKeys = [
        ForeignKey(
            entity = TrainingProgramEntity::class,
            parentColumns = ["id"],
            childColumns = ["programId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index(value = ["programId"], unique = true)],
)
data class ProgramCycleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val programId: Long,
    val cycleType: String,
    val currentWeekIndex: Int = 1,
    val totalWeeks: Int = 12,
    val configJson: String = "",
    val updatedAtMillis: Long,
)

@Entity(
    tableName = "scheduled_workouts",
    foreignKeys = [
        ForeignKey(
            entity = ProgramWorkoutEntity::class,
            parentColumns = ["id"],
            childColumns = ["programWorkoutId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(value = ["dateEpochDay"]),
        Index(value = ["originalDateEpochDay"]),
        Index(value = ["programWorkoutId", "dateEpochDay"], unique = true),
    ],
)
data class ScheduledWorkoutEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val programWorkoutId: Long,
    val dateEpochDay: Long,
    val originalDateEpochDay: Long? = null,
    val status: Int = 0, // ScheduledWorkoutStatus.dbValue
)

@Entity(
    tableName = "workout_sessions",
    foreignKeys = [
        ForeignKey(
            entity = ScheduledWorkoutEntity::class,
            parentColumns = ["id"],
            childColumns = ["scheduledWorkoutId"],
            onDelete = ForeignKey.SET_NULL,
        ),
    ],
    indices = [
        Index(value = ["startedAtMillis"]),
        Index(value = ["finishedAtMillis"]),
        Index(value = ["scheduledWorkoutId"]),
    ],
)
data class WorkoutSessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val scheduledWorkoutId: Long? = null,
    val title: String,
    val startedAtMillis: Long,
    val finishedAtMillis: Long? = null,
    val comment: String = "",
)

@Entity(
    tableName = "workout_exercises",
    foreignKeys = [
        ForeignKey(
            entity = WorkoutSessionEntity::class,
            parentColumns = ["id"],
            childColumns = ["workoutSessionId"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = ExerciseEntity::class,
            parentColumns = ["id"],
            childColumns = ["exerciseId"],
            onDelete = ForeignKey.RESTRICT,
        ),
    ],
    indices = [
        Index(value = ["workoutSessionId"]),
        Index(value = ["exerciseId"]),
    ],
)
data class WorkoutExerciseEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val workoutSessionId: Long,
    val exerciseId: Long,
    val orderIndex: Int,
    val plannedSets: Int? = null,
    val plannedReps: Int? = null,
    val plannedRepsMax: Int? = null,
    val plannedWeight: Double? = null,
    val plannedRpe: Double? = null,
    val plannedRpeMax: Double? = null,
    val plannedRestSeconds: Int? = null,
    val isSkipped: Boolean = false,
    val notes: String = "",
)

@Entity(
    tableName = "set_entries",
    foreignKeys = [
        ForeignKey(
            entity = WorkoutExerciseEntity::class,
            parentColumns = ["id"],
            childColumns = ["workoutExerciseId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index(value = ["workoutExerciseId"])],
)
data class SetEntryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val workoutExerciseId: Long,
    val setNumber: Int,
    val weight: Double,
    val reps: Int,
    val rpe: Double? = null,
    val restSeconds: Int? = null,
    val comment: String = "",
    val completedAtMillis: Long,
)

@Entity(
    tableName = "personal_records",
    foreignKeys = [
        ForeignKey(
            entity = ExerciseEntity::class,
            parentColumns = ["id"],
            childColumns = ["exerciseId"],
            onDelete = ForeignKey.RESTRICT,
        ),
        ForeignKey(
            entity = SetEntryEntity::class,
            parentColumns = ["id"],
            childColumns = ["setEntryId"],
            onDelete = ForeignKey.SET_NULL,
        ),
    ],
    indices = [
        Index(value = ["exerciseId", "type"]),
        Index(value = ["achievedAtMillis"]),
        Index(value = ["setEntryId"]),
    ],
)
data class PersonalRecordEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val exerciseId: Long,
    val type: Int, // RecordType.dbValue
    val weight: Double,
    val reps: Int = 1,
    val achievedAtMillis: Long,
    val setEntryId: Long? = null,
)

@Entity(
    tableName = "body_measurements",
    indices = [Index(value = ["dateEpochDay"])],
)
data class BodyMeasurementEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val dateEpochDay: Long,
    val weightKg: Double,
    val bodyFatPercentage: Double? = null,
    val neckCm: Double? = null,
    val chestCm: Double? = null,
    val waistCm: Double? = null,
    val hipsCm: Double? = null,
    val bicepsCm: Double? = null,
    val thighCm: Double? = null,
    val calfCm: Double? = null,
    val notes: String = "",
    val createdAtMillis: Long,
)

@Entity(
    tableName = "goals",
    foreignKeys = [
        ForeignKey(
            entity = ExerciseEntity::class,
            parentColumns = ["id"],
            childColumns = ["exerciseId"],
            onDelete = ForeignKey.SET_NULL,
        ),
    ],
    indices = [
        Index(value = ["status"]),
        Index(value = ["exerciseId"]),
        Index(value = ["targetDateEpochDay"]),
    ],
)
data class GoalEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val type: Int, // GoalType.dbValue
    val exerciseId: Long? = null,
    val exerciseName: String? = null,
    val bodyPart: String? = null,
    val startValue: Double,
    val targetValue: Double,
    val currentValue: Double,
    val targetDateEpochDay: Long? = null,
    val status: Int = 0, // GoalStatus.dbValue
    val notes: String = "",
    val createdAtMillis: Long,
    val achievedAtMillis: Long? = null,
)

@Entity(tableName = "user_profile")
data class UserProfileEntity(
    @PrimaryKey val id: Long = 1L,
    val name: String = "",
    val birthDateEpochDay: Long? = null,
    val heightCm: Double? = null,
    val updatedAtMillis: Long = 0L,
)
