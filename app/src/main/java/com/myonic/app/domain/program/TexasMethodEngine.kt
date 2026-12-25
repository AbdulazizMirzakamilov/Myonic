package com.myonic.app.domain.program

import com.myonic.app.core.i18n.LocaleHelper
import com.myonic.app.domain.calculator.OneRepMaxCalculator
import kotlinx.serialization.Serializable
import java.time.DayOfWeek
import kotlin.math.max

enum class TexasCyclePhase(
    private val labelRu: String,
    private val descriptionRu: String,
    private val labelEn: String,
    private val descriptionEn: String,
) {
    ADAPTATION(
        "Адаптация",
        "Вход в цикл: плавный набор объёма и техники",
        "Adaptation",
        "Cycle entry: gradual volume buildup and technique focus",
    ),
    BASELINE_5PM(
        "Выход на 5ПМ",
        "Контрольная неделя: рабочий подход равен исходному 5ПМ",
        "Baseline 5RM",
        "Checkpoint week: top set matches your starting 5RM",
    ),
    PR_BREAKTHROUGH(
        "Прорыв PR",
        "Каждую неделю +2,5 кг к новому рекорду на 5 повторов",
        "PR Breakthrough",
        "Add 2.5 kg each week toward a new 5-rep PR",
    ),
    PEAKING_1(
        "Пикирование I",
        "Переход на тройки для реализации силы",
        "Peaking I",
        "Shift to triples to realize built strength",
    ),
    PEAKING_2(
        "Пикирование II",
        "Двойки и синглы, снижение объёма подсобки",
        "Peaking II",
        "Doubles and singles with reduced accessory volume",
    ),
    PEAKING_3(
        "Пикирование III",
        "Тестирование разового максимума (1ПМ)",
        "Peaking III",
        "One-rep max (1RM) testing week",
    );

    val label: String
        get() = if (LocaleHelper.isRussian()) labelRu else labelEn

    val description: String
        get() = if (LocaleHelper.isRussian()) descriptionRu else descriptionEn
}

enum class TexasDayType(
    val order: Int,
    private val titleRu: String,
    private val titleEn: String,
    val defaultDayOfWeek: DayOfWeek,
) {
    VOLUME(1, "День 1 • Объём", "Day 1 • Volume", DayOfWeek.MONDAY),
    RECOVERY(2, "День 2 • Восстановление", "Day 2 • Recovery", DayOfWeek.WEDNESDAY),
    INTENSITY(3, "День 3 • Интенсивность", "Day 3 • Intensity", DayOfWeek.FRIDAY);

    val title: String
        get() = if (LocaleHelper.isRussian()) titleRu else titleEn
}

@Serializable
data class TexasMethodOptions(
    val squat5Pm: Double = 120.0,
    val bench5Pm: Double = 90.0,
    val deadlift5Pm: Double = 140.0,
    val includePeakingBlock: Boolean = false,
    val peakSquat5PmOverride: Double? = null,
    val peakBench5PmOverride: Double? = null,
    val peakDeadlift5PmOverride: Double? = null,
    val auxPull: String = "Румынская тяга",
    val auxArms: String = "Растянутый суперсет: бицепс+трицепс",
    val auxBack: String = "Тяга верхнего блока узким/широким хватом",
    val auxVertPress: String = "Жим гантелей сидя",
    val auxCore: String = "Молитва в блоке",
    val day1OfWeek: Int = DayOfWeek.MONDAY.value,
    val day2OfWeek: Int = DayOfWeek.WEDNESDAY.value,
    val day3OfWeek: Int = DayOfWeek.FRIDAY.value,
) {
    val totalWeeks: Int get() = if (includePeakingBlock) 15 else 12

    fun dayOfWeekFor(dayType: TexasDayType): DayOfWeek {
        val raw = when (dayType) {
            TexasDayType.VOLUME -> day1OfWeek
            TexasDayType.RECOVERY -> day2OfWeek
            TexasDayType.INTENSITY -> day3OfWeek
        }
        return DayOfWeek.of(raw.coerceIn(1, 7))
    }

    fun withDayOfWeek(dayType: TexasDayType, day: DayOfWeek): TexasMethodOptions = when (dayType) {
        TexasDayType.VOLUME -> copy(day1OfWeek = day.value)
        TexasDayType.RECOVERY -> copy(day2OfWeek = day.value)
        TexasDayType.INTENSITY -> copy(day3OfWeek = day.value)
    }
}

