package com.myonic.app.domain.analysis

import com.myonic.app.core.format.Formatters
import com.myonic.app.core.i18n.LocaleHelper
import com.myonic.app.domain.model.ComplianceTone
import com.myonic.app.domain.model.PlanFactExerciseReport
import com.myonic.app.domain.model.PlanFactReport
import com.myonic.app.domain.model.WorkoutSessionFull
import kotlin.math.min
import kotlin.math.roundToInt

object PlanFactAnalyzer {
    fun analyze(session: WorkoutSessionFull): PlanFactReport {
        val ru = LocaleHelper.isRussian()
        var totalPlannedSets = 0
        var totalActualSets = 0
        var totalPlannedReps = 0
        var totalActualReps = 0
        var totalPlannedVolume = 0.0
        var totalActualVolume = 0.0

        val exerciseReports = session.exercises.map { ex ->
            val actualSets = ex.sets.size
            val actualRepsTotal = ex.sets.sumOf { it.reps }
            val actualVolume = ex.sets.sumOf { it.weight * it.reps }
            val actualAvgWeight = if (ex.sets.isNotEmpty()) {
                ex.sets.map { it.weight }.average()
            } else {
                null
            }

            totalActualSets += actualSets
            totalActualReps += actualRepsTotal
            totalActualVolume += actualVolume

            val pSets = ex.plannedSets
            val pReps = ex.plannedReps
            val hasPlan = pSets != null && pSets > 0 && pReps != null && pReps > 0

            if (!hasPlan) {
                return@map PlanFactExerciseReport(
                    workoutExerciseId = ex.id,
                    exerciseId = ex.exerciseId,
                    exerciseName = ex.exerciseName,
                    hasPlan = false,
                    plannedSets = null,
                    actualSets = actualSets,
                    plannedRepsTotal = null,
                    actualRepsTotal = actualRepsTotal,
                    plannedWeight = ex.plannedWeight,
                    actualAvgWeight = actualAvgWeight,
                    compliancePercent = if (actualSets > 0) 100 else 0,
                    statusText = when {
                        ex.isSkipped -> if (ru) "Пропущено" else "Skipped"
                        actualSets > 0 -> if (ru) "Вне плана" else "Unplanned"
                        else -> if (ru) "Не выполнено" else "Not done"
                    },
                    tone = ComplianceTone.FREE,
                    sets = ex.sets,
                )
            }

            val plannedRepsTotal = pSets * pReps
            totalPlannedSets += pSets
            totalPlannedReps += plannedRepsTotal
            if (ex.plannedWeight != null && ex.plannedWeight > 0) {
                totalPlannedVolume += plannedRepsTotal * ex.plannedWeight
            }

            val setsScore = min(1.0, actualSets.toDouble() / pSets.toDouble())
            val repsScore = min(1.0, actualRepsTotal.toDouble() / plannedRepsTotal.toDouble())
            val overallScore = if (ex.plannedWeight != null && ex.plannedWeight > 0 && actualAvgWeight != null) {
                val weightScore = min(1.0, actualAvgWeight / ex.plannedWeight)
                0.4 * setsScore + 0.4 * repsScore + 0.2 * weightScore
            } else {
                0.5 * setsScore + 0.5 * repsScore
            }
            val pct = (overallScore * 100.0).roundToInt().coerceIn(0, 100)
            val tone = when {
                pct >= 100 -> ComplianceTone.EXCELLENT
                pct >= 80 -> ComplianceTone.GOOD
                pct >= 50 -> ComplianceTone.PARTIAL
                else -> ComplianceTone.LOW
            }
            val statusText = when {
                ex.isSkipped -> if (ru) "Пропущено" else "Skipped"
                pct >= 100 -> if (ru) "Выполнено" else "Completed"
                pct >= 80 -> if (ru) "Почти по плану" else "Almost on plan"
                pct >= 50 -> if (ru) "Частично" else "Partial"
                else -> if (ru) "Ниже плана" else "Below plan"
            }

            PlanFactExerciseReport(
                workoutExerciseId = ex.id,
                exerciseId = ex.exerciseId,
                exerciseName = ex.exerciseName,
                hasPlan = true,
                plannedSets = pSets,
                actualSets = actualSets,
                plannedRepsTotal = plannedRepsTotal,
                actualRepsTotal = actualRepsTotal,
                plannedWeight = ex.plannedWeight,
                actualAvgWeight = actualAvgWeight,
                compliancePercent = pct,
                statusText = statusText,
                tone = tone,
                sets = ex.sets,
            )
        }

        val plannedExercises = exerciseReports.filter { it.hasPlan }
        val hasSessionPlan = plannedExercises.isNotEmpty()
        val overallPercent = if (hasSessionPlan) {
            plannedExercises.map { it.compliancePercent }.average().roundToInt().coerceIn(0, 100)
        } else {
            100
        }
        val overallTone = if (!hasSessionPlan) {
            ComplianceTone.FREE
        } else {
            when {
                overallPercent >= 100 -> ComplianceTone.EXCELLENT
                overallPercent >= 85 -> ComplianceTone.GOOD
                overallPercent >= 60 -> ComplianceTone.PARTIAL
                else -> ComplianceTone.LOW
            }
        }
        val overallStatus = if (!hasSessionPlan) {
            if (ru) "Свободная тренировка" else "Free workout"
        } else {
            when (overallTone) {
                ComplianceTone.EXCELLENT -> if (ru) "План выполнен полностью" else "Plan completed"
                ComplianceTone.GOOD -> if (ru) "Отличное выполнение" else "Great execution"
                ComplianceTone.PARTIAL -> if (ru) "Выполнено частично" else "Partially completed"
                ComplianceTone.LOW -> if (ru) "Существенно ниже плана" else "Well below plan"
                ComplianceTone.FREE -> if (ru) "Свободная тренировка" else "Free workout"
            }
        }

        return PlanFactReport(
            hasPlan = hasSessionPlan,
            overallPercent = overallPercent,
            statusText = overallStatus,
            tone = overallTone,
            totalPlannedSets = totalPlannedSets,
            totalActualSets = totalActualSets,
            totalPlannedReps = totalPlannedReps,
            totalActualReps = totalActualReps,
            totalPlannedVolumeKg = totalPlannedVolume,
            totalActualVolumeKg = totalActualVolume,
            exercises = exerciseReports,
        )
    }

    fun formatPlanSummary(
        sets: Int?,
        reps: Int?,
        repsMax: Int?,
        weight: Double?,
        rpe: Double?,
        rpeMax: Double?,
        restSeconds: Int?,
    ): String {
        val locale = LocaleHelper.currentLocale(null)
        val ru = LocaleHelper.isRussian(locale)
        val parts = mutableListOf<String>()
        if (sets != null && reps != null) {
            val repsPart = if (repsMax != null && repsMax > reps) "$reps–$repsMax" else "$reps"
            parts += "$sets×$repsPart"
        }
        if (weight != null && weight > 0) {
            parts += Formatters.weight(weight, locale)
        }
        if (rpe != null) {
            val rpePart = if (rpeMax != null && rpeMax > rpe) {
                "RPE ${Formatters.rpe(rpe, locale)}–${Formatters.rpe(rpeMax, locale)}"
            } else {
                "RPE ${Formatters.rpe(rpe, locale)}"
            }
            parts += rpePart
        }
        if (restSeconds != null && restSeconds > 0) {
            val restLabel = if (ru) "отдых" else "rest"
            parts += "$restLabel ${Formatters.restSeconds(restSeconds, locale)}"
        }
        return parts.joinToString(" • ")
    }
}
