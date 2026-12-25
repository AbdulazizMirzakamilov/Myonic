package com.myonic.app

import com.myonic.app.core.format.Formatters
import com.myonic.app.core.format.RussianPlural
import com.myonic.app.domain.analysis.PlanFactAnalyzer
import com.myonic.app.domain.calculator.OneRepMaxCalculator
import com.myonic.app.domain.model.BodyPartMetric
import com.myonic.app.domain.model.ComplianceTone
import com.myonic.app.domain.model.GoalModel
import com.myonic.app.domain.model.GoalType
import com.myonic.app.domain.model.MuscleGroup
import com.myonic.app.domain.model.NotificationCategory
import com.myonic.app.domain.model.SetEntryModel
import com.myonic.app.domain.model.WorkoutExerciseDetail
import com.myonic.app.domain.model.WorkoutSessionFull
import com.myonic.app.domain.notification.NotificationScheduleInput
import com.myonic.app.domain.notification.NotificationScheduler
import com.myonic.app.domain.program.ProgramExerciseValidator
import com.myonic.app.domain.program.TexasCyclePhase
import com.myonic.app.domain.program.TexasMethodEngine
import com.myonic.app.domain.program.TexasMethodOptions
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class MyonicDomainTests {

    @Test
    fun oneRepMax_roundsAndMatchesOnlyBarbellBenchPress() {
        assertEquals(100.0, OneRepMaxCalculator.calculateBenchAverage1Rm(100.0, 1), 0.01)
        val est5 = OneRepMaxCalculator.calculateBenchAverage1Rm(90.0, 5)
        assertTrue(est5 in 100.0..107.5)
        assertEquals(0.0, est5 % 2.5, 0.001)

        assertTrue(OneRepMaxCalculator.isBenchPress("Жим лёжа"))
        assertTrue(OneRepMaxCalculator.isBenchPress("Жим штанги лёжа"))
        assertTrue(OneRepMaxCalculator.isBenchPress("Bench Press"))

        // Excluded: squat, deadlift, dumbbells, incline, close-grip, machines, overhead press
        assertFalse(OneRepMaxCalculator.isBenchPress("Приседания со штангой"))
        assertFalse(OneRepMaxCalculator.isBenchPress("Становая тяга"))
        assertFalse(OneRepMaxCalculator.isBenchPress("Жим гантелей лёжа"))
        assertFalse(OneRepMaxCalculator.isBenchPress("Жим лёжа на наклонной скамье"))
        assertFalse(OneRepMaxCalculator.isBenchPress("Жим штанги стоя"))
        assertFalse(OneRepMaxCalculator.isBenchPress("Жим ногами"))
    }

    @Test
    fun oneRepMax_estimatesSevenFormulasAndAverage() {
        val est = OneRepMaxCalculator.estimateAll(90.0, 5)
        assertNotNull(est)
        assertEquals(7, est!!.results.size)
        assertTrue(est.averageKg in 100.0..108.0)
        assertFalse(est.isLowAccuracy)

        val est11 = OneRepMaxCalculator.estimateAll(90.0, 11)
        assertTrue(est11!!.isLowAccuracy)
    }

    @Test
    fun texasMethod_12WeeksAnd15WeeksPeaking() {
        val opts = TexasMethodOptions(squat5Pm = 120.0, bench5Pm = 90.0, deadlift5Pm = 140.0, includePeakingBlock = false)
        assertNull(TexasMethodEngine.validate(opts))
        val cycle12 = TexasMethodEngine.generateCycle(opts)
        assertEquals(12, cycle12.size)
        assertEquals(TexasCyclePhase.BASELINE_5PM, cycle12[4].phase)
        // Week 5 Day 3 should hit baseline 5PM exactly
        val w5d3Squat = cycle12[4].days[2].exercises.first { it.exerciseName == "Приседания со штангой" }
        assertEquals(120.0, w5d3Squat.weightKg!!, 0.01)

        val peakOpts = opts.copy(includePeakingBlock = true)
        val cycle15 = TexasMethodEngine.generateCycle(peakOpts)
        assertEquals(15, cycle15.size)
        assertEquals(TexasCyclePhase.PEAKING_1, cycle15[12].phase)
        assertEquals(TexasCyclePhase.PEAKING_2, cycle15[13].phase)
        assertEquals(TexasCyclePhase.PEAKING_3, cycle15[14].phase)

        // Week 13 (Peaking 1) exact spec compliance
        val p1d1 = cycle15[12].days[0].exercises
        assertEquals(5, p1d1.size) // Squat, Bench, AuxPull, AuxArms, AuxCore
        assertEquals(8.0, p1d1[2].rpe!!, 0.01)
        assertEquals(5, p1d1[3].sets)
        assertEquals(5, p1d1[3].reps)
        assertEquals(8, p1d1[3].repsMax)
        val p1d2 = cycle15[12].days[1].exercises
        assertEquals(4, p1d2.size) // Squat 2x5, Bench 2x5, AuxBack 3x5-8, AuxVertPress 2x5-8
        assertEquals(2, p1d2[1].sets)
        val p1d3 = cycle15[12].days[2].exercises
        assertEquals(4, p1d3.size) // Squat, Bench, Deadlift, AuxCore

        // Week 14 (Peaking 2) Day 1 excludes arms/shoulders/core
        assertEquals(3, cycle15[13].days[0].exercises.size)
        // Week 15 Day 3 is 1RM test (weight null, RPE 10)
        assertNull(cycle15[14].days[2].exercises.first().weightKg)
        assertEquals(140.0, cycle15[12].days[2].exercises.first().weightKg!!, 0.01) // (120 + 17.5) + 2.5 = 140.0
    }

    @Test
    fun validator_checksRpeStepAndRanges() {
        assertNull(ProgramExerciseValidator.validate(3, 8, 12, 80.0, 8.5, 9.0, 120))
        assertNotNull(ProgramExerciseValidator.validate(0, 8, null, 80.0, null, null, null))
        assertNotNull(ProgramExerciseValidator.validate(3, 8, 8, 80.0, null, null, null))
        assertNotNull(ProgramExerciseValidator.validate(3, 8, null, 80.0, 8.3, null, null))
        assertNotNull(ProgramExerciseValidator.validate(3, 8, null, 80.0, 5.0, null, null))
        assertNotNull(ProgramExerciseValidator.validate(3, 8, null, 80.0, null, 9.0, null))
    }

    @Test
    fun goalModel_handlesIncreasingAndDecreasingTargets() {
        val inc = GoalModel(
            id = 1, title = "Жим 100", type = GoalType.EXERCISE_WEIGHT,
            startValue = 80.0, targetValue = 100.0, currentValue = 90.0,
        )
        assertEquals(50, inc.progressPercent)
        assertFalse(inc.isTargetMet)

        val dec = GoalModel(
            id = 2, title = "Вес 75", type = GoalType.BODY_WEIGHT,
            startValue = 85.0, targetValue = 75.0, currentValue = 75.0,
        )
        assertEquals(100, dec.progressPercent)
        assertTrue(dec.isTargetMet)
    }

    @Test
    fun bodyPartMetric_mapsAliases() {
        assertEquals(BodyPartMetric.CALF, BodyPartMetric.fromKey("Голень"))
        assertEquals(BodyPartMetric.HIPS, BodyPartMetric.fromKey("Бёдра"))
        assertEquals(BodyPartMetric.BODY_FAT, BodyPartMetric.fromKey("body_fat"))
    }

    @Test
    fun planFactAnalyzer_scoresPerfectWorkout() {
        val session = WorkoutSessionFull(
            id = 1, scheduledWorkoutId = null, title = "Тест",
            startedAtEpochMillis = 0L, finishedAtEpochMillis = 3_600_000L, comment = "",
            exercises = listOf(
                WorkoutExerciseDetail(
                    id = 1, sessionId = 1, exerciseId = 1, exerciseName = "Жим лёжа",
                    muscleGroup = MuscleGroup.CHEST, order = 1,
                    plannedSets = 2, plannedReps = 5, plannedRepsMax = null,
                    plannedWeight = 80.0, plannedRpe = 8.0, plannedRpeMaxDouble = null,
                    plannedRestSeconds = 180, isSkipped = false, notes = "",
                    sets = listOf(
                        SetEntryModel(1, 1, 1, 80.0, 5, 8.0, 180, "", 1L),
                        SetEntryModel(2, 1, 2, 80.0, 5, 8.0, 180, "", 2L),
                    ),
                )
            ),
        )
        val report = PlanFactAnalyzer.analyze(session)
        assertEquals(100, report.overallPercent)
        assertEquals(ComplianceTone.EXCELLENT, report.tone)
    }

    @Test
    fun notificationScheduler_skipsTodayWhenFinished() {
        val zone = ZoneId.of("UTC")
        val now = ZonedDateTime.of(2026, 12, 25, 7, 0, 0, 0, zone)
        val plan = NotificationScheduler.buildPlan(
            NotificationScheduleInput(
                now = now,
                enableUpcoming = true, upcomingMinutesOfDay = 9 * 60,
                enableMissed = true, missedMinutesOfDay = 20 * 60,
                enableWeight = true, weightMinutesOfDay = 8 * 60,
                todayPlannedNames = listOf("День 1"),
                tomorrowPlannedNames = listOf("День 2"),
                hasFinishedWorkoutToday = true,
                hasMeasurementToday = true,
            )
        )
        // Missed skipped today, rolls to next scheduled day (tomorrow); upcoming rolls to tomorrow as well
        assertEquals(3, plan.size)
        assertTrue(plan.any { it.category == NotificationCategory.UPCOMING_WORKOUT && it.title == "Сегодня тренировка" && it.body == "День 2" })
        assertTrue(plan.any { it.category == NotificationCategory.MISSED_WORKOUT && it.body.contains("День 2") })
    }

    @Test
    fun notificationScheduler_scansAheadAcrossRestDays() {
        val zone = ZoneId.of("UTC")
        val now = ZonedDateTime.of(2026, 12, 25, 10, 0, 0, 0, zone) // Friday
        val monday = now.toLocalDate().plusDays(3)
        val plan = NotificationScheduler.buildPlan(
            NotificationScheduleInput(
                now = now,
                enableUpcoming = true, upcomingMinutesOfDay = 9 * 60,
                enableMissed = true, missedMinutesOfDay = 20 * 60,
                enableWeight = false, weightMinutesOfDay = 8 * 60,
                upcomingDaysPlanned = mapOf(monday to listOf("День 1 • Объём")),
            )
        )
        assertEquals(2, plan.size)
        assertTrue(plan.all { it.body.contains("День 1 • Объём") })
        assertEquals(monday, java.time.Instant.ofEpochMilli(plan.first().triggerAtEpochMillis).atZone(zone).toLocalDate())
    }

    @Test
    fun russianPlural_andFormatters() {
        assertEquals("1 тренировка", RussianPlural.workouts(1))
        assertEquals("2 тренировки", RussianPlural.workouts(2))
        assertEquals("5 тренировок", RussianPlural.workouts(5))
        assertEquals("11 тренировок", RussianPlural.workouts(11))
        assertEquals("102,5 кг", Formatters.weight(102.5))
        assertEquals("1,5 т", Formatters.volume(1500.0))
        assertEquals("02:05", Formatters.durationElapsed(125))
    }
}
