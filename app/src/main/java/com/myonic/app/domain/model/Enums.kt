package com.myonic.app.domain.model

import androidx.annotation.StringRes
import com.myonic.app.R

enum class ExerciseType(
    val dbValue: Int,
    val label: String,
    @param:StringRes val labelRes: Int,
) {
    COMPOUND(0, "Базовое", R.string.ex_type_compound),
    ISOLATION(1, "Изолирующее", R.string.ex_type_isolation);

    companion object {
        fun fromDb(value: Int): ExerciseType = entries.firstOrNull { it.dbValue == value } ?: COMPOUND
    }
}

enum class MuscleGroup(
    val dbValue: Int,
    val label: String,
    @param:StringRes val labelRes: Int,
) {
    NONE(0, "Другое", R.string.muscle_none),
    CHEST(1, "Грудь", R.string.muscle_chest),
    BACK(2, "Спина", R.string.muscle_back),
    SHOULDERS(3, "Плечи", R.string.muscle_shoulders),
    BICEPS(4, "Бицепс", R.string.muscle_biceps),
    TRICEPS(5, "Трицепс", R.string.muscle_triceps),
    FOREARMS(6, "Предплечья", R.string.muscle_forearms),
    QUADRICEPS(7, "Квадрицепс", R.string.muscle_quadriceps),
    HAMSTRINGS(8, "Бицепс бедра", R.string.muscle_hamstrings),
    GLUTES(9, "Ягодицы", R.string.muscle_glutes),
    CALVES(10, "Икры", R.string.muscle_calves),
    ABS(11, "Пресс", R.string.muscle_abs);

    companion object {
        fun fromDb(value: Int): MuscleGroup = entries.firstOrNull { it.dbValue == value } ?: NONE

        val selectable: List<MuscleGroup> = entries.filter { it != NONE }
    }
}

enum class ScheduledWorkoutStatus(val dbValue: Int) {
    PLANNED(0),
    COMPLETED(1),
    CANCELLED(2);

    companion object {
        fun fromDb(value: Int): ScheduledWorkoutStatus =
            entries.firstOrNull { it.dbValue == value } ?: PLANNED
    }
}

enum class RecordType(
    val dbValue: Int,
    val label: String,
    val shortLabel: String,
    @param:StringRes val labelRes: Int,
    @param:StringRes val shortLabelRes: Int,
) {
    ONE_REP_MAX(0, "Расчётный 1ПМ", "1ПМ", R.string.record_1rm, R.string.record_1rm_short),
    FIVE_REP_MAX(1, "5ПМ", "5ПМ", R.string.record_5rm, R.string.record_5rm_short),
    MAX_WEIGHT(2, "Макс. вес", "Вес", R.string.record_max_weight, R.string.record_max_weight_short);

    companion object {
        fun fromDb(value: Int): RecordType = entries.firstOrNull { it.dbValue == value } ?: MAX_WEIGHT
    }
}

enum class GoalType(
    val dbValue: Int,
    val label: String,
    @param:StringRes val labelRes: Int,
) {
    EXERCISE_WEIGHT(0, "Вес в упражнении", R.string.goal_type_exercise_weight),
    BODY_WEIGHT(1, "Вес тела", R.string.goal_type_body_weight),
    BODY_MEASUREMENT(2, "Замер тела", R.string.goal_type_body_measurement),
    WORKOUTS_FREQUENCY(3, "Тренировок в месяц", R.string.goal_type_workouts_frequency);

    companion object {
        fun fromDb(value: Int): GoalType = entries.firstOrNull { it.dbValue == value } ?: EXERCISE_WEIGHT
    }
}

enum class GoalStatus(
    val dbValue: Int,
    val label: String,
    @param:StringRes val labelRes: Int,
) {
    ACTIVE(0, "Активная", R.string.goal_status_active),
    ACHIEVED(1, "Достигнута", R.string.goal_status_achieved),
    ARCHIVED(2, "В архиве", R.string.goal_status_archived);

    companion object {
        fun fromDb(value: Int): GoalStatus = entries.firstOrNull { it.dbValue == value } ?: ACTIVE
    }
}

enum class BodyPartMetric(
    val key: String,
    val label: String,
    val unit: String,
    @param:StringRes val labelRes: Int,
    @param:StringRes val unitRes: Int,
    val decreasingByDefault: Boolean = false,
) {
    BICEPS("biceps", "Бицепс", "см", R.string.body_part_biceps, R.string.unit_cm),
    CHEST("chest", "Грудь", "см", R.string.body_part_chest, R.string.unit_cm),
    WAIST("waist", "Талия", "см", R.string.body_part_waist, R.string.unit_cm, decreasingByDefault = true),
    HIPS("hips", "Бёдра", "см", R.string.body_part_hips, R.string.unit_cm),
    THIGH("thigh", "Бедро", "см", R.string.body_part_thigh, R.string.unit_cm),
    NECK("neck", "Шея", "см", R.string.body_part_neck, R.string.unit_cm),
    CALF("calf", "Икры", "см", R.string.body_part_calf, R.string.unit_cm),
    BODY_FAT("body_fat", "Процент жира", "%", R.string.body_part_body_fat, R.string.unit_pct, decreasingByDefault = true);

    companion object {
        fun fromKey(raw: String?): BodyPartMetric? {
            if (raw.isNullOrBlank()) return null
            val normalized = raw.trim().lowercase().replace('ё', 'е')
            return when (normalized) {
                "biceps", "бицепс" -> BICEPS
                "chest", "грудь" -> CHEST
                "waist", "талия" -> WAIST
                "hips", "бедра", "ягодицы" -> HIPS
                "thigh", "бедро" -> THIGH
                "neck", "шея" -> NECK
                "calf", "calves", "икры", "голень" -> CALF
                "body_fat", "bodyfat", "body fat", "fat", "жир", "процент жира" -> BODY_FAT
                else -> entries.firstOrNull { it.key == normalized }
            }
        }
    }
}

enum class AnalyticsPeriod(
    val days: Int,
    val label: String,
    @param:StringRes val labelRes: Int,
    @param:StringRes val shortLabelRes: Int,
) {
    DAYS_30(30, "30 дней", R.string.period_30_days, R.string.period_30_short),
    DAYS_90(90, "90 дней", R.string.period_90_days, R.string.period_90_short),
    DAYS_180(180, "180 дней", R.string.period_180_days, R.string.period_180_short),
    ALL(0, "Всё время", R.string.period_all_time, R.string.period_all_short);
}

enum class CalendarWorkoutStatus {
    PLANNED,
    COMPLETED,
    MISSED,
}

enum class NotificationCategory(
    val id: Int,
    val label: String,
    @param:StringRes val labelRes: Int,
) {
    UPCOMING_WORKOUT(2001, "Предстоящая тренировка", R.string.notif_cat_upcoming),
    MISSED_WORKOUT(2002, "Пропущенная тренировка", R.string.notif_cat_missed),
    WEIGHT_REMINDER(2003, "Взвешивание", R.string.notif_cat_weight),
    REST_FINISHED(2004, "Таймер отдыха", R.string.notif_cat_rest),
    GENERAL(2099, "Тестовое уведомление", R.string.notif_cat_general),
}