data class TexasExercisePlan(
    val exerciseName: String,
    val sets: Int,
    val reps: Int,
    val repsMax: Int? = null,
    val weightKg: Double? = null,
    val rpe: Double? = null,
    val rpeMax: Double? = null,
    val restSeconds: Int? = null,
    val notes: String = "",
)

data class TexasDayPlan(
    val dayType: TexasDayType,
    val exercises: List<TexasExercisePlan>,
)

data class TexasWeekPlan(
    val weekIndex: Int,
    val phase: TexasCyclePhase,
    val days: List<TexasDayPlan>,
)

object TexasMethodEngine {
    const val MIN_5PM = 20.0
    const val MAX_5PM = 500.0
    const val STEP_KG = 2.5

    val auxPullChoices = listOf(
        "Румынская тяга",
        "Становая тяга с плинтов (ниже колена)",
        "Тяга трэп-грифа",
        "Становая тяга рывковым хватом на прямых ногах",
        "Обратная гиперэкстензия",
        "Glute Ham Raise (GHR)",
    )
    val auxBackChoices = listOf(
        "Тяга верхнего блока узким/широким хватом",
        "Подтягивания",
        "Вертикальная тяга в хамере",
        "Тяга пендли",
        "Тяга в наклоне",
        "Горизонтальная тяга блока узким/широким хватом",
    )
    val auxVertPressChoices = listOf(
        "Жим гантелей сидя",
        "Жим штанги стоя",
        "Армейский жим гирь",
        "Отжимания в стойке на руках",
        "Z-жим",
    )
    val auxCoreChoices = listOf(
        "Молитва в блоке",
        "Копенгагенская планка",
        "Скручивания лежа на полу",
        "Подъем ног в висе",
        "Скручивания на фитболе",
    )

    private val plateauRulesRu = listOf(
        "День интенсивности (застой в 1×5)" to
            "1×5 → 2×3 (+2,5 кг/нед) → 3×2 → 5×1 → сброс на 10–15 кг и возврат к 1×5. " +
            "Правило 6 повторений: сделал 4 → добей 2 (переход на 3×2); сделал 3 → добей 3 (переход на 2×3).",
        "День объёма (застой в 5×5)" to
            "Переход на 8×3 с еженедельной прогрессией. Через 3–5 недель возврат к 5×5 " +
            "с последнего успешного веса (не с рекордов из 8×3!).",
        "Безопасность в День 3" to
            "Работа до отказа запрещена. Интенсивность строго ≤ RPE 9.0 (минимум 1 чистый повтор в запасе).",
    )

    private val plateauRulesEn = listOf(
        "Intensity day (plateau on 1×5)" to
            "1×5 → 2×3 (+2.5 kg/week) → 3×2 → 5×1 → drop 10–15 kg and return to 1×5. " +
            "Rule of 6 reps: hit 4 → finish 2 more (move to 3×2); hit 3 → finish 3 more (move to 2×3).",
        "Volume day (plateau on 5×5)" to
            "Switch to 8×3 with weekly progression. After 3–5 weeks, return to 5×5 " +
            "at your last successful 5×5 weight (not your 8×3 PRs!).",
        "Day 3 safety" to
            "Training to failure is prohibited. Keep intensity strictly ≤ RPE 9.0 (at least 1 clean rep in reserve).",
    )

    val plateauRules: List<Pair<String, String>>
        get() = if (LocaleHelper.isRussian()) plateauRulesRu else plateauRulesEn

    fun roundWeight(weightKg: Double, stepKg: Double = STEP_KG): Double {
        if (!weightKg.isFinite() || weightKg <= 0.0) return stepKg
        return max(stepKg, OneRepMaxCalculator.roundToPlateStep(weightKg, stepKg))
    }

