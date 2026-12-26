package com.myonic.app

import android.content.Context
import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.myonic.app.data.backup.DataBackupManager
import com.myonic.app.data.local.MyonicDatabase
import org.junit.Assert.assertFalse
import java.io.File
import com.myonic.app.data.local.SeedExercises
import com.myonic.app.data.local.entity.BodyMeasurementEntity
import com.myonic.app.data.local.entity.ExerciseEntity
import com.myonic.app.data.local.entity.GoalEntity
import com.myonic.app.data.local.entity.PersonalRecordEntity
import com.myonic.app.data.local.entity.ProgramCycleEntity
import com.myonic.app.data.local.entity.ProgramExerciseEntity
import com.myonic.app.data.local.entity.ProgramWorkoutEntity
import com.myonic.app.data.local.entity.ScheduledWorkoutEntity
import com.myonic.app.data.local.entity.SetEntryEntity
import com.myonic.app.data.local.entity.TrainingProgramEntity
import com.myonic.app.data.local.entity.UserProfileEntity
import com.myonic.app.data.local.entity.WorkoutExerciseEntity
import com.myonic.app.data.local.entity.WorkoutSessionEntity
import com.myonic.app.domain.model.ExerciseType
import com.myonic.app.domain.model.GoalStatus
import com.myonic.app.domain.model.GoalType
import com.myonic.app.domain.model.MuscleGroup
import com.myonic.app.domain.model.RecordType
import com.myonic.app.domain.model.ScheduledWorkoutStatus
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate

@RunWith(AndroidJUnit4::class)
class MyonicDatabaseTest {

