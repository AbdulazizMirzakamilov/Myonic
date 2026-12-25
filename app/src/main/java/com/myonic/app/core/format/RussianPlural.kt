package com.myonic.app.core.format

import java.util.Locale
import kotlin.math.abs

object RussianPlural {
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

    fun workouts(count: Int) = format(count, "тренировка", "тренировки", "тренировок")
    fun exercises(count: Int) = format(count, "упражнение", "упражнения", "упражнений")
    fun sets(count: Int) = format(count, "подход", "подхода", "подходов")
    fun reps(count: Int) = format(count, "повтор", "повтора", "повторов")
    fun days(count: Int) = format(count, "день", "дня", "дней")
    fun weeks(count: Int) = format(count, "неделя", "недели", "недель")
    fun records(count: Int) = format(count, "рекорд", "рекорда", "рекордов")
    fun goals(count: Int) = format(count, "цель", "цели", "целей")
    fun measurements(count: Int) = format(count, "замер", "замера", "замеров")
}

object Formatters {
    private val ruLocale = Locale.forLanguageTag("ru-RU")

    fun weight(kg: Double): String {
        val rounded = if (abs(kg - kg.toLong()) < 0.001) {
            kg.toLong().toString()
        } else {
            String.format(ruLocale, "%.1f", kg).replace('.', ',')
        }
        return "$rounded кг"
    }

    fun numberCompact(value: Double): String {
        return if (abs(value - value.toLong()) < 0.001) {
            value.toLong().toString()
        } else {
            String.format(ruLocale, "%.1f", value).replace('.', ',')
        }
    }

    fun signedWeightDelta(deltaKg: Double): String {
        val sign = when {
            deltaKg > 0.001 -> "+"
            deltaKg < -0.001 -> "−"
            else -> ""
        }
        return "$sign${weight(abs(deltaKg))}"
    }

    fun volume(volumeKg: Double): String {
        return if (volumeKg >= 1000.0) {
            val tons = volumeKg / 1000.0
            String.format(ruLocale, "%.1f т", tons).replace('.', ',')
        } else {
            "${volumeKg.toLong()} кг"
        }
    }

    fun rpe(rpe: Double): String = numberCompact(rpe)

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

    fun durationHuman(minutes: Long): String {
        val safe = minutes.coerceAtLeast(0L)
        val h = safe / 60L
        val m = safe % 60L
        return when {
            h > 0 && m > 0 -> "$h ч $m мин"
            h > 0 -> "$h ч"
            else -> "$m мин"
        }
    }

    fun restSeconds(seconds: Int): String {
        val safe = seconds.coerceAtLeast(0)
        val m = safe / 60
        val s = safe % 60
        return when {
            m > 0 && s == 0 -> "$m мин"
            m > 0 -> "$m:${s.toString().padStart(2, '0')}"
            else -> "$s с"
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
