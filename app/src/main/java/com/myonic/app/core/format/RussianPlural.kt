package com.myonic.app.core.format

import java.util.Locale
import kotlin.math.abs

object RussianPlural {
    private fun isRu(locale: Locale): Boolean = locale.language.equals("ru", ignoreCase = true)

    fun format(count: Int, one: String, few: String, many: String): String {
        val absCount = abs(count)
        val mod100 = absCount % 100
        val mod10 = absCount % 10
        val word = when {
            mod100 in 11..19 -> many
            mod10 == 1 -> one
            mod10 in 2..4 -> few
            else -> many
        }
        return "$count $word"
    }

    private fun formatLocalized(
        count: Int,
        ruOne: String,
        ruFew: String,
        ruMany: String,
        enOne: String,
        enOther: String,
        locale: Locale = Locale.getDefault(),
    ): String {
        return if (isRu(locale)) {
            format(count, ruOne, ruFew, ruMany)
        } else {
            "$count ${if (abs(count) == 1) enOne else enOther}"
        }
    }

    fun workouts(count: Int, locale: Locale = Locale.getDefault()) =
        formatLocalized(count, "тренировка", "тренировки", "тренировок", "workout", "workouts", locale)

    fun exercises(count: Int, locale: Locale = Locale.getDefault()) =
        formatLocalized(count, "упражнение", "упражнения", "упражнений", "exercise", "exercises", locale)

    fun sets(count: Int, locale: Locale = Locale.getDefault()) =
        formatLocalized(count, "подход", "подхода", "подходов", "set", "sets", locale)

    fun reps(count: Int, locale: Locale = Locale.getDefault()) =
        formatLocalized(count, "повтор", "повтора", "повторов", "rep", "reps", locale)

    fun days(count: Int, locale: Locale = Locale.getDefault()) =
        formatLocalized(count, "день", "дня", "дней", "day", "days", locale)

    fun weeks(count: Int, locale: Locale = Locale.getDefault()) =
        formatLocalized(count, "неделя", "недели", "недель", "week", "weeks", locale)

    fun records(count: Int, locale: Locale = Locale.getDefault()) =
        formatLocalized(count, "рекорд", "рекорда", "рекордов", "record", "records", locale)

    fun goals(count: Int, locale: Locale = Locale.getDefault()) =
        formatLocalized(count, "цель", "цели", "целей", "goal", "goals", locale)

    fun measurements(count: Int, locale: Locale = Locale.getDefault()) =
        formatLocalized(count, "замер", "замера", "замеров", "entry", "entries", locale)
}

object Formatters {
    private val ruLocale = Locale.forLanguageTag("ru-RU")

    private fun isRu(locale: Locale): Boolean = locale.language.equals("ru", ignoreCase = true)

    fun weight(kg: Double, locale: Locale = Locale.getDefault()): String {
        val unit = if (isRu(locale)) "кг" else "kg"
        return "${numberCompact(kg, locale)} $unit"
    }

    fun numberCompact(value: Double, locale: Locale = Locale.getDefault()): String {
        return if (abs(value - value.toLong()) < 0.001) {
            value.toLong().toString()
        } else {
            if (isRu(locale)) {
                String.format(ruLocale, "%.1f", value).replace('.', ',')
            } else {
                String.format(Locale.US, "%.1f", value)
            }
        }
    }

    fun signedWeightDelta(deltaKg: Double, locale: Locale = Locale.getDefault()): String {
        val sign = when {
            deltaKg > 0.001 -> "+"
            deltaKg < -0.001 -> "−"
            else -> ""
        }
        return "$sign${weight(abs(deltaKg), locale)}"
    }

    fun volume(volumeKg: Double, locale: Locale = Locale.getDefault()): String {
        val ru = isRu(locale)
        return if (volumeKg >= 1000.0) {
            val tons = volumeKg / 1000.0
            if (ru) {
                String.format(ruLocale, "%.1f т", tons).replace('.', ',')
            } else {
                String.format(Locale.US, "%.1f t", tons)
            }
        } else {
            "${volumeKg.toLong()} ${if (ru) "кг" else "kg"}"
        }
    }

    fun rpe(rpe: Double, locale: Locale = Locale.getDefault()): String = numberCompact(rpe, locale)

    fun durationElapsed(totalSeconds: Long): String {
        val safe = totalSeconds.coerceAtLeast(0L)
        val hours = safe / 3600L
        val minutes = (safe % 3600L) / 60L
        val seconds = safe % 60L
        return if (hours > 0) {
            String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.US, "%02d:%02d", minutes, seconds)
        }
    }

    fun durationHuman(minutes: Long, locale: Locale = Locale.getDefault()): String {
        val safe = minutes.coerceAtLeast(0L)
        val h = safe / 60L
        val m = safe % 60L
        val ru = isRu(locale)
        val hUnit = if (ru) "ч" else "h"
        val mUnit = if (ru) "мин" else "min"
        return when {
            h > 0 && m > 0 -> "$h $hUnit $m $mUnit"
            h > 0 -> "$h $hUnit"
            else -> "$m $mUnit"
        }
    }

    fun restSeconds(seconds: Int, locale: Locale = Locale.getDefault()): String {
        val safe = seconds.coerceAtLeast(0)
        val m = safe / 60
        val s = safe % 60
        val ru = isRu(locale)
        return when {
            m > 0 && s == 0 -> "$m ${if (ru) "мин" else "min"}"
            m > 0 -> "$m:${s.toString().padStart(2, '0')}"
            else -> "$s ${if (ru) "с" else "s"}"
        }
    }

    fun timeOfDay(minutesOfDay: Int): String {
        val safe = minutesOfDay.coerceIn(0, 23 * 60 + 59)
        val h = safe / 60
        val m = safe % 60
        return String.format(Locale.US, "%02d:%02d", h, m)
    }

    fun parseDecimal(input: String): Double? {
        val normalized = input.trim().replace(',', '.').replace(" ", "")
        if (normalized.isEmpty()) return null
        val value = normalized.toDoubleOrNull() ?: return null
        return if (value.isFinite()) value else null
    }
}
