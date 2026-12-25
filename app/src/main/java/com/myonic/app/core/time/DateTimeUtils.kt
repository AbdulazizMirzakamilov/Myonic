package com.myonic.app.core.time

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

object DateTimeUtils {
    private val ruLocale = Locale.forLanguageTag("ru-RU")
    private val enLocale = Locale.ENGLISH

    private fun effectiveLocale(locale: Locale = Locale.getDefault()): Locale =
        if (locale.language.equals("ru", ignoreCase = true)) ruLocale else enLocale

    private fun isRu(locale: Locale = Locale.getDefault()): Boolean =
        locale.language.equals("ru", ignoreCase = true)

    private val ruShortDayDate = DateTimeFormatter.ofPattern("d MMM", ruLocale)
    private val enShortDayDate = DateTimeFormatter.ofPattern("MMM d", enLocale)
    private val ruFullDate = DateTimeFormatter.ofPattern("d MMMM yyyy", ruLocale)
    private val enFullDate = DateTimeFormatter.ofPattern("MMMM d, yyyy", enLocale)
    private val ruFullDateWeekday = DateTimeFormatter.ofPattern("EEEE, d MMMM", ruLocale)
    private val enFullDateWeekday = DateTimeFormatter.ofPattern("EEEE, MMM d", enLocale)
    private val ruMonthYear = DateTimeFormatter.ofPattern("LLLL yyyy", ruLocale)
    private val enMonthYear = DateTimeFormatter.ofPattern("LLLL yyyy", enLocale)

    val timeFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm", Locale.US)
    val dayMonthNumericFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("dd.MM", Locale.US)

    val shortDayDateFormatter: DateTimeFormatter
        get() = if (isRu()) ruShortDayDate else enShortDayDate

    val fullDateFormatter: DateTimeFormatter
        get() = if (isRu()) ruFullDate else enFullDate

    val fullDateWeekdayFormatter: DateTimeFormatter
        get() = if (isRu()) ruFullDateWeekday else enFullDateWeekday

    val monthYearFormatter: DateTimeFormatter
        get() = if (isRu()) ruMonthYear else enMonthYear

    fun today(zoneId: ZoneId = ZoneId.systemDefault()): LocalDate = LocalDate.now(zoneId)

    fun instantToLocalDate(epochMillis: Long, zoneId: ZoneId = ZoneId.systemDefault()): LocalDate =
        Instant.ofEpochMilli(epochMillis).atZone(zoneId).toLocalDate()

    fun instantToTimeText(epochMillis: Long, zoneId: ZoneId = ZoneId.systemDefault()): String =
        Instant.ofEpochMilli(epochMillis).atZone(zoneId).format(timeFormatter)

    fun startOfDayEpochMillis(date: LocalDate, zoneId: ZoneId = ZoneId.systemDefault()): Long =
        date.atStartOfDay(zoneId).toInstant().toEpochMilli()

    fun formatMonthYear(date: LocalDate, locale: Locale = Locale.getDefault()): String {
        val loc = effectiveLocale(locale)
        val fmt = if (isRu(loc)) ruMonthYear else enMonthYear
        return date.format(fmt).replaceFirstChar { it.titlecase(loc) }
    }

    fun formatFullDateWeekday(date: LocalDate, locale: Locale = Locale.getDefault()): String {
        val loc = effectiveLocale(locale)
        val fmt = if (isRu(loc)) ruFullDateWeekday else enFullDateWeekday
        return date.format(fmt).replaceFirstChar { it.titlecase(loc) }
    }

    fun formatShortDate(date: LocalDate, locale: Locale = Locale.getDefault()): String =
        date.format(if (isRu(locale)) ruShortDayDate else enShortDayDate)

    fun formatFullDate(date: LocalDate, locale: Locale = Locale.getDefault()): String =
        date.format(if (isRu(locale)) ruFullDate else enFullDate)

    fun dayOfWeekShort(day: DayOfWeek, locale: Locale = Locale.getDefault()): String = if (isRu(locale)) {
        when (day) {
            DayOfWeek.MONDAY -> "Пн"
            DayOfWeek.TUESDAY -> "Вт"
            DayOfWeek.WEDNESDAY -> "Ср"
            DayOfWeek.THURSDAY -> "Чт"
            DayOfWeek.FRIDAY -> "Пт"
            DayOfWeek.SATURDAY -> "Сб"
            DayOfWeek.SUNDAY -> "Вс"
        }
    } else {
        when (day) {
            DayOfWeek.MONDAY -> "Mon"
            DayOfWeek.TUESDAY -> "Tue"
            DayOfWeek.WEDNESDAY -> "Wed"
            DayOfWeek.THURSDAY -> "Thu"
            DayOfWeek.FRIDAY -> "Fri"
            DayOfWeek.SATURDAY -> "Sat"
            DayOfWeek.SUNDAY -> "Sun"
        }
    }

    fun dayOfWeekFull(day: DayOfWeek, locale: Locale = Locale.getDefault()): String = if (isRu(locale)) {
        when (day) {
            DayOfWeek.MONDAY -> "Понедельник"
            DayOfWeek.TUESDAY -> "Вторник"
            DayOfWeek.WEDNESDAY -> "Среда"
            DayOfWeek.THURSDAY -> "Четверг"
            DayOfWeek.FRIDAY -> "Пятница"
            DayOfWeek.SATURDAY -> "Суббота"
            DayOfWeek.SUNDAY -> "Воскресенье"
        }
    } else {
        when (day) {
            DayOfWeek.MONDAY -> "Monday"
            DayOfWeek.TUESDAY -> "Tuesday"
            DayOfWeek.WEDNESDAY -> "Wednesday"
            DayOfWeek.THURSDAY -> "Thursday"
            DayOfWeek.FRIDAY -> "Friday"
            DayOfWeek.SATURDAY -> "Saturday"
            DayOfWeek.SUNDAY -> "Sunday"
        }
    }

    // Stored in DB as ISO DayOfWeek integer: 1 = Monday .. 7 = Sunday
    fun dayOfWeekFromDb(value: Int?): DayOfWeek? =
        value?.takeIf { it in 1..7 }?.let { DayOfWeek.of(it) }

    fun dayOfWeekToDb(day: DayOfWeek?): Int? = day?.value
}