    fun validate(options: TexasMethodOptions): String? {
        val ru = LocaleHelper.isRussian()
        fun check(value: Double, nameRu: String, nameEn: String): String? =
            if (!value.isFinite() || value !in MIN_5PM..MAX_5PM) {
                if (ru) "$nameRu: укажите значение от 20 до 500 кг"
                else "$nameEn: enter a value from 20 to 500 kg"
            } else {
                null
            }

        check(options.squat5Pm, "Присед 5ПМ", "Squat 5RM")?.let { return it }
        check(options.bench5Pm, "Жим лёжа 5ПМ", "Bench press 5RM")?.let { return it }
        check(options.deadlift5Pm, "Становая тяга 5ПМ", "Deadlift 5RM")?.let { return it }
        options.peakSquat5PmOverride?.let { check(it, "Пик присед 5ПМ", "Peak squat 5RM")?.let { e -> return e } }
        options.peakBench5PmOverride?.let { check(it, "Пик жим 5ПМ", "Peak bench 5RM")?.let { e -> return e } }
        options.peakDeadlift5PmOverride?.let { check(it, "Пик становая 5ПМ", "Peak deadlift 5RM")?.let { e -> return e } }
        return null
    }

    fun generateCycle(options: TexasMethodOptions): List<TexasWeekPlan> =
        (1..options.totalWeeks).map { week -> generateWeek(options, week) }

    fun generateWeek(options: TexasMethodOptions, rawWeekIndex: Int): TexasWeekPlan {
        val week = rawWeekIndex.coerceIn(1, options.totalWeeks)
        return when {
            week <= 12 -> generateMainWeek(options, week)
            week == 13 -> generatePeaking1(options)
            week == 14 -> generatePeaking2(options)
            else -> generatePeaking3(options)
        }
    }

    private fun generateMainWeek(options: TexasMethodOptions, week: Int): TexasWeekPlan {
        val phase = when {
            week <= 4 -> TexasCyclePhase.ADAPTATION
            week == 5 -> TexasCyclePhase.BASELINE_5PM
            else -> TexasCyclePhase.PR_BREAKTHROUGH
        }
        val offset = -10.0 + (week - 1) * STEP_KG
        val sqD3 = roundWeight(options.squat5Pm + offset)
        val bpD3 = roundWeight(options.bench5Pm + offset)
        val dlD3 = roundWeight(options.deadlift5Pm + offset)

        val sqD1 = roundWeight(sqD3 * 0.90)
        val bpD1 = roundWeight(bpD3 * 0.90)
        val sqD2 = roundWeight(sqD1 * 0.80)
        val bpD2 = roundWeight(bpD1 * 0.80)

        val day1 = TexasDayPlan(
            dayType = TexasDayType.VOLUME,
            exercises = buildList {
                add(TexasExercisePlan("Приседания со штангой", 5, 5, weightKg = sqD1, restSeconds = 240))
                add(TexasExercisePlan("Жим лёжа", 5, 5, weightKg = bpD1, restSeconds = 240))
                if (options.auxPull.isNotBlank()) {
                    add(TexasExercisePlan(options.auxPull, 2, 5, rpe = 8.0, restSeconds = 180))
                }
                if (options.auxArms.isNotBlank()) {
                    add(TexasExercisePlan(options.auxArms, 5, 8, repsMax = 12, rpe = 8.0, rpeMax = 9.0, restSeconds = 90))
                }
                if (options.auxCore.isNotBlank()) {
                    add(TexasExercisePlan(options.auxCore, 3, 5, repsMax = 8, rpe = 9.0, restSeconds = 90))
                }
            },
        )

        val day2 = TexasDayPlan(
            dayType = TexasDayType.RECOVERY,
            exercises = buildList {
                add(TexasExercisePlan("Приседания со штангой", 2, 5, weightKg = sqD2, restSeconds = 180))
                add(TexasExercisePlan("Жим лёжа", 3, 5, weightKg = bpD2, restSeconds = 180))
                if (options.auxBack.isNotBlank()) {
                    add(TexasExercisePlan(options.auxBack, 3, 8, repsMax = 12, rpe = 8.0, rpeMax = 9.0, restSeconds = 120))
                }
                if (options.auxVertPress.isNotBlank()) {
                    add(TexasExercisePlan(options.auxVertPress, 2, 5, repsMax = 8, rpe = 8.0, restSeconds = 120))
                }
            },
        )

        val day3 = TexasDayPlan(
            dayType = TexasDayType.INTENSITY,
            exercises = buildList {
                add(TexasExercisePlan("Приседания со штангой", 1, 5, weightKg = sqD3, rpe = 9.0, restSeconds = 300, notes = "≤ RPE 9"))
                add(TexasExercisePlan("Жим лёжа", 1, 5, weightKg = bpD3, rpe = 9.0, restSeconds = 300, notes = "≤ RPE 9"))
                add(TexasExercisePlan("Становая тяга", 1, 5, weightKg = dlD3, rpe = 9.0, restSeconds = 300, notes = "≤ RPE 9"))
                if (options.auxCore.isNotBlank()) {
                    add(TexasExercisePlan(options.auxCore, 3, 9, repsMax = 12, rpe = 9.0, restSeconds = 90))
                }
            },
        )

        return TexasWeekPlan(week, phase, listOf(day1, day2, day3))
    }

