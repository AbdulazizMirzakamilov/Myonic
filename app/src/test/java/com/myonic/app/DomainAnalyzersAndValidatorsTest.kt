package com.myonic.app

import com.myonic.app.domain.analysis.PlanFactAnalyzer
import com.myonic.app.domain.calculator.OneRepMaxCalculator
import com.myonic.app.domain.model.BodyPartMetric
import com.myonic.app.domain.model.ComplianceTone
import com.myonic.app.domain.model.GoalModel
import com.myonic.app.domain.model.GoalType
import com.myonic.app.domain.model.MuscleGroup
import com.myonic.app.domain.model.NotificationCategory
import com.myonic.app.domain.model.SetEntryModel
import com.myonic.app.domain.model.UserProfileModel
import com.myonic.app.domain.model.WorkoutExerciseDetail
import com.myonic.app.domain.model.WorkoutSessionFull
import com.myonic.app.domain.notification.NotificationScheduleInput
import com.myonic.app.domain.notification.NotificationScheduler
import com.myonic.app.domain.program.ProgramExerciseValidator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.Locale

class DomainAnalyzersAndValidatorsTest {

    @Test
    fun oneRepMax_handlesEdgeCasesAndExactRounding() {
        assertNull(OneRepMaxCalculator.estimateAll(0.0, 5))
        assertNull(OneRepMaxCalculator.estimateAll(100.0, 0))
        assertNull(OneRepMaxCalculator.estimateAll(-50.0, 5))
        assertEquals(100.0, OneRepMaxCalculator.calculateBenchAverage1Rm(100.0, 1), 0.001)

        val est10 = OneRepMaxCalculator.estimateAll(80.0, 10)
        assertNotNull(est10)
        assertEquals(7, est10!!.results.size)
        assertTrue(est10.averageKg > 80.0)
        assertFalse(est10.isLowAccuracy)

        val est12 = OneRepMaxCalculator.estimateAll(80.0, 12)
        assertNotNull(est12)
        assertTrue(est12!!.isLowAccuracy)
        assertNull(OneRepMaxCalculator.estimateAll(80.0, 13))
    }

    @Test
    fun validator_enforcesAllBoundaries() {
        assertNull(ProgramExerciseValidator.validate(1, 1, null, null, null, null, null))
        assertNull(ProgramExerciseValidator.validate(5, 5, 8, 120.0, 7.5, 8.5, 240))
        assertNotNull(ProgramExerciseValidator.validate(0, 5, null, 100.0, null, null, null))
        assertNotNull(ProgramExerciseValidator.validate(-1, 5, null, 100.0, null, null, null))
        assertNotNull(ProgramExerciseValidator.validate(3, 0, null, 100.0, null, null, null))
        assertNotNull(ProgramExerciseValidator.validate(3, 8, 6, 100.0, null, null, null))
        assertNotNull(ProgramExerciseValidator.validate(3, 8, null, -5.0, null, null, null))
        assertNotNull(ProgramExerciseValidator.validate(3, 8, null, 100.0, 10.5, null, null))
        assertNotNull(ProgramExerciseValidator.validate(3, 8, null, 100.0, 8.5, 8.0, null))
        assertNotNull(ProgramExerciseValidator.validate(3, 8, null, 100.0, 8.0, null, -10))
    }

    @Test
    fun bodyPartMetric_mapsBothRussianAndEnglishAliases() {
        assertEquals(BodyPartMetric.WAIST, BodyPartMetric.fromKey("waist"))
        assertEquals(BodyPartMetric.WAIST, BodyPartMetric.fromKey("талия"))
        assertEquals(BodyPartMetric.CALF, BodyPartMetric.fromKey("calves"))
        assertEquals(BodyPartMetric.CALF, BodyPartMetric.fromKey("голень"))
        assertEquals(BodyPartMetric.BODY_FAT, BodyPartMetric.fromKey("Body Fat"))
        assertEquals(BodyPartMetric.HIPS, BodyPartMetric.fromKey("бёдра"))
        assertNull(BodyPartMetric.fromKey(""))
        assertNull(BodyPartMetric.fromKey("unknown_part"))
    }

    @Test
    fun planFactAnalyzer_scoresPartialAndEmptySessions() {
        val emptySession = WorkoutSessionFull(
            id = 1, scheduledWorkoutId = null, title = "Empty",
            startedAtEpochMillis = 0L, finishedAtEpochMillis = 1000L, comment = "",
            exercises = emptyList(),
        )
        val emptyReport = PlanFactAnalyzer.analyze(emptySession)
        assertTrue(emptyReport.exercises.isEmpty())
        assertTrue(emptyReport.overallPercent in 0..100)

        val partialSession = WorkoutSessionFull(
            id = 2, scheduledWorkoutId = null, title = "Partial",
            startedAtEpochMillis = 0L, finishedAtEpochMillis = 3600_000L, comment = "",
            exercises = listOf(
                WorkoutExerciseDetail(
                    id = 1, sessionId = 2, exerciseId = 1, exerciseName = "Bench Press",
                    muscleGroup = MuscleGroup.CHEST, order = 1,
                    plannedSets = 4, plannedReps = 5, plannedRepsMax = null,
                    plannedWeight = 100.0, plannedRpe = 8.0, plannedRpeMaxDouble = null,
                    plannedRestSeconds = 180, isSkipped = false, notes = "",
                    sets = listOf(
                        SetEntryModel(1, 1, 1, 90.0, 5, 8.0, 180, "", 1L),
                        SetEntryModel(2, 1, 2, 90.0, 5, 8.5, 180, "", 2L),
                    ),
                ),
            ),
        )
        val partialReport = PlanFactAnalyzer.analyze(partialSession)
        assertTrue(partialReport.overallPercent in 1..99)
        assertTrue(partialReport.tone != ComplianceTone.EXCELLENT)
    }

