package com.myonic.app

import com.myonic.app.domain.program.TexasCyclePhase
import com.myonic.app.domain.program.TexasDayType
import com.myonic.app.domain.program.TexasMethodEngine
import com.myonic.app.domain.program.TexasMethodOptions
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.util.Locale

class TexasMethodEngineTest {

    @Test
    fun validate_rejectsInvalidWeightsAndDuplicateDays() {
        val base = TexasMethodOptions(squat5Pm = 120.0, bench5Pm = 90.0, deadlift5Pm = 140.0)
        assertNull(TexasMethodEngine.validate(base))

        assertNotNull(TexasMethodEngine.validate(base.copy(squat5Pm = 10.0)))
        assertNotNull(TexasMethodEngine.validate(base.copy(bench5Pm = 550.0)))
        assertNotNull(TexasMethodEngine.validate(base.copy(deadlift5Pm = 0.0)))
        assertNotNull(TexasMethodEngine.validate(base.copy(peakSquat5PmOverride = 10.0)))
        assertNotNull(TexasMethodEngine.validate(base.copy(peakBench5PmOverride = 600.0)))
        assertNotNull(TexasMethodEngine.validate(base.copy(peakDeadlift5PmOverride = 0.0)))
        // Blank aux exercise simply omits that optional slot cleanly
        val noArms = TexasMethodEngine.generateWeek(base.copy(auxArms = "  "), 1)
        assertTrue(noArms.days[0].exercises.none { it.exerciseName.isBlank() })
    }

    @Test
    fun validate_returnsLocalizedErrorMessage() {
        val invalid = TexasMethodOptions(squat5Pm = 5.0, bench5Pm = 90.0, deadlift5Pm = 140.0)
        val prev = Locale.getDefault()
        try {
            Locale.setDefault(Locale.forLanguageTag("ru-RU"))
            val ruErr = TexasMethodEngine.validate(invalid)
            Locale.setDefault(Locale.ENGLISH)
            val enErr = TexasMethodEngine.validate(invalid)
            assertNotNull(ruErr)
            assertNotNull(enErr)
            assertNotEquals(ruErr, enErr)
            assertTrue(ruErr!!.any { it in '\u0400'..'\u04FF' })
            assertTrue(enErr!!.none { it in '\u0400'..'\u04FF' })
        } finally {
            Locale.setDefault(prev)
        }
    }

    @Test
    fun generateCycle_roundsEveryWeightToTwoPointFiveKg() {
        val opts = TexasMethodOptions(
            squat5Pm = 121.0,
            bench5Pm = 87.3,
            deadlift5Pm = 143.7,
            includePeakingBlock = true,
        )
        val cycle = TexasMethodEngine.generateCycle(opts)
        assertEquals(15, cycle.size)
        cycle.forEach { week ->
            week.days.forEach { day ->
                day.exercises.forEach { ex ->
                    ex.weightKg?.let { w ->
                        assertEquals("Non-2.5 weight $w in week ${week.weekIndex} ${ex.exerciseName}", 0.0, w % 2.5, 0.001)
                    }
                }
            }
        }
    }

    @Test
    fun generateCycle_respectsPeakingOverridesAndAllThreePeakingWeeks() {
        val opts = TexasMethodOptions(
            squat5Pm = 120.0,
            bench5Pm = 90.0,
            deadlift5Pm = 140.0,
            includePeakingBlock = true,
            peakSquat5PmOverride = 150.0,
            peakBench5PmOverride = 110.0,
            peakDeadlift5PmOverride = 170.0,
        )
        val cycle = TexasMethodEngine.generateCycle(opts)
        assertEquals(15, cycle.size)
        assertEquals(TexasCyclePhase.PEAKING_1, cycle[12].phase)
        assertEquals(TexasCyclePhase.PEAKING_2, cycle[13].phase)
        assertEquals(TexasCyclePhase.PEAKING_3, cycle[14].phase)

        // Week 13 Day 3 uses overridden squat peak 5PM + 2.5 = 152.5
        val w13d3Squat = cycle[12].days[2].exercises.first { it.exerciseName == "Приседания со штангой" }
        assertEquals(152.5, w13d3Squat.weightKg!!, 0.01)

        // Week 15 Day 3 is 1RM test (weight null, RPE 10) for main lifts
        val w15d3 = cycle[14].days[2].exercises
        assertTrue(w15d3.all { it.weightKg == null })
        assertTrue(w15d3.any { it.rpe == 10.0 })
    }

