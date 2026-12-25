package com.myonic.app.core.i18n

import android.content.Context
import androidx.annotation.StringRes
import com.myonic.app.R
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AppStrings @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    fun localizedContext(): Context = LocaleHelper.localizedContext(context)

    fun locale(): Locale = LocaleHelper.currentLocale(context)

    fun isRussian(): Boolean = LocaleHelper.isRussian(locale())

    fun get(@StringRes id: Int): String = localizedContext().getString(id)

    fun get(@StringRes id: Int, vararg args: Any): String = localizedContext().getString(id, *args)

    fun exerciseName(canonicalName: String): String =
        ExerciseLocalization.displayName(localizedContext(), canonicalName)
}

/**
 * Maps canonical Russian seed/Texas exercise names stored in Room to localized display names
 * without mutating database keys or breaking backups / shared programs.
 */
object ExerciseLocalization {
    private val seedMap: Map<String, Int> = mapOf(
        // Chest
        "Жим лёжа" to R.string.ex_bench_press,
        "Жим штанги лёжа" to R.string.ex_bench_press,
        "Жим лёжа на наклонной скамье" to R.string.ex_incline_bench_press,
        "Жим гантелей лёжа" to R.string.ex_dumbbell_bench_press,
        "Отжимания на брусьях" to R.string.ex_dips,
        "Разведение гантелей лёжа" to R.string.ex_dumbbell_fly,
        "Сведение рук в кроссовере" to R.string.ex_cable_crossover,
        // Back
        "Становая тяга" to R.string.ex_deadlift,
        "Подтягивания" to R.string.ex_pullups,
        "Тяга штанги в наклоне" to R.string.ex_barbell_row,
        "Тяга верхнего блока" to R.string.ex_lat_pulldown,
        "Тяга нижнего блока" to R.string.ex_seated_cable_row,
        "Тяга гантели одной рукой" to R.string.ex_one_arm_dumbbell_row,
        "Тяга горизонтального блока" to R.string.ex_seated_cable_row,
        "Тяга к поясу в наклоне" to R.string.ex_barbell_row,
        // Shoulders
        "Жим штанги стоя" to R.string.ex_overhead_press,
        "Армейский жим стоя" to R.string.ex_overhead_press,
        "Жим гантелей сидя" to R.string.ex_seated_dumbbell_press,
        "Махи гантелей в стороны" to R.string.ex_lateral_raises,
        "Разведение гантелей в наклоне" to R.string.ex_rear_delt_fly,
        // Biceps / Triceps / Arms
        "Подъём штанги на бицепс" to R.string.ex_barbell_curl,
        "Молотковые сгибания" to R.string.ex_hammer_curl,
        "Разгибание рук на блоке" to R.string.ex_triceps_pushdown,
        "Французский жим" to R.string.ex_skullcrushers,
        "Суперсет: бицепс + трицепс" to R.string.ex_superset_arms,
        // Legs
        "Приседания со штангой" to R.string.ex_barbell_squat,
        "Фронтальные приседания" to R.string.ex_front_squat,
        "Жим ногами" to R.string.ex_leg_press,
        "Выпады с гантелями" to R.string.ex_dumbbell_lunges,
        "Разгибание ног в тренажёре" to R.string.ex_leg_extension,
        "Румынская тяга" to R.string.ex_romanian_deadlift,
        "Сгибание ног лёжа" to R.string.ex_leg_curl,
        "Подъём на носки стоя" to R.string.ex_standing_calf_raise,
        "Классическая становая тяга" to R.string.ex_deadlift,
        // Core / Pull aux
        "Силовое взятие на грудь" to R.string.ex_power_clean,
        "Гиперэкстензия" to R.string.ex_hyperextension,
        "Шраги со штангой" to R.string.ex_barbell_shrug,
        "Подтягивания широким хватом" to R.string.ex_wide_grip_pullups,
        "Планка" to R.string.ex_plank,
        "Скручивания на блоке" to R.string.ex_cable_crunch,
        "Подъём ног в висе" to R.string.ex_hanging_leg_raise,
        "Подъем ног в висе" to R.string.ex_hanging_leg_raise,
        "Колесо для пресса" to R.string.ex_ab_wheel,
        // Texas Method aux choices
        "Становая тяга с плинтов (ниже колена)" to R.string.ex_rack_pull_below_knee,
        "Тяга трэп-грифа" to R.string.ex_trap_bar_deadlift,
        "Становая тяга рывковым хватом на прямых ногах" to R.string.ex_snatch_grip_sldl,
        "Обратная гиперэкстензия" to R.string.ex_reverse_hyper,
        "Glute Ham Raise (GHR)" to R.string.ex_ghr,
        "Тяга верхнего блока узким/широким хватом" to R.string.ex_lat_pulldown_wide_close,
        "Вертикальная тяга в хамере" to R.string.ex_hammer_vertical_pull,
        "Тяга пендли" to R.string.ex_pendlay_row,
        "Тяга в наклоне" to R.string.ex_bent_over_row_generic,
        "Горизонтальная тяга блока узким/широким хватом" to R.string.ex_seated_cable_row_wide_close,
        "Армейский жим гирь" to R.string.ex_kettlebell_press,
        "Отжимания в стойке на руках" to R.string.ex_handstand_pushup,
        "Z-жим" to R.string.ex_z_press,
        "Растянутый суперсет: бицепс+трицепс" to R.string.ex_stretched_superset_arms,
        "Молитва в блоке" to R.string.ex_cable_prayer_crunch,
        "Копенгагенская планка" to R.string.ex_copenhagen_plank,
        "Скручивания лежа на полу" to R.string.ex_floor_crunch,
        "Скручивания на фитболе" to R.string.ex_swiss_ball_crunch,
    )

    @StringRes
    fun resIdOrNull(canonicalName: String): Int? = seedMap[canonicalName.trim()]

    fun displayName(context: Context, canonicalName: String): String {
        val trimmed = canonicalName.trim()
        val resId = seedMap[trimmed] ?: return canonicalName
        return LocaleHelper.localizedContext(context).getString(resId)
    }

    fun allCanonicalMappings(): Map<String, Int> = seedMap
}