    private fun peakBases(options: TexasMethodOptions): Triple<Double, Double, Double> = Triple(
        options.peakSquat5PmOverride ?: (options.squat5Pm + 17.5),
        options.peakBench5PmOverride ?: (options.bench5Pm + 17.5),
        options.peakDeadlift5PmOverride ?: (options.deadlift5Pm + 17.5),
    )

    private fun generatePeaking1(options: TexasMethodOptions): TexasWeekPlan {
        val (sqBase, bpBase, dlBase) = peakBases(options)
        val sqD3 = roundWeight(sqBase + 2.5)
        val bpD3 = roundWeight(bpBase + 2.5)
        val dlD3 = roundWeight(dlBase + 2.5)
        val sqD1 = roundWeight(sqD3 * 0.90)
        val bpD1 = roundWeight(bpD3 * 0.90)
        val sqD2 = roundWeight(sqD1 * 0.80)
        val bpD2 = roundWeight(bpD1 * 0.80)

        return TexasWeekPlan(
            weekIndex = 13,
            phase = TexasCyclePhase.PEAKING_1,
            days = listOf(
                TexasDayPlan(
                    TexasDayType.VOLUME,
                    buildList {
                        add(TexasExercisePlan("Приседания со штангой", 3, 3, weightKg = sqD1, restSeconds = 240))
                        add(TexasExercisePlan("Жим лёжа", 3, 3, weightKg = bpD1, restSeconds = 240))
                        if (options.auxPull.isNotBlank()) {
                            add(TexasExercisePlan(options.auxPull, 2, 3, rpe = 8.0, restSeconds = 180))
                        }
                        if (options.auxArms.isNotBlank()) {
                            add(TexasExercisePlan(options.auxArms, 5, 5, repsMax = 8, rpe = 8.0, rpeMax = 9.0, restSeconds = 90))
                        }
                        if (options.auxCore.isNotBlank()) {
                            add(TexasExercisePlan(options.auxCore, 3, 5, repsMax = 8, rpe = 9.0, restSeconds = 90))
                        }
                    },
                ),
                TexasDayPlan(
                    TexasDayType.RECOVERY,
                    buildList {
                        add(TexasExercisePlan("Приседания со штангой", 2, 5, weightKg = sqD2, restSeconds = 180))
                        add(TexasExercisePlan("Жим лёжа", 2, 5, weightKg = bpD2, restSeconds = 180))
                        if (options.auxBack.isNotBlank()) {
                            add(TexasExercisePlan(options.auxBack, 3, 5, repsMax = 8, rpe = 8.0, rpeMax = 9.0, restSeconds = 120))
                        }
                        if (options.auxVertPress.isNotBlank()) {
                            add(TexasExercisePlan(options.auxVertPress, 2, 5, repsMax = 8, rpe = 8.0, restSeconds = 120))
                        }
                    },
                ),
                TexasDayPlan(
                    TexasDayType.INTENSITY,
                    buildList {
                        add(TexasExercisePlan("Приседания со штангой", 2, 3, weightKg = sqD3, rpe = 9.0, restSeconds = 300, notes = "≤ RPE 9"))
                        add(TexasExercisePlan("Жим лёжа", 2, 3, weightKg = bpD3, rpe = 9.0, restSeconds = 300, notes = "≤ RPE 9"))
                        add(TexasExercisePlan("Становая тяга", 2, 3, weightKg = dlD3, rpe = 9.0, restSeconds = 300, notes = "≤ RPE 9"))
                        if (options.auxCore.isNotBlank()) {
                            add(TexasExercisePlan(options.auxCore, 3, 9, repsMax = 12, rpe = 9.0, restSeconds = 90))
                        }
                    },
                ),
            ),
        )
    }