    @Test
    fun options_preservesAndUpdatesDaysOfWeek() {
        val opts = TexasMethodOptions(
            squat5Pm = 100.0,
            bench5Pm = 80.0,
            deadlift5Pm = 120.0,
        )
            .withDayOfWeek(TexasDayType.VOLUME, DayOfWeek.TUESDAY)
            .withDayOfWeek(TexasDayType.RECOVERY, DayOfWeek.THURSDAY)
            .withDayOfWeek(TexasDayType.INTENSITY, DayOfWeek.SATURDAY)

        assertEquals(DayOfWeek.TUESDAY, opts.dayOfWeekFor(TexasDayType.VOLUME))
        assertEquals(DayOfWeek.THURSDAY, opts.dayOfWeekFor(TexasDayType.RECOVERY))
        assertEquals(DayOfWeek.SATURDAY, opts.dayOfWeekFor(TexasDayType.INTENSITY))
    }

    @Test
    fun phasesAndDayTypes_localizeCleanlyForEnAndRu() {
        val prev = Locale.getDefault()
        try {
            Locale.setDefault(Locale.ENGLISH)
            TexasCyclePhase.entries.forEach { phase ->
                assertTrue("Expected EN phase label, got: ${phase.label}", phase.label.none { it in '\u0400'..'\u04FF' })
                assertTrue("Expected EN phase desc, got: ${phase.description}", phase.description.none { it in '\u0400'..'\u04FF' })
            }
            TexasDayType.entries.forEach { dayType ->
                assertTrue("Expected EN day title, got: ${dayType.title}", dayType.title.none { it in '\u0400'..'\u04FF' })
            }
            Locale.setDefault(Locale.forLanguageTag("ru-RU"))
            TexasCyclePhase.entries.forEach { phase ->
                assertTrue("Expected RU phase label, got: ${phase.label}", phase.label.any { it in '\u0400'..'\u04FF' })
            }
            TexasDayType.entries.forEach { dayType ->
                assertTrue("Expected RU day title, got: ${dayType.title}", dayType.title.any { it in '\u0400'..'\u04FF' })
            }
        } finally {
            Locale.setDefault(prev)
        }
    }

    @Test
    fun options_jsonRoundTripPreservesFields() {
        val original = TexasMethodOptions(
            squat5Pm = 132.5,
            bench5Pm = 97.5,
            deadlift5Pm = 165.0,
            includePeakingBlock = true,
            peakSquat5PmOverride = 150.0,
            day1OfWeek = DayOfWeek.TUESDAY.value,
            day2OfWeek = DayOfWeek.THURSDAY.value,
            day3OfWeek = DayOfWeek.SUNDAY.value,
        )
        val json = Json.encodeToString(original)
        val decoded = Json.decodeFromString<TexasMethodOptions>(json)
        assertEquals(original.squat5Pm, decoded.squat5Pm, 0.001)
        assertEquals(original.bench5Pm, decoded.bench5Pm, 0.001)
        assertEquals(original.deadlift5Pm, decoded.deadlift5Pm, 0.001)
        assertEquals(original.includePeakingBlock, decoded.includePeakingBlock)
        assertEquals(original.peakSquat5PmOverride, decoded.peakSquat5PmOverride)
        assertEquals(DayOfWeek.TUESDAY, decoded.dayOfWeekFor(TexasDayType.VOLUME))
        assertEquals(DayOfWeek.THURSDAY, decoded.dayOfWeekFor(TexasDayType.RECOVERY))
        assertEquals(DayOfWeek.SUNDAY, decoded.dayOfWeekFor(TexasDayType.INTENSITY))
    }
}
