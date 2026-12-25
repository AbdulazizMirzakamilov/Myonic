package com.myonic.app.domain.model

enum class ExerciseType(val dbValue: Int, val label: String) {
    COMPOUND(0, "Базовое"),
    ISOLATION(1, "Изолирующее");

    companion object {
        fun fromDb(value: Int): ExerciseType = entries.firstOrNull { it.dbValue == value } ?: COMPOUND
    }
}

enum class MuscleGroup(val dbValue: Int, val label: String) {
    NONE(0, "Другое"),
    CHEST(1, "Грудь"),
    BACK(2, "Спина"),
    SHOULDERS(3, "Плечи"),
    BICEPS(4, "Бицепс"),
    TRICEPS(5, "Трицепс"),
    FOREARMS(6, "Предплечья"),
    QUADRICEPS(7, "Квадрицепс"),
    HAMSTRINGS(8, "Бицепс бедра"),
    GLUTES(9, "Ягодицы"),
    CALVES(10, "Икры"),
    ABS(11, "Пресс");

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

enum class RecordType(val dbValue: Int, val label: String, val shortLabel: String) {
    ONE_REP_MAX(0, "Расчётный 1ПМ", "1ПМ"),
    FIVE_REP_MAX(1, "5ПМ", "5ПМ"),
    MAX_WEIGHT(2, "Макс. вес", "Вес");

    companion object {
        fun fromDb(value: Int): RecordType = entries.firstOrNull { it.dbValue == value } ?: MAX_WEIGHT
    }
}

enum class GoalType(val dbValue: Int, val label: String) {
    EXERCISE_WEIGHT(0, "Вес в упражнении"),
    BODY_WEIGHT(1, "Вес тела"),
    BODY_MEASUREMENT(2, "Замер тела"),
    WORKOUTS_FREQUENCY(3, "Тренировок в месяц");

    companion object {
        fun fromDb(value: Int): GoalType = entries.firstOrNull { it.dbValue == value } ?: EXERCISE_WEIGHT
    }
}

enum class GoalStatus(val dbValue: Int, val label: String) {
    ACTIVE(0, "Активная"),
    ACHIEVED(1, "Достигнута"),
    ARCHIVED(2, "В архиве");

    companion object {
        fun fromDb(value: Int): GoalStatus = entries.firstOrNull { it.dbValue == value } ?: ACTIVE
    }
}

enum class BodyPartMetric(
    val key: String,
    val label: String,
    val unit: String,
    val decreasingByDefault: Boolean = false,
) {
    BICEPS("biceps", "Бицепс", "см"),
    CHEST("chest", "Грудь", "см"),
    WAIST("waist", "Талия", "см", decreasingByDefault = true),
    HIPS("hips", "Бёдра", "см"),
    THIGH("thigh", "Бедро", "см"),
    NECK("neck", "Шея", "см"),
    CALF("calf", "Икры", "см"),
    BODY_FAT("body_fat", "Процент жира", "%", decreasingByDefault = true);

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
                "calf", "икры", "голень" -> CALF
                "body_fat", "bodyfat", "жир", "процент жира" -> BODY_FAT
                else -> entries.firstOrNull { it.key == normalized }
            }
        }
    }
}

enum class AnalyticsPeriod(val days: Int, val label: String) {
    DAYS_30(30, "30 дней"),
    DAYS_90(90, "90 дней"),
    DAYS_180(180, "180 дней"),
    ALL(0, "Всё время");
}

enum class CalendarWorkoutStatus {
    PLANNED,
    COMPLETED,
    MISSED,
}

enum class NotificationCategory(val id: Int, val label: String) {
    UPCOMING_WORKOUT(2001, "Предстоящая тренировка"),
    MISSED_WORKOUT(2002, "Пропущенная тренировка"),
    WEIGHT_REMINDER(2003, "Взвешивание"),
    REST_FINISHED(2004, "Таймер отдыха"),
    GENERAL(2099, "Тестовое уведомление"),
}
