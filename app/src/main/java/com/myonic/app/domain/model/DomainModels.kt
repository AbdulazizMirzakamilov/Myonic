package com.myonic.app.domain.model

import androidx.compose.runtime.Immutable
import com.myonic.app.core.i18n.LocaleHelper
import java.time.DayOfWeek
import java.time.LocalDate
import kotlin.math.abs

@Immutable
data class ExerciseModel(
    val id: Long,
    val name: String,
    val description: String = "",
    val type: ExerciseType = ExerciseType.COMPOUND,
    val muscleGroup: MuscleGroup = MuscleGroup.NONE,
    val secondaryMuscleGroup: MuscleGroup? = null,
    val notes: String = "",
    val isCustom: Boolean = false,
    val isArchived: Boolean = false,
)

@Immutable
data class TrainingProgramModel(
    val id: Long,
    val name: String,
    val description: String = "",
    val isArchived: Boolean = false,
    val isActive: Boolean = false,
)

@Immutable
data class ProgramWorkoutModel(
    val id: Long,
    val programId: Long,
    val name: String,
    val order: Int,
    val defaultDayOfWeek: DayOfWeek? = null,
)

@Immutable
data class ProgramExerciseModel(
    val id: Long,
    val programWorkoutId: Long,
    val exerciseId: Long,
    val exerciseName: String = "",
    val muscleGroup: MuscleGroup = MuscleGroup.NONE,
    val order: Int,
    val sets: Int,
    val reps: Int,
    val repsMax: Int? = null,
    val weight: Double? = null,
    val rpe: Double? = null,
    val rpeMax: Double? = null,
    val restSeconds: Int? = null,
    val notes: String = "",
)

@Immutable
data class ProgramCycleModel(
    val id: Long,
    val programId: Long,
    val cycleType: String,
    val currentWeekIndex: Int,
    val totalWeeks: Int,
    val configJson: String,
    val updatedAtEpochMillis: Long,
) {
    companion object {
        const val TEXAS_METHOD_TYPE = "TexasMethod"
    }
}

@Immutable
data class ProgramWithWorkouts(
    val program: TrainingProgramModel,
    val workouts: List<ProgramWorkoutWithExercises>,
    val cycle: ProgramCycleModel? = null,
)

@Immutable
data class ProgramWorkoutWithExercises(
    val workout: ProgramWorkoutModel,
    val exercises: List<ProgramExerciseModel>,
)

@Immutable
data class ScheduledWorkoutModel(
    val id: Long,
    val programWorkoutId: Long,
    val date: LocalDate,
    val originalDate: LocalDate?,
    val status: ScheduledWorkoutStatus,
)

@Immutable
data class CalendarDayIndicators(
    val date: LocalDate,
    val hasCompleted: Boolean = false,
    val hasPlanned: Boolean = false,
    val hasMissed: Boolean = false,
)

@Immutable
data class CalendarWorkoutItem(
    val key: String,
    val date: LocalDate,
    val status: CalendarWorkoutStatus,
    val title: String,
    val subtitle: String = "",
    val sessionId: Long? = null,
    val scheduledWorkoutId: Long? = null,
    val programWorkoutId: Long? = null,
    val startedAtEpochMillis: Long? = null,
    val finishedAtEpochMillis: Long? = null,
    val durationMinutes: Long? = null,
    val totalSets: Int = 0,
    val totalVolumeKg: Double = 0.0,
    val previewLines: List<String> = emptyList(),
)

@Immutable
data class SessionListItem(
    val sessionId: Long,
    val title: String,
    val startedAtEpochMillis: Long,
    val finishedAtEpochMillis: Long,
    val durationMinutes: Long,
    val exercisesCount: Int,
    val setsCount: Int,
    val totalVolumeKg: Double,
    val comment: String = "",
)

@Immutable
data class SetEntryModel(
    val id: Long,
    val workoutExerciseId: Long,
    val setNumber: Int,
    val weight: Double,
    val reps: Int,
    val rpe: Double? = null,
    val restSeconds: Int? = null,
    val comment: String = "",
    val completedAtEpochMillis: Long,
    val isPr: Boolean = false,
)