    @get:Rule
    val migrationHelper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        MyonicDatabase::class.java,
        emptyList(),
        FrameworkSQLiteOpenHelperFactory(),
    )

    private lateinit var db: MyonicDatabase

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, MyonicDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun migration1To2_addsCreatedAtEpochDayAndPrunesOnlyUnlinkedPastPlanned() {
        val testDbName = "migration-test-db"
        val today = LocalDate.now().toEpochDay()
        val pastDay = today - 10L
        val futureDay = today + 5L

        migrationHelper.createDatabase(testDbName, 1).apply {
            execSQL("INSERT INTO training_programs (id, name, description, isArchived, isActive) VALUES (1, 'PPL', 'Desc', 0, 1)")
            execSQL("INSERT INTO program_workouts (id, programId, name, orderIndex, defaultDayOfWeek) VALUES (10, 1, 'Push', 1, 1)")
            // Past unlinked PLANNED -> should be pruned
            execSQL("INSERT INTO scheduled_workouts (id, programWorkoutId, dateEpochDay, originalDateEpochDay, status) VALUES (100, 10, $pastDay, NULL, 0)")
            // Past linked PLANNED -> must be kept
            execSQL("INSERT INTO scheduled_workouts (id, programWorkoutId, dateEpochDay, originalDateEpochDay, status) VALUES (101, 10, ${pastDay + 1}, NULL, 0)")
            execSQL("INSERT INTO workout_sessions (id, scheduledWorkoutId, title, startedAtMillis, finishedAtMillis, comment) VALUES (200, 101, 'Push', 1000, 2000, '')")
            // Future PLANNED -> must be kept
            execSQL("INSERT INTO scheduled_workouts (id, programWorkoutId, dateEpochDay, originalDateEpochDay, status) VALUES (102, 10, $futureDay, NULL, 0)")
            // Past COMPLETED -> must be kept
            execSQL("INSERT INTO scheduled_workouts (id, programWorkoutId, dateEpochDay, originalDateEpochDay, status) VALUES (103, 10, ${pastDay + 2}, NULL, 1)")
            close()
        }

        val migrated = migrationHelper.runMigrationsAndValidate(testDbName, 2, true, MyonicDatabase.MIGRATION_1_2)

        migrated.query("SELECT createdAtEpochDay FROM training_programs WHERE id = 1").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals(today, c.getLong(0))
        }

        val remainingIds = mutableSetOf<Long>()
        migrated.query("SELECT id FROM scheduled_workouts ORDER BY id ASC").use { c ->
            while (c.moveToNext()) remainingIds.add(c.getLong(0))
        }
        assertEquals(setOf(101L, 102L, 103L), remainingIds)
        migrated.close()
    }

    @Test
    fun seedExercises_andProgramCascadeDelete() = runBlocking {
        db.exerciseDao().insertAll(SeedExercises.all)
        val activeExercises = db.exerciseDao().getAllActive()
        assertEquals(26, activeExercises.size)

        val benchId = activeExercises.first { it.name == "Жим лёжа" }.id
        val progId = db.programDao().insertProgram(
            TrainingProgramEntity(name = "Strength", description = "Test", isActive = true, createdAtEpochDay = 100L)
        )
        val workoutId = db.programDao().insertWorkout(
            ProgramWorkoutEntity(programId = progId, name = "Day 1", orderIndex = 1, defaultDayOfWeek = 1)
        )
        db.programDao().insertProgramExercise(
            ProgramExerciseEntity(
                programWorkoutId = workoutId,
                exerciseId = benchId,
                orderIndex = 1,
                sets = 5,
                reps = 5,
                weight = 100.0,
            )
        )
        db.programDao().upsertCycle(
            ProgramCycleEntity(
                programId = progId,
                cycleType = "TexasMethod",
                currentWeekIndex = 2,
                totalWeeks = 12,
                configJson = "{}",
                updatedAtMillis = 1234L,
            )
        )

        assertEquals(1, db.programDao().getWorkoutsForProgram(progId).size)
        assertEquals(1, db.programDao().getExercisesForWorkout(workoutId).size)
        assertNotNull(db.programDao().getCycleForProgram(progId))

        // Deleting parent program must cascade workouts, program_exercises, and cycle while keeping exercise catalog intact
        db.programDao().deleteProgramById(progId)
        assertTrue(db.programDao().getWorkoutsForProgram(progId).isEmpty())
        assertTrue(db.programDao().getExercisesForWorkout(workoutId).isEmpty())
        assertNull(db.programDao().getCycleForProgram(progId))
        assertEquals(26, db.exerciseDao().getAllActive().size)
    }

    @Test
    fun sessionDao_completedSetsQueryExcludesActiveSession() = runBlocking {
        val exId = db.exerciseDao().insert(
            ExerciseEntity(name = "Bench", type = ExerciseType.COMPOUND.dbValue, muscleGroup = MuscleGroup.CHEST.dbValue)
        )

        // Completed session with 100 kg
        val completedId = db.sessionDao().insertSession(
            WorkoutSessionEntity(title = "Completed", startedAtMillis = 1000L, finishedAtMillis = 5000L)
        )
        val weCompleted = db.sessionDao().insertWorkoutExercise(
            WorkoutExerciseEntity(workoutSessionId = completedId, exerciseId = exId, orderIndex = 1)
        )
        val setCompleted = db.sessionDao().insertSet(
            SetEntryEntity(workoutExerciseId = weCompleted, setNumber = 1, weight = 100.0, reps = 5, completedAtMillis = 3000L)
        )

        // Active (unfinished) session with 140 kg
        val activeId = db.sessionDao().insertSession(
            WorkoutSessionEntity(title = "Active", startedAtMillis = 6000L, finishedAtMillis = null)
        )
        val weActive = db.sessionDao().insertWorkoutExercise(
            WorkoutExerciseEntity(workoutSessionId = activeId, exerciseId = exId, orderIndex = 1)
        )
        db.sessionDao().insertSet(
            SetEntryEntity(workoutExerciseId = weActive, setNumber = 1, weight = 140.0, reps = 3, completedAtMillis = 7000L)
        )

        val completedOnly = db.sessionDao().getCompletedSetsForExercise(exId)
        assertEquals(1, completedOnly.size)
        assertEquals(setCompleted, completedOnly.first().id)
        assertEquals(100.0, completedOnly.first().weight, 0.001)

        val activeObserved = db.sessionDao().observeActiveSession().first()
        assertNotNull(activeObserved)
        assertEquals(activeId, activeObserved!!.id)

        // Record PR linked to completed set & check deletion cleanup
        val prId = db.personalRecordDao().insert(
            PersonalRecordEntity(
                exerciseId = exId,
                type = RecordType.MAX_WEIGHT.dbValue,
                weight = 100.0,
                reps = 5,
                achievedAtMillis = 3000L,
                setEntryId = setCompleted,
            )
        )
        assertEquals(100.0, db.personalRecordDao().getMaxWeight(exId, RecordType.MAX_WEIGHT.dbValue)!!, 0.001)
        db.personalRecordDao().deleteById(prId)
        assertNull(db.personalRecordDao().getMaxWeight(exId, RecordType.MAX_WEIGHT.dbValue))
    }

    @Test
    fun bodyMeasurementDao_findsOldestNonNullMetricBeyond20Rows() = runBlocking {
        // Oldest entry (day 1) has waistCm = 82.0
        db.bodyMeasurementDao().insert(
            BodyMeasurementEntity(dateEpochDay = 1L, weightKg = 80.0, waistCm = 82.0, createdAtMillis = 1L)
        )
        // 25 newer entries without waistCm
        for (day in 2L..26L) {
            db.bodyMeasurementDao().insert(
                BodyMeasurementEntity(dateEpochDay = day, weightKg = 79.0 + (day % 3) * 0.1, waistCm = null, createdAtMillis = day)
            )
        }
        assertEquals(82.0, db.bodyMeasurementDao().getLatestWaist()!!, 0.001)
        assertEquals(26, db.bodyMeasurementDao().getAll().size)
    }

    @Test
    fun scheduleGoalProfileAndMaintenanceDaos_roundTripCorrectly() = runBlocking {
        val progId = db.programDao().insertProgram(
            TrainingProgramEntity(name = "Split", createdAtEpochDay = 10L)
        )
        val pwId = db.programDao().insertWorkout(
            ProgramWorkoutEntity(programId = progId, name = "Upper", orderIndex = 1, defaultDayOfWeek = 1)
        )
        val s1 = db.scheduleDao().insertIgnore(
            ScheduledWorkoutEntity(programWorkoutId = pwId, dateEpochDay = 200L, status = ScheduledWorkoutStatus.PLANNED.dbValue)
        )
        val duplicate = db.scheduleDao().insertIgnore(
            ScheduledWorkoutEntity(programWorkoutId = pwId, dateEpochDay = 200L, status = ScheduledWorkoutStatus.PLANNED.dbValue)
        )
        assertTrue(s1 > 0L)
        assertEquals(-1L, duplicate) // unique index (programWorkoutId, dateEpochDay)

        db.goalDao().insert(
            GoalEntity(
                title = "Bench 100",
                type = GoalType.EXERCISE_WEIGHT.dbValue,
                startValue = 80.0,
                targetValue = 100.0,
                currentValue = 90.0,
                status = GoalStatus.ACTIVE.dbValue,
                createdAtMillis = 1000L,
            )
        )
        assertEquals(1, db.goalDao().observeActiveCount().first())

        db.profileDao().upsert(UserProfileEntity(name = "Alex", birthDateEpochDay = 10_000L, heightCm = 180.0, updatedAtMillis = 500L))
        assertEquals("Alex", db.profileDao().get()?.name)

        db.maintenanceDao().clearGoals()
        db.maintenanceDao().clearScheduledWorkouts()
        assertEquals(0, db.goalDao().observeActiveCount().first())
        assertTrue(db.scheduleDao().getAll().isEmpty())
    }

    @Test
    fun sessionDao_completedSessionSummariesUpdatesAfterSetEditAndDelete() = runBlocking {
        val exId = db.exerciseDao().insert(
            ExerciseEntity(name = "Squat", type = ExerciseType.COMPOUND.dbValue, muscleGroup = MuscleGroup.CHEST.dbValue)
        )
        val sessionId = db.sessionDao().insertSession(
            WorkoutSessionEntity(title = "Leg Day", startedAtMillis = 1000L, finishedAtMillis = 5000L)
        )
        val weId = db.sessionDao().insertWorkoutExercise(
            WorkoutExerciseEntity(workoutSessionId = sessionId, exerciseId = exId, orderIndex = 1)
        )
        val setId = db.sessionDao().insertSet(
            SetEntryEntity(workoutExerciseId = weId, setNumber = 1, weight = 100.0, reps = 5, completedAtMillis = 3000L)
        )

        val initial = db.sessionDao().observeCompletedSessionSummaries().first()
        assertEquals(1, initial.size)
        assertEquals(1, initial.first().exercisesCount)
        assertEquals(1, initial.first().setsCount)
        assertEquals(500.0, initial.first().totalVolumeKg, 0.001)

        // Editing a set must update the SQL aggregate summary
        db.sessionDao().updateSet(
            SetEntryEntity(id = setId, workoutExerciseId = weId, setNumber = 1, weight = 120.0, reps = 5, completedAtMillis = 3000L)
        )
        val afterEdit = db.sessionDao().observeCompletedSessionSummaries().first()
        assertEquals(600.0, afterEdit.first().totalVolumeKg, 0.001)

        // Deleting the set must zero out sets and volume while keeping the completed session
        db.sessionDao().deleteSetById(setId)
        val afterDelete = db.sessionDao().observeCompletedSessionSummaries().first()
        assertEquals(0, afterDelete.first().setsCount)
        assertEquals(0.0, afterDelete.first().totalVolumeKg, 0.001)
    }

    @Test
    fun backupValidator_rejectsForeignSqliteDatabase() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val foreignDbFile = File(context.cacheDir, "foreign_test.db3")
        if (foreignDbFile.exists()) foreignDbFile.delete()
        try {
            android.database.sqlite.SQLiteDatabase.openOrCreateDatabase(foreignDbFile, null).use { sqlite ->
                sqlite.execSQL("CREATE TABLE not_myonic (id INTEGER PRIMARY KEY, name TEXT)")
                sqlite.execSQL("INSERT INTO not_myonic (name) VALUES ('hello')")
                sqlite.version = 2
            }
            assertFalse(DataBackupManager.validateSqliteFile(foreignDbFile, maxSchemaVersion = 2))
        } finally {
            if (foreignDbFile.exists()) foreignDbFile.delete()
        }
    }

    @Test
    fun batchQueries_forSessionsRecordsAndGoalsWorkCorrectly() = runBlocking {
        val ex1 = db.exerciseDao().insert(
            ExerciseEntity(name = "Bench", type = ExerciseType.COMPOUND.dbValue, muscleGroup = MuscleGroup.CHEST.dbValue)
        )
        val ex2 = db.exerciseDao().insert(
            ExerciseEntity(name = "Row", type = ExerciseType.COMPOUND.dbValue, muscleGroup = MuscleGroup.BACK.dbValue)
        )
        val s1 = db.sessionDao().insertSession(
            WorkoutSessionEntity(title = "S1", startedAtMillis = 1000L, finishedAtMillis = 2000L)
        )
        val s2 = db.sessionDao().insertSession(
            WorkoutSessionEntity(title = "S2", startedAtMillis = 3000L, finishedAtMillis = 4000L)
        )
        val we1 = db.sessionDao().insertWorkoutExercise(
            WorkoutExerciseEntity(workoutSessionId = s1, exerciseId = ex1, orderIndex = 1)
        )
        db.sessionDao().insertWorkoutExercise(
            WorkoutExerciseEntity(workoutSessionId = s2, exerciseId = ex2, orderIndex = 1)
        )
        val set1 = db.sessionDao().insertSet(
            SetEntryEntity(workoutExerciseId = we1, setNumber = 1, weight = 100.0, reps = 5, completedAtMillis = 1500L)
        )

        val batchedWe = db.sessionDao().getExercisesForSessions(listOf(s1, s2))
        assertEquals(2, batchedWe.size)

        db.personalRecordDao().insert(
            PersonalRecordEntity(
                exerciseId = ex1,
                type = RecordType.MAX_WEIGHT.dbValue,
                weight = 100.0,
                reps = 5,
                achievedAtMillis = 1500L,
                setEntryId = set1,
            )
        )
        db.personalRecordDao().insert(
            PersonalRecordEntity(
                exerciseId = ex2,
                type = RecordType.MAX_WEIGHT.dbValue,
                weight = 80.0,
                reps = 8,
                achievedAtMillis = 3500L,
                setEntryId = null,
            )
        )

        val maxByEx = db.personalRecordDao().getMaxWeightsForExercises(listOf(ex1, ex2), RecordType.MAX_WEIGHT.dbValue)
            .associate { it.exerciseId to it.maxWeight }
        assertEquals(100.0, maxByEx[ex1]!!, 0.001)
        assertEquals(80.0, maxByEx[ex2]!!, 0.001)

        val prIdsForS1 = db.personalRecordDao().observePrSetIdsForSession(s1).first()
        assertEquals(listOf(set1), prIdsForS1)

        db.goalDao().insert(
            GoalEntity(
                title = "Active Goal", type = GoalType.EXERCISE_WEIGHT.dbValue, exerciseId = ex1,
                startValue = 80.0, targetValue = 120.0, currentValue = 100.0,
                status = GoalStatus.ACTIVE.dbValue, createdAtMillis = 100L,
            )
        )
        db.goalDao().insert(
            GoalEntity(
                title = "Archived Goal", type = GoalType.EXERCISE_WEIGHT.dbValue, exerciseId = ex2,
                startValue = 60.0, targetValue = 100.0, currentValue = 80.0,
                status = GoalStatus.ARCHIVED.dbValue, createdAtMillis = 100L,
            )
        )
        val nonArchived = db.goalDao().getByTypeExcludingStatus(
            type = GoalType.EXERCISE_WEIGHT.dbValue,
            excludedStatus = GoalStatus.ARCHIVED.dbValue,
        )
        assertEquals(1, nonArchived.size)
        assertEquals("Active Goal", nonArchived.first().title)
    }
}
