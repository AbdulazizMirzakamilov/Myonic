package com.myonic.app.domain.program

import kotlin.math.abs

object ProgramExerciseValidator {
    const val MIN_RPE = 5.5
    const val MAX_RPE = 10.0

    fun isValidRpe(rpe: Double?): Boolean {
        if (rpe == null) return true
        if (!rpe.isFinite()) return false
        if (rpe < MIN_RPE - 0.001 || rpe > MAX_RPE + 0.001) return false
        val doubled = rpe * 2.0
        return abs(doubled - kotlin.math.round(doubled)) < 0.01
    }

    fun validate(
        sets: Int,
        reps: Int,
        repsMax: Int?,
        weight: Double?,
        rpe: Double?,
        rpeMax: Double?,
        restSeconds: Int?,
    ): String? {
        if (sets <= 0) return "Количество подходов должно быть больше 0"
        if (reps <= 0) return "Количество повторений должно быть больше 0"
        if (repsMax != null && repsMax <= reps) {
            return "Верхняя граница повторов должна быть больше нижней"
        }
        if (weight != null && (!weight.isFinite() || weight < 0.0)) {
            return "Вес не может быть отрицательным"
        }
        if (!isValidRpe(rpe)) {
            return "RPE должно быть от 5,5 до 10 с шагом 0,5"
        }
        if (rpeMax != null) {
            if (rpe == null) return "Сначала укажите нижнее значение RPE"
            if (!isValidRpe(rpeMax)) return "Верхнее RPE должно быть от 5,5 до 10 с шагом 0,5"
            if (rpeMax <= rpe) return "Верхняя граница RPE должна быть больше нижней"
        }
        if (restSeconds != null && restSeconds < 0) {
            return "Время отдыха не может быть отрицательным"
        }
        return null
    }
}