@Immutable
data class PreviousSetHint(
    val dateLabel: String,
    val setsSummary: String,
    val lastWeight: Double,
    val lastReps: Int,
)

@Immutable
data class WorkoutExerciseDetail(
    val id: Long,
    val sessionId: Long,
    val exerciseId: Long,
    val exerciseName: String,
    val muscleGroup: MuscleGroup,
    val order: Int,
    val plannedSets: Int?,
    val plannedReps: Int?,
    val plannedRepsMax: Int?,
    val plannedWeight: Double?,
    val plannedRpe: Double?,
    val plannedRpeMax: Int? = null,
    val plannedRpeMaxDouble: Double? = null,
    val plannedRestSeconds: Int?,
    val isSkipped: Boolean,
    val notes: String,
    val sets: List<SetEntryModel>,
    val previousHint: PreviousSetHint? = null,
)

@Immutable
data class WorkoutSessionFull(
    val id: Long,
    val scheduledWorkoutId: Long?,
    val title: String,
    val startedAtEpochMillis: Long,
    val finishedAtEpochMillis: Long?,
    val comment: String,
    val exercises: List<WorkoutExerciseDetail>,
)

@Immutable
data class PersonalRecordModel(
    val id: Long,
    val exerciseId: Long,
    val exerciseName: String = "",
    val muscleGroup: MuscleGroup = MuscleGroup.NONE,
    val type: RecordType,
    val weight: Double,
    val reps: Int,
    val achievedAtEpochMillis: Long,
    val setEntryId: Long?,
)

@Immutable
data class BodyMeasurementModel(
    val id: Long,
    val date: LocalDate,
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
    val createdAtEpochMillis: Long = 0L,
)

@Immutable
data class WeightDataPoint(
    val date: LocalDate,
    val weightKg: Double,
)

@Immutable
data class WeightTrendStats(
    val currentWeight: Double,
    val startWeight: Double,
    val deltaKg: Double,
    val minWeight: Double,
    val maxWeight: Double,
    val count: Int,
)

@Immutable
data class GoalModel(
    val id: Long,
    val title: String,
    val type: GoalType,
    val exerciseId: Long? = null,
    val exerciseName: String? = null,
    val bodyPart: String? = null,
    val startValue: Double,
    val targetValue: Double,
    val currentValue: Double,
    val targetDate: LocalDate? = null,
    val status: GoalStatus = GoalStatus.ACTIVE,
    val notes: String = "",
    val createdAtEpochMillis: Long = 0L,
    val achievedAtEpochMillis: Long? = null,
) {
    val isDecreasing: Boolean
        get() = targetValue < startValue

    val isTargetMet: Boolean
        get() = if (isDecreasing) {
            currentValue <= targetValue + 0.001
        } else {
            currentValue >= targetValue - 0.001
        }

    val progressFraction: Float
        get() {
            val range = abs(targetValue - startValue)
            if (range < 0.0001) return if (isTargetMet) 1f else 0f
            val done = if (isDecreasing) startValue - currentValue else currentValue - startValue
            return (done / range).toFloat().coerceIn(0f, 1f)
        }

    val progressPercent: Int
        get() = (progressFraction * 100f).toInt().coerceIn(0, 100)

    val remainingValue: Double
        get() = if (isTargetMet) 0.0 else abs(targetValue - currentValue)

    val unit: String
        get() {
            val ru = LocaleHelper.isRussian()
            return when (type) {
                GoalType.EXERCISE_WEIGHT, GoalType.BODY_WEIGHT -> if (ru) "кг" else "kg"
                GoalType.WORKOUTS_FREQUENCY -> if (ru) "тр." else "wkt"
                GoalType.BODY_MEASUREMENT -> {
                    val metric = BodyPartMetric.fromKey(bodyPart)
                    if (metric == BodyPartMetric.BODY_FAT) "%" else if (ru) "см" else "cm"
                }
            }
        }
}

