package com.myonic.app.core.time

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

object DateTimeUtils {
    private val ruLocale = Locale.forLanguageTag("ru-RU")

    val shortDayDateFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM", ruLocale)
    val fullDateFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMMM yyyy", ruLocale)
    val fullDateWeekdayFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("EEEE, d MMMM", ruLocale)
    val monthYearFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("LLLL yyyy", ruLocale)
    val timeFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm", ruLocale)
    val dayMonthNumericFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("dd.MM", ruLocale)

    fun today(zoneId: ZoneId = ZoneId.systemDefault()): LocalDate = LocalDate.now(zoneId)

    fun instantToLocalDate(epochMillis: Long, zoneId: ZoneId = ZoneId.systemDefault()): LocalDate =
        Instant.ofEpochMilli(epochMillis).atZone(zoneId).toLocalDate()

    fun instantToTimeText(epochMillis: Long, zoneId: ZoneId = ZoneId.systemDefault()): String =
        Instant.ofEpochMilli(epochMillis).atZone(zoneId).format(timeFormatter)

    fun startOfDayEpochMillis(date: LocalDate, zoneId: ZoneId = ZoneId.systemDefault()): Long =
        date.atStartOfDay(zoneId).toInstant().toEpochMilli()

    fun formatMonthYear(date: LocalDate): String =
        date.format(monthYearFormatter).replaceFirstChar { it.titlecase(ruLocale) }

    fun formatFullDateWeekday(date: LocalDate): String =
        date.format(fullDateWeekdayFormatter).replaceFirstChar { it.titlecase(ruLocale) }

    fun formatShortDate(date: LocalDate): String = date.format(shortDayDateFormatter)

    fun formatFullDate(date: LocalDate): String = date.format(fullDateFormatter)

    fun dayOfWeekShort(day: DayOfWeek): String = when (day) {
        DayOfWeek.MONDAY -> "Пн"
        DayOfWeek.TUESDAY -> "Вт"
        DayOfWeek.WEDNESDAY -> "Ср"
        DayOfWeek.THURSDAY -> "Чт"
        DayOfWeek.FRIDAY -> "Пт"
        DayOfWeek.SATURDAY -> "Сб"
        DayOfWeek.SUNDAY -> "Вс"
    }

    fun dayOfWeekFull(day: DayOfWeek): String = when (day) {
        DayOfWeek.MONDAY -> "Понедельник"
        DayOfWeek.TUESDAY -> "Вторник"
        DayOfWeek.WEDNESDAY -> "Среда"
        DayOfWeek.THURSDAY -> "Четверг"
        DayOfWeek.FRIDAY -> "Пятница"
        DayOfWeek.SATURDAY -> "Суббота"
        DayOfWeek.SUNDAY -> "Воскресенье"
    }

    // Stored in DB as ISO DayOfWeek integer: 1 = Monday .. 7 = Sunday
    fun dayOfWeekFromDb(value: Int?): DayOfWeek? =
        value?.takeIf { it in 1..7 }?.let { DayOfWeek.of(it) }

    fun dayOfWeekToDb(day: DayOfWeek?): Int? = day?.value
}
