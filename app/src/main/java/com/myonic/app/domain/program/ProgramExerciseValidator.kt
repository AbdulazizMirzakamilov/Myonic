package com.myonic.app.domain.program

import com.myonic.app.core.i18n.LocaleHelper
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
        val ru = LocaleHelper.isRussian()
        if (sets <= 0) {
            return if (ru) "Количество подходов должно быть больше 0"
            else "Number of sets must be greater than 0"
        }
        if (reps <= 0) {
            return if (ru) "Количество повторений должно быть больше 0"
            else "Number of reps must be greater than 0"
        }
        if (repsMax != null && repsMax <= reps) {
            return if (ru) "Верхняя граница повторов должна быть больше нижней"
            else "Max reps must be greater than min reps"
        }
        if (weight != null && (!weight.isFinite() || weight < 0.0)) {
            return if (ru) "Вес не может быть отрицательным"
            else "Weight cannot be negative"
        }
        if (!isValidRpe(rpe)) {
            return if (ru) "RPE должно быть от 5,5 до 10 с шагом 0,5"
            else "RPE must be between 5.5 and 10 in 0.5 steps"
        }
        if (rpeMax != null) {
            if (rpe == null) {
                return if (ru) "Сначала укажите нижнее значение RPE"
                else "Specify the lower RPE bound first"
            }
            if (!isValidRpe(rpeMax)) {
                return if (ru) "Верхнее RPE должно быть от 5,5 до 10 с шагом 0,5"
                else "Max RPE must be between 5.5 and 10 in 0.5 steps"
            }
            if (rpeMax <= rpe) {
                return if (ru) "Верхняя граница RPE должна быть больше нижней"
                else "Max RPE must be greater than min RPE"
            }
        }
        if (restSeconds != null && restSeconds < 0) {
            return if (ru) "Время отдыха не может быть отрицательным"
            else "Rest time cannot be negative"
        }
        return null
    }
}