@Immutable
data class UserProfileModel(
    val name: String = "",
    val birthDate: LocalDate? = null,
    val heightCm: Double? = null,
    val updatedAtEpochMillis: Long = 0L,
) {
    fun displayName(): String = name.trim().ifEmpty { DEFAULT_NAME }
    fun initial(): String = displayName().firstOrNull()?.uppercase() ?: "M"
    fun age(asOf: LocalDate = LocalDate.now()): Int? {
        val dob = birthDate ?: return null
        if (dob.isAfter(asOf)) return null
        var years = asOf.year - dob.year
        if (asOf.monthValue < dob.monthValue || (asOf.monthValue == dob.monthValue && asOf.dayOfMonth < dob.dayOfMonth)) {
            years--
        }
        return years.takeIf { it >= 0 }
    }

    companion object {
        val DEFAULT_NAME: String
            get() = if (LocaleHelper.isRussian()) "Атлет Myonic" else "Myonic Athlete"
        const val MIN_HEIGHT_CM = 50.0
        const val MAX_HEIGHT_CM = 260.0
        const val MIN_WEIGHT_KG = 20.0
        const val MAX_WEIGHT_KG = 350.0
        const val MIN_BIRTH_YEAR = 1900
        const val MIN_AGE_YEARS = 10
        const val MAX_AGE_YEARS = 100

        fun minBirthDate(asOf: LocalDate = LocalDate.now()): LocalDate =
            asOf.minusYears(MAX_AGE_YEARS.toLong())

        fun maxBirthDate(asOf: LocalDate = LocalDate.now()): LocalDate =
            asOf.minusYears(MIN_AGE_YEARS.toLong())

        fun isValidBirthDate(date: LocalDate, asOf: LocalDate = LocalDate.now()): Boolean =
            !date.isBefore(minBirthDate(asOf)) && !date.isAfter(maxBirthDate(asOf))
    }
}

@Immutable
data class WeeklyVolumePoint(
    val weekStart: LocalDate,
    val label: String,
    val volumeKg: Double,
    val workoutsCount: Int,
)

@Immutable
data class MuscleGroupDistributionItem(
    val muscleGroup: MuscleGroup,
    val volumeKg: Double,
    val setsCount: Int,
    val percentage: Int,
)

@Immutable
data class AnalyticsSummary(
    val totalWorkouts: Int,
    val totalSets: Int,
    val totalReps: Int,
    val totalVolumeKg: Double,
    val avgDurationMinutes: Int,
    val workoutsPerWeek: Double,
    val prCount: Int,
    val compoundSets: Int,
    val isolationSets: Int,
    val weeklyPoints: List<WeeklyVolumePoint>,
    val muscleDistribution: List<MuscleGroupDistributionItem>,
)

@Immutable
data class PlanFactExerciseReport(
    val workoutExerciseId: Long,
    val exerciseId: Long,
    val exerciseName: String,
    val hasPlan: Boolean,
    val plannedSets: Int?,
    val actualSets: Int,
    val plannedRepsTotal: Int?,
    val actualRepsTotal: Int,
    val plannedWeight: Double?,
    val actualAvgWeight: Double?,
    val compliancePercent: Int,
    val statusText: String,
    val tone: ComplianceTone,
    val sets: List<SetEntryModel>,
)

enum class ComplianceTone {
    EXCELLENT,
    GOOD,
    PARTIAL,
    LOW,
    FREE,
}

@Immutable
data class PlanFactReport(
    val hasPlan: Boolean,
    val overallPercent: Int,
    val statusText: String,
    val tone: ComplianceTone,
    val totalPlannedSets: Int,
    val totalActualSets: Int,
    val totalPlannedReps: Int,
    val totalActualReps: Int,
    val totalPlannedVolumeKg: Double,
    val totalActualVolumeKg: Double,
    val exercises: List<PlanFactExerciseReport>,
)

@Immutable
data class CycleAdvancePrompt(
    val programId: Long,
    val programName: String,
    val currentWeek: Int,
    val nextWeek: Int,
    val totalWeeks: Int,
)

@Immutable
data class NotificationPlanItem(
    val category: NotificationCategory,
    val title: String,
    val body: String,
    val triggerAtEpochMillis: Long,
)