    private fun generatePeaking2(options: TexasMethodOptions): TexasWeekPlan {
        val (sqBase, bpBase, dlBase) = peakBases(options)
        val sqD3 = roundWeight(sqBase + 5.0)
        val bpD3 = roundWeight(bpBase + 5.0)
        val dlD3 = roundWeight(dlBase + 5.0)
        val sqD1 = roundWeight(sqD3 * 0.90)
        val bpD1 = roundWeight(bpD3 * 0.90)
        val sqD2 = roundWeight(sqD1 * 0.80)
        val bpD2 = roundWeight(bpD1 * 0.80)

        return TexasWeekPlan(
            weekIndex = 14,
            phase = TexasCyclePhase.PEAKING_2,
            days = listOf(
                TexasDayPlan(
                    TexasDayType.VOLUME,
                    buildList {
                        add(TexasExercisePlan("Приседания со штангой", 3, 2, weightKg = sqD1, restSeconds = 240))
                        add(TexasExercisePlan("Жим лёжа", 3, 2, weightKg = bpD1, restSeconds = 240))
                        if (options.auxPull.isNotBlank()) add(TexasExercisePlan(options.auxPull, 2, 2, rpe = 7.0, restSeconds = 180))
                    },
                ),
                TexasDayPlan(
                    TexasDayType.RECOVERY,
                    listOf(
                        TexasExercisePlan("Приседания со штангой", 2, 5, weightKg = sqD2, restSeconds = 180),
                        TexasExercisePlan("Жим лёжа", 3, 5, weightKg = bpD2, restSeconds = 180),
                    ),
                ),
                TexasDayPlan(
                    TexasDayType.INTENSITY,
                    listOf(
                        TexasExercisePlan("Приседания со штангой", 3, 1, weightKg = sqD3, rpe = 9.0, restSeconds = 300),
                        TexasExercisePlan("Жим лёжа", 3, 1, weightKg = bpD3, rpe = 9.0, restSeconds = 300),
                        TexasExercisePlan("Становая тяга", 3, 1, weightKg = dlD3, rpe = 9.0, restSeconds = 300),
                    ),
                ),
            ),
        )
    }

    private fun generatePeaking3(options: TexasMethodOptions): TexasWeekPlan {
        val (sqBase, bpBase, dlBase) = peakBases(options)
        val sqD1 = roundWeight(sqBase + 7.5)
        val bpD1 = roundWeight(bpBase + 7.5)
        val dlD1 = roundWeight(dlBase + 7.5)

        return TexasWeekPlan(
            weekIndex = 15,
            phase = TexasCyclePhase.PEAKING_3,
            days = listOf(
                TexasDayPlan(
                    TexasDayType.VOLUME,
                    listOf(
                        TexasExercisePlan("Приседания со штангой", 2, 1, weightKg = sqD1, restSeconds = 240),
                        TexasExercisePlan("Жим лёжа", 2, 1, weightKg = bpD1, restSeconds = 240),
                        TexasExercisePlan("Становая тяга", 2, 1, weightKg = dlD1, restSeconds = 240),
                    ),
                ),
                TexasDayPlan(
                    TexasDayType.RECOVERY,
                    listOf(
                        TexasExercisePlan("Приседания со штангой", 2, 1, weightKg = roundWeight(sqD1 * 0.80), restSeconds = 180),
                        TexasExercisePlan("Жим лёжа", 2, 1, weightKg = roundWeight(bpD1 * 0.80), restSeconds = 180),
                        TexasExercisePlan("Становая тяга", 2, 1, weightKg = roundWeight(dlD1 * 0.80), restSeconds = 180),
                    ),
                ),
                TexasDayPlan(
                    TexasDayType.INTENSITY,
                    run {
                        val testNote = if (LocaleHelper.isRussian()) {
                            "Тест 1ПМ (1–3 попытки на максимум)"
                        } else {
                            "1RM test (1–3 max attempts)"
                        }
                        listOf(
                            TexasExercisePlan("Приседания со штангой", 3, 1, weightKg = null, rpe = 10.0, restSeconds = 360, notes = testNote),
                            TexasExercisePlan("Жим лёжа", 3, 1, weightKg = null, rpe = 10.0, restSeconds = 360, notes = testNote),
                            TexasExercisePlan("Становая тяга", 3, 1, weightKg = null, rpe = 10.0, restSeconds = 360, notes = testNote),
                        )
                    },
                ),
            ),
        )
    }
}