    @Test
    fun notificationScheduler_returnsEnglishStringsWhenLocaleIsEnglish() {
        val prev = Locale.getDefault()
        try {
            Locale.setDefault(Locale.ENGLISH)
            val zone = ZoneId.of("UTC")
            val now = ZonedDateTime.of(2026, 12, 25, 7, 0, 0, 0, zone)
            val plan = NotificationScheduler.buildPlan(
                NotificationScheduleInput(
                    now = now,
                    enableUpcoming = true, upcomingMinutesOfDay = 9 * 60,
                    enableMissed = true, missedMinutesOfDay = 20 * 60,
                    enableWeight = true, weightMinutesOfDay = 8 * 60,
                    todayPlannedNames = listOf("Push Day"),
                    hasFinishedWorkoutToday = false,
                    hasMeasurementToday = false,
                )
            )
            assertEquals(3, plan.size)
            plan.forEach { n ->
                assertTrue("Expected EN title, got: ${n.title}", n.title.none { it in '\u0400'..'\u04FF' })
                assertTrue("Expected EN body, got: ${n.body}", n.body.none { it in '\u0400'..'\u04FF' })
            }
            assertTrue(plan.any { it.category == NotificationCategory.UPCOMING_WORKOUT && it.body == "Push Day" })
        } finally {
            Locale.setDefault(prev)
        }
    }

    @Test
    fun notificationScheduler_returnsEmptyWhenAllRemindersDisabled() {
        val now = ZonedDateTime.of(2026, 12, 25, 7, 0, 0, 0, ZoneId.of("UTC"))
        val plan = NotificationScheduler.buildPlan(
            NotificationScheduleInput(
                now = now,
                enableUpcoming = false, upcomingMinutesOfDay = 9 * 60,
                enableMissed = false, missedMinutesOfDay = 20 * 60,
                enableWeight = false, weightMinutesOfDay = 8 * 60,
                todayPlannedNames = listOf("Day 1"),
            )
        )
        assertTrue(plan.isEmpty())
    }

    @Test
    fun goalModel_handlesZeroSpanTargetSafely() {
        val flat = GoalModel(
            id = 1, title = "Maintain", type = GoalType.BODY_WEIGHT,
            startValue = 80.0, targetValue = 80.0, currentValue = 80.0,
        )
        assertTrue(flat.isTargetMet)
        assertEquals(100, flat.progressPercent)
    }

    @Test
    fun planFactAnalyzer_marksSkippedFreeExerciseAsSkipped() {
        val prev = Locale.getDefault()
        try {
            Locale.setDefault(Locale.ENGLISH)
            val session = WorkoutSessionFull(
                id = 3, scheduledWorkoutId = null, title = "Free",
                startedAtEpochMillis = 0L, finishedAtEpochMillis = 1000L, comment = "",
                exercises = listOf(
                    WorkoutExerciseDetail(
                        id = 1, sessionId = 3, exerciseId = 1, exerciseName = "Curl",
                        muscleGroup = MuscleGroup.BICEPS, order = 1,
                        plannedSets = null, plannedReps = null, plannedRepsMax = null,
                        plannedWeight = null, plannedRpe = null, plannedRpeMaxDouble = null,
                        plannedRestSeconds = null, isSkipped = true, notes = "",
                        sets = emptyList(),
                    ),
                ),
            )
            val report = PlanFactAnalyzer.analyze(session)
            assertEquals("Skipped", report.exercises.first().statusText)
        } finally {
            Locale.setDefault(prev)
        }
    }

    @Test
    fun userProfileModel_enforcesBirthDateAgeBounds() {
        val today = java.time.LocalDate.of(2026, 12, 26)
        assertTrue(UserProfileModel.isValidBirthDate(java.time.LocalDate.of(2000, 5, 10), today))
        assertTrue(UserProfileModel.isValidBirthDate(today.minusYears(UserProfileModel.MIN_AGE_YEARS.toLong()), today))
        assertTrue(UserProfileModel.isValidBirthDate(today.minusYears(UserProfileModel.MAX_AGE_YEARS.toLong()), today))

        assertFalse(UserProfileModel.isValidBirthDate(today.plusDays(1), today))
        assertFalse(UserProfileModel.isValidBirthDate(today.minusYears(UserProfileModel.MIN_AGE_YEARS.toLong()).plusDays(1), today))
        assertFalse(UserProfileModel.isValidBirthDate(today.minusYears(UserProfileModel.MAX_AGE_YEARS.toLong()).minusDays(1), today))
        assertFalse(UserProfileModel.isValidBirthDate(java.time.LocalDate.of(1900, 1, 1), today))
    }
}
