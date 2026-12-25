package com.myonic.app.domain.calculator

import com.myonic.app.core.i18n.LocaleHelper
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.round

enum class OneRepMaxFormula(
    private val labelRu: String,
    private val labelEn: String,
) {
    EPLEY("Эпли", "Epley"),
    BRZYCKI("Бжицки", "Brzycki"),
    LANDER("Ландер", "Lander"),
    LOMBARDI("Ломбарди", "Lombardi"),
    MAYHEW("Мэйхью", "Mayhew"),
    OCONNER("О’Коннер", "O’Conner"),
    WATHAN("Ватан", "Wathan");

    val label: String
        get() = if (LocaleHelper.isRussian()) labelRu else labelEn
}

data class FormulaResult(
    val formula: OneRepMaxFormula,
    val valueKg: Double,
)

data class OneRepMaxEstimate(
    val results: List<FormulaResult>,
    val averageKg: Double,
    val roundedAverageKg: Double,
    val isLowAccuracy: Boolean,
)

/**
 * Bench-press 1RM estimator across 7 standard formulas.
 * Note: Formulas are NOT auto-saved as personal records — they are used strictly
 * in the dedicated bench-press 1RM calculator (and optional reference display for flat barbell bench).
 */
object OneRepMaxCalculator {
    const val MAX_REPS = 12
    const val LOW_ACCURACY_ABOVE_REPS = 10
    const val PLATE_STEP_KG = 2.5

    fun roundToPlateStep(weightKg: Double, stepKg: Double = PLATE_STEP_KG): Double {
        if (!weightKg.isFinite() || weightKg <= 0.0 || stepKg <= 0.0) return 0.0
        val units = weightKg / stepKg
        val roundedUnits = if (units >= 0.0) kotlin.math.floor(units + 0.5) else kotlin.math.ceil(units - 0.5)
        return roundedUnits * stepKg
    }

    fun calculate(formula: OneRepMaxFormula, weightKg: Double, reps: Int): Double {
        if (!weightKg.isFinite() || weightKg <= 0.0 || reps < 1 || reps > MAX_REPS) return 0.0
        if (reps == 1) return weightKg
        val w = weightKg
        val r = reps.toDouble()
        val raw = when (formula) {
            OneRepMaxFormula.EPLEY -> w * (1.0 + r / 30.0)
            OneRepMaxFormula.BRZYCKI -> w * 36.0 / (37.0 - r)
            OneRepMaxFormula.LANDER -> 100.0 * w / (101.3 - 2.67123 * r)
            OneRepMaxFormula.LOMBARDI -> w * r.pow(0.10)
            OneRepMaxFormula.MAYHEW -> 100.0 * w / (52.2 + 41.9 * exp(-0.055 * r))
            OneRepMaxFormula.OCONNER -> w * (1.0 + 0.025 * r)
            OneRepMaxFormula.WATHAN -> 100.0 * w / (48.8 + 53.8 * exp(-0.075 * r))
        }
        return if (raw.isFinite() && raw > 0.0) raw else 0.0
    }

    fun estimateAll(weightKg: Double, reps: Int): OneRepMaxEstimate? {
        if (!weightKg.isFinite() || weightKg <= 0.0 || reps < 1 || reps > MAX_REPS) return null
        val list = OneRepMaxFormula.entries.map { f ->
            FormulaResult(f, round(calculate(f, weightKg, reps) * 10.0) / 10.0)
        }
        val avg = list.map { it.valueKg }.average()
        val roundedAvg = roundToPlateStep(avg, PLATE_STEP_KG)
        return OneRepMaxEstimate(
            results = list,
            averageKg = round(avg * 10.0) / 10.0,
            roundedAverageKg = roundedAvg,
            isLowAccuracy = reps > LOW_ACCURACY_ABOVE_REPS,
        )
    }

    fun calculateBenchAverage1Rm(weightKg: Double, reps: Int): Double {
        if (!weightKg.isFinite() || weightKg <= 0.0 || reps < 1 || reps > MAX_REPS) return 0.0
        if (reps == 1) return roundToPlateStep(weightKg, PLATE_STEP_KG)
        val avg = OneRepMaxFormula.entries.map { calculate(it, weightKg, reps) }.average()
        return roundToPlateStep(avg, PLATE_STEP_KG)
    }

    /**
     * Strict flat barbell bench press matcher — excludes squat, deadlift, dumbbells,
     * incline/decline presses, smith/machines, close-grip, and overhead presses.
     */
    fun isBenchPress(exerciseName: String): Boolean {
        val n = exerciseName.trim().lowercase().replace('ё', 'е')
        if (n.isEmpty()) return false

        val isExcluded = listOf(
            "гантел", "тренажер", "в смите", "смит", "наклон", "стоя", "сидя",
            "армей", "узким", "француз", "ногами", "блок", "присед", "становая",
            "румын", "обратн", "в хаммере", "хаммер",
        ).any { n.contains(it) }
        if (isExcluded) return false

        return n == "жим лежа" ||
            n == "жим штанги лежа" ||
            n == "жим" ||
            n == "bench press" ||
            n == "barbell bench press"
    }
}
