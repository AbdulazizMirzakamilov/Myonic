package com.myonic.app.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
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
import kotlinx.coroutines.flow.Flow

@Dao
interface ExerciseDao {
    @Query("SELECT * FROM exercises WHERE isArchived = 0 ORDER BY name ASC")
    fun observeActive(): Flow<List<ExerciseEntity>>

    @Query("SELECT * FROM exercises ORDER BY name ASC")
    fun observeAll(): Flow<List<ExerciseEntity>>

    @Query("SELECT * FROM exercises ORDER BY name ASC")
    suspend fun getAll(): List<ExerciseEntity>

    @Query("SELECT * FROM exercises WHERE isArchived = 0")
    suspend fun getAllActive(): List<ExerciseEntity>

    @Query("SELECT * FROM exercises WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): ExerciseEntity?

    @Query("SELECT * FROM exercises WHERE id = :id LIMIT 1")
    fun observeById(id: Long): Flow<ExerciseEntity?>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(entity: ExerciseEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(entities: List<ExerciseEntity>)

    @Update
    suspend fun update(entity: ExerciseEntity)

    @Query("DELETE FROM exercises WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("SELECT COUNT(*) FROM workout_exercises WHERE exerciseId = :exerciseId")
    suspend fun countInSessions(exerciseId: Long): Int

    @Query("SELECT COUNT(*) FROM program_exercises WHERE exerciseId = :exerciseId")
    suspend fun countInPrograms(exerciseId: Long): Int

    @Query("SELECT COUNT(*) FROM personal_records WHERE exerciseId = :exerciseId")
    suspend fun countInRecords(exerciseId: Long): Int

    @Query("SELECT COUNT(*) FROM exercises WHERE isArchived = 0")
    fun observeActiveCount(): Flow<Int>
}

@Dao
interface ProgramDao {
    @Query("SELECT * FROM training_programs WHERE isArchived = 0 ORDER BY isActive DESC, id DESC")
    fun observeActivePrograms(): Flow<List<TrainingProgramEntity>>

    @Query("SELECT * FROM training_programs WHERE isArchived = 0 ORDER BY isActive DESC, id DESC")
    suspend fun getActivePrograms(): List<TrainingProgramEntity>

    @Query("SELECT * FROM training_programs ORDER BY id ASC")
    suspend fun getAllPrograms(): List<TrainingProgramEntity>

    @Query("SELECT * FROM training_programs WHERE id = :id LIMIT 1")
    suspend fun getProgramById(id: Long): TrainingProgramEntity?

    @Query("SELECT * FROM training_programs WHERE isArchived = 0 AND isActive = 1 LIMIT 1")
    suspend fun getPrimaryProgram(): TrainingProgramEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertProgram(entity: TrainingProgramEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPrograms(entities: List<TrainingProgramEntity>)

    @Update
    suspend fun updateProgram(entity: TrainingProgramEntity)

    @Query("UPDATE training_programs SET isActive = 0")
    suspend fun clearAllActiveFlags()

    @Query("UPDATE training_programs SET isActive = 1 WHERE id = :programId")
    suspend fun setActiveFlag(programId: Long)

    @Query("DELETE FROM training_programs WHERE id = :id")
    suspend fun deleteProgramById(id: Long)

    // Workouts
    @Query("SELECT * FROM program_workouts ORDER BY programId ASC, orderIndex ASC")
    fun observeAllWorkouts(): Flow<List<ProgramWorkoutEntity>>

    @Query("SELECT * FROM program_workouts ORDER BY programId ASC, orderIndex ASC")
    suspend fun getAllWorkouts(): List<ProgramWorkoutEntity>

    @Query("SELECT * FROM program_workouts WHERE programId = :programId ORDER BY orderIndex ASC")
    suspend fun getWorkoutsForProgram(programId: Long): List<ProgramWorkoutEntity>

    @Query("SELECT * FROM program_workouts WHERE id = :id LIMIT 1")
    suspend fun getWorkoutById(id: Long): ProgramWorkoutEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertWorkout(entity: ProgramWorkoutEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertWorkouts(entities: List<ProgramWorkoutEntity>)

    @Update
    suspend fun updateWorkout(entity: ProgramWorkoutEntity)

    @Query("DELETE FROM program_workouts WHERE id = :id")
    suspend fun deleteWorkoutById(id: Long)

    // Program exercises
    @Query("SELECT * FROM program_exercises ORDER BY programWorkoutId ASC, orderIndex ASC")
    fun observeAllProgramExercises(): Flow<List<ProgramExerciseEntity>>

    @Query("SELECT * FROM program_exercises ORDER BY programWorkoutId ASC, orderIndex ASC")
    suspend fun getAllProgramExercises(): List<ProgramExerciseEntity>

    @Query("SELECT * FROM program_exercises WHERE programWorkoutId = :workoutId ORDER BY orderIndex ASC")
    suspend fun getExercisesForWorkout(workoutId: Long): List<ProgramExerciseEntity>

    @Query("SELECT * FROM program_exercises WHERE id = :id LIMIT 1")
    suspend fun getProgramExerciseById(id: Long): ProgramExerciseEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertProgramExercise(entity: ProgramExerciseEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertProgramExercises(entities: List<ProgramExerciseEntity>)

    @Update
    suspend fun updateProgramExercise(entity: ProgramExerciseEntity)

    @Query("DELETE FROM program_exercises WHERE id = :id")
    suspend fun deleteProgramExerciseById(id: Long)

    @Query("DELETE FROM program_exercises WHERE programWorkoutId = :workoutId")
    suspend fun deleteExercisesForWorkout(workoutId: Long)

    // Cycles
    @Query("SELECT * FROM program_cycles")
    fun observeAllCycles(): Flow<List<ProgramCycleEntity>>

    @Query("SELECT * FROM program_cycles")
    suspend fun getAllCycles(): List<ProgramCycleEntity>

    @Query("SELECT * FROM program_cycles WHERE programId = :programId LIMIT 1")
    suspend fun getCycleForProgram(programId: Long): ProgramCycleEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCycle(entity: ProgramCycleEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCycles(entities: List<ProgramCycleEntity>)

    @Query("SELECT COUNT(*) FROM training_programs WHERE isArchived = 0")
    fun observeActiveProgramCount(): Flow<Int>
}

@Dao
interface ScheduleDao {
    @Query("SELECT * FROM scheduled_workouts WHERE dateEpochDay BETWEEN :startDay AND :endDay ORDER BY dateEpochDay ASC, id ASC")
    suspend fun getForRange(startDay: Long, endDay: Long): List<ScheduledWorkoutEntity>

    @Query("SELECT * FROM scheduled_workouts WHERE dateEpochDay BETWEEN :startDay AND :endDay OR originalDateEpochDay BETWEEN :startDay AND :endDay")
    suspend fun getTouchingRange(startDay: Long, endDay: Long): List<ScheduledWorkoutEntity>

    @Query("SELECT * FROM scheduled_workouts WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): ScheduledWorkoutEntity?

    @Query("SELECT * FROM scheduled_workouts WHERE programWorkoutId = :workoutId AND dateEpochDay = :dateDay LIMIT 1")
    suspend fun getByWorkoutAndDate(workoutId: Long, dateDay: Long): ScheduledWorkoutEntity?

    @Query("SELECT * FROM scheduled_workouts")
    suspend fun getAll(): List<ScheduledWorkoutEntity>

    @Query("SELECT * FROM scheduled_workouts")
    fun observeAll(): Flow<List<ScheduledWorkoutEntity>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(entity: ScheduledWorkoutEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(entities: List<ScheduledWorkoutEntity>)

    @Update
    suspend fun update(entity: ScheduledWorkoutEntity)

    @Query("UPDATE scheduled_workouts SET status = :status WHERE id = :id")
    suspend fun updateStatus(id: Long, status: Int)

    @Query("DELETE FROM scheduled_workouts WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM scheduled_workouts WHERE programWorkoutId = :workoutId AND status = 0 AND dateEpochDay >= :fromDay")
    suspend fun deleteFuturePlannedForWorkout(workoutId: Long, fromDay: Long)
}

data class ExerciseMaxWeightRow(
    val exerciseId: Long,
    val maxWeight: Double,
)

data class CompletedSessionSummaryRow(
    val sessionId: Long,
    val title: String,
    val startedAtMillis: Long,
    val finishedAtMillis: Long?,
    val comment: String,
    val exercisesCount: Int,
    val setsCount: Int,
    val totalVolumeKg: Double,
)

@Dao
interface SessionDao {
    @Query("SELECT * FROM workout_sessions WHERE finishedAtMillis IS NULL ORDER BY startedAtMillis DESC LIMIT 1")
    fun observeActiveSession(): Flow<WorkoutSessionEntity?>

    @Query(
        """
        SELECT
            ws.id AS sessionId,
            ws.title AS title,
            ws.startedAtMillis AS startedAtMillis,
            ws.finishedAtMillis AS finishedAtMillis,
            ws.comment AS comment,
            COUNT(DISTINCT we.id) AS exercisesCount,
            COUNT(se.id) AS setsCount,
            COALESCE(SUM(se.weight * se.reps), 0.0) AS totalVolumeKg
        FROM workout_sessions ws
        LEFT JOIN workout_exercises we ON we.workoutSessionId = ws.id
        LEFT JOIN set_entries se ON se.workoutExerciseId = we.id
        WHERE ws.finishedAtMillis IS NOT NULL
        GROUP BY ws.id
        ORDER BY ws.finishedAtMillis DESC
        """
    )
    fun observeCompletedSessionSummaries(): Flow<List<CompletedSessionSummaryRow>>

    @Query("SELECT * FROM workout_sessions WHERE finishedAtMillis IS NULL ORDER BY startedAtMillis DESC")
    suspend fun getActiveSessions(): List<WorkoutSessionEntity>

    @Query("SELECT * FROM workout_sessions WHERE finishedAtMillis IS NOT NULL ORDER BY finishedAtMillis DESC")
    fun observeCompletedSessions(): Flow<List<WorkoutSessionEntity>>

    @Query("SELECT * FROM workout_sessions WHERE finishedAtMillis IS NOT NULL ORDER BY finishedAtMillis DESC")
    suspend fun getCompletedSessions(): List<WorkoutSessionEntity>

    @Query("SELECT * FROM workout_sessions ORDER BY startedAtMillis ASC")
    suspend fun getAllSessions(): List<WorkoutSessionEntity>

    @Query("SELECT * FROM workout_sessions WHERE id = :id LIMIT 1")
    suspend fun getSessionById(id: Long): WorkoutSessionEntity?

    @Query("SELECT * FROM workout_sessions WHERE id = :id LIMIT 1")
    fun observeSessionById(id: Long): Flow<WorkoutSessionEntity?>

    @Query("SELECT * FROM workout_sessions WHERE finishedAtMillis IS NOT NULL AND finishedAtMillis BETWEEN :startMillis AND :endMillis ORDER BY finishedAtMillis DESC")
    suspend fun getCompletedInRange(startMillis: Long, endMillis: Long): List<WorkoutSessionEntity>

    @Query("SELECT COUNT(*) FROM workout_sessions WHERE finishedAtMillis IS NOT NULL")
    fun observeCompletedCount(): Flow<Int>

    @Query("SELECT finishedAtMillis FROM workout_sessions WHERE finishedAtMillis IS NOT NULL")
    suspend fun getCompletedFinishTimestamps(): List<Long>

    @Query("SELECT COUNT(*) FROM workout_sessions WHERE finishedAtMillis IS NOT NULL AND finishedAtMillis >= :fromMillis")
    suspend fun countCompletedSince(fromMillis: Long): Int

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertSession(entity: WorkoutSessionEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSessions(entities: List<WorkoutSessionEntity>)

    @Update
    suspend fun updateSession(entity: WorkoutSessionEntity)

    @Query("UPDATE workout_sessions SET scheduledWorkoutId = :targetId WHERE scheduledWorkoutId = :oldId")
    suspend fun repointScheduledWorkout(oldId: Long, targetId: Long)

    @Query("DELETE FROM workout_sessions WHERE id = :id")
    suspend fun deleteSessionById(id: Long)

    // Workout exercises
    @Query("SELECT * FROM workout_exercises WHERE workoutSessionId = :sessionId ORDER BY orderIndex ASC")
    fun observeExercisesForSession(sessionId: Long): Flow<List<WorkoutExerciseEntity>>

    @Query("SELECT * FROM workout_exercises WHERE workoutSessionId = :sessionId ORDER BY orderIndex ASC")
    suspend fun getExercisesForSession(sessionId: Long): List<WorkoutExerciseEntity>

    @Query("SELECT * FROM workout_exercises WHERE workoutSessionId IN (:sessionIds) ORDER BY workoutSessionId ASC, orderIndex ASC")
    suspend fun getExercisesForSessions(sessionIds: List<Long>): List<WorkoutExerciseEntity>

    @Query("SELECT * FROM workout_exercises")
    suspend fun getAllWorkoutExercises(): List<WorkoutExerciseEntity>

    @Query("SELECT * FROM workout_exercises WHERE id = :id LIMIT 1")
    suspend fun getWorkoutExerciseById(id: Long): WorkoutExerciseEntity?

    @Query("SELECT * FROM workout_exercises WHERE exerciseId = :exerciseId")
    suspend fun getWorkoutExercisesByExerciseId(exerciseId: Long): List<WorkoutExerciseEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertWorkoutExercise(entity: WorkoutExerciseEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertWorkoutExercises(entities: List<WorkoutExerciseEntity>)

    @Update
    suspend fun updateWorkoutExercise(entity: WorkoutExerciseEntity)

    @Query("DELETE FROM workout_exercises WHERE id = :id")
    suspend fun deleteWorkoutExerciseById(id: Long)

    // Sets
    @Query("SELECT * FROM set_entries")
    suspend fun getAllSets(): List<SetEntryEntity>

    @Query("SELECT * FROM set_entries WHERE workoutExerciseId IN (:workoutExerciseIds) ORDER BY workoutExerciseId ASC, setNumber ASC")
    suspend fun getSetsForWorkoutExercises(workoutExerciseIds: List<Long>): List<SetEntryEntity>

    @Query("SELECT * FROM set_entries WHERE workoutExerciseId = :workoutExerciseId ORDER BY setNumber ASC")
    suspend fun getSetsForWorkoutExercise(workoutExerciseId: Long): List<SetEntryEntity>

    @Query("SELECT * FROM set_entries WHERE id = :id LIMIT 1")
    suspend fun getSetById(id: Long): SetEntryEntity?

    @Query(
        """
        SELECT se.* FROM set_entries se
        INNER JOIN workout_exercises we ON we.id = se.workoutExerciseId
        INNER JOIN workout_sessions ws ON ws.id = we.workoutSessionId
        WHERE we.exerciseId = :exerciseId AND ws.finishedAtMillis IS NOT NULL
        ORDER BY se.completedAtMillis DESC, se.setNumber ASC
        """
    )
    suspend fun getCompletedSetsForExercise(exerciseId: Long): List<SetEntryEntity>

    @Query(
        """
        SELECT se.* FROM set_entries se
        INNER JOIN workout_exercises we ON we.id = se.workoutExerciseId
        INNER JOIN workout_sessions ws ON ws.id = we.workoutSessionId
        WHERE we.exerciseId = :exerciseId AND ws.finishedAtMillis IS NOT NULL AND ws.id != :excludeSessionId
        ORDER BY ws.finishedAtMillis DESC, se.setNumber ASC
        """
    )
    suspend fun getPreviousCompletedSetsForExercise(exerciseId: Long, excludeSessionId: Long): List<SetEntryEntity>

    @Query(
        """
        SELECT se.* FROM set_entries se
        INNER JOIN workout_exercises we ON we.id = se.workoutExerciseId
        WHERE we.workoutSessionId = :sessionId
        ORDER BY se.setNumber ASC
        """
    )
    fun observeSetsForSession(sessionId: Long): Flow<List<SetEntryEntity>>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertSet(entity: SetEntryEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSets(entities: List<SetEntryEntity>)

    @Update
    suspend fun updateSet(entity: SetEntryEntity)

    @Query("DELETE FROM set_entries WHERE id = :id")
    suspend fun deleteSetById(id: Long)
}

@Dao
interface PersonalRecordDao {
    @Query("SELECT * FROM personal_records ORDER BY achievedAtMillis DESC, id DESC")
    fun observeAll(): Flow<List<PersonalRecordEntity>>

    @Query("SELECT * FROM personal_records ORDER BY achievedAtMillis DESC, id DESC")
    suspend fun getAll(): List<PersonalRecordEntity>

    @Query("SELECT * FROM personal_records WHERE exerciseId = :exerciseId ORDER BY type ASC, weight DESC, achievedAtMillis DESC")
    fun observeForExercise(exerciseId: Long): Flow<List<PersonalRecordEntity>>

    @Query("SELECT * FROM personal_records WHERE exerciseId = :exerciseId ORDER BY achievedAtMillis DESC")
    suspend fun getForExercise(exerciseId: Long): List<PersonalRecordEntity>

    @Query("SELECT * FROM personal_records WHERE setEntryId = :setEntryId")
    suspend fun getBySetEntryId(setEntryId: Long): List<PersonalRecordEntity>

    @Query("SELECT MAX(weight) FROM personal_records WHERE exerciseId = :exerciseId AND type = :type")
    suspend fun getMaxWeight(exerciseId: Long, type: Int): Double?

    @Query(
        """
        SELECT exerciseId, MAX(weight) AS maxWeight
        FROM personal_records
        WHERE type = :type AND exerciseId IN (:exerciseIds)
        GROUP BY exerciseId
        """
    )
    suspend fun getMaxWeightsForExercises(exerciseIds: List<Long>, type: Int): List<ExerciseMaxWeightRow>

    @Query(
        """
        SELECT pr.setEntryId FROM personal_records pr
        INNER JOIN set_entries se ON se.id = pr.setEntryId
        INNER JOIN workout_exercises we ON we.id = se.workoutExerciseId
        WHERE we.workoutSessionId = :sessionId AND pr.setEntryId IS NOT NULL
        """
    )
    fun observePrSetIdsForSession(sessionId: Long): Flow<List<Long>>

    @Query("SELECT COUNT(*) FROM personal_records")
    fun observeCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM personal_records WHERE achievedAtMillis >= :fromMillis")
    suspend fun countSince(fromMillis: Long): Int

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(entity: PersonalRecordEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(entities: List<PersonalRecordEntity>)

    @Query("DELETE FROM personal_records WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM personal_records WHERE setEntryId = :setEntryId")
    suspend fun deleteBySetEntryId(setEntryId: Long)

    @Query("DELETE FROM personal_records WHERE setEntryId IN (:setEntryIds)")
    suspend fun deleteBySetEntryIds(setEntryIds: List<Long>)
}

@Dao
interface BodyMeasurementDao {
    @Query("SELECT * FROM body_measurements ORDER BY dateEpochDay DESC, id DESC")
    fun observeAll(): Flow<List<BodyMeasurementEntity>>

    @Query("SELECT * FROM body_measurements ORDER BY dateEpochDay DESC, id DESC")
    suspend fun getAll(): List<BodyMeasurementEntity>

    @Query("SELECT * FROM body_measurements WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): BodyMeasurementEntity?

    @Query("SELECT * FROM body_measurements ORDER BY dateEpochDay DESC, id DESC LIMIT 1")
    fun observeLatest(): Flow<BodyMeasurementEntity?>

    @Query("SELECT * FROM body_measurements ORDER BY dateEpochDay DESC, id DESC LIMIT 1")
    suspend fun getLatest(): BodyMeasurementEntity?

    @Query("SELECT * FROM body_measurements WHERE dateEpochDay = :dateDay LIMIT 1")
    suspend fun getByDate(dateDay: Long): BodyMeasurementEntity?

    // Fixed from MAUI's .Take(20) cap: explicit per-metric SQL lookups!
    @Query("SELECT bodyFatPercentage FROM body_measurements WHERE bodyFatPercentage IS NOT NULL ORDER BY dateEpochDay DESC, id DESC LIMIT 1")
    suspend fun getLatestBodyFat(): Double?

    @Query("SELECT neckCm FROM body_measurements WHERE neckCm IS NOT NULL ORDER BY dateEpochDay DESC, id DESC LIMIT 1")
    suspend fun getLatestNeck(): Double?

    @Query("SELECT chestCm FROM body_measurements WHERE chestCm IS NOT NULL ORDER BY dateEpochDay DESC, id DESC LIMIT 1")
    suspend fun getLatestChest(): Double?

    @Query("SELECT waistCm FROM body_measurements WHERE waistCm IS NOT NULL ORDER BY dateEpochDay DESC, id DESC LIMIT 1")
    suspend fun getLatestWaist(): Double?

    @Query("SELECT hipsCm FROM body_measurements WHERE hipsCm IS NOT NULL ORDER BY dateEpochDay DESC, id DESC LIMIT 1")
    suspend fun getLatestHips(): Double?

    @Query("SELECT bicepsCm FROM body_measurements WHERE bicepsCm IS NOT NULL ORDER BY dateEpochDay DESC, id DESC LIMIT 1")
    suspend fun getLatestBiceps(): Double?

    @Query("SELECT thighCm FROM body_measurements WHERE thighCm IS NOT NULL ORDER BY dateEpochDay DESC, id DESC LIMIT 1")
    suspend fun getLatestThigh(): Double?

    @Query("SELECT calfCm FROM body_measurements WHERE calfCm IS NOT NULL ORDER BY dateEpochDay DESC, id DESC LIMIT 1")
    suspend fun getLatestCalf(): Double?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(entity: BodyMeasurementEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(entities: List<BodyMeasurementEntity>)

    @Update
    suspend fun update(entity: BodyMeasurementEntity)

    @Query("DELETE FROM body_measurements WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface GoalDao {
    @Query("SELECT * FROM goals ORDER BY status ASC, targetDateEpochDay ASC, id DESC")
    fun observeAll(): Flow<List<GoalEntity>>

    @Query("SELECT * FROM goals ORDER BY id DESC")
    suspend fun getAll(): List<GoalEntity>

    @Query("SELECT * FROM goals WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): GoalEntity?

    @Query("SELECT * FROM goals WHERE status = 0 ORDER BY targetDateEpochDay ASC, id DESC")
    fun observeActive(): Flow<List<GoalEntity>>

    @Query("SELECT * FROM goals WHERE type = :type AND status != :excludedStatus")
    suspend fun getByTypeExcludingStatus(type: Int, excludedStatus: Int): List<GoalEntity>

    @Query("SELECT COUNT(*) FROM goals WHERE status = 0")
    fun observeActiveCount(): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(entity: GoalEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(entities: List<GoalEntity>)

    @Update
    suspend fun update(entity: GoalEntity)

    @Query("DELETE FROM goals WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface ProfileDao {
    @Query("SELECT * FROM user_profile WHERE id = 1 LIMIT 1")
    fun observe(): Flow<UserProfileEntity?>

    @Query("SELECT * FROM user_profile WHERE id = 1 LIMIT 1")
    suspend fun get(): UserProfileEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: UserProfileEntity)
}

@Dao
interface MaintenanceDao {
    @Query("DELETE FROM personal_records")
    suspend fun clearPersonalRecords()

    @Query("DELETE FROM set_entries")
    suspend fun clearSetEntries()

    @Query("DELETE FROM workout_exercises")
    suspend fun clearWorkoutExercises()

    @Query("DELETE FROM workout_sessions")
    suspend fun clearWorkoutSessions()

    @Query("DELETE FROM scheduled_workouts")
    suspend fun clearScheduledWorkouts()

    @Query("DELETE FROM program_exercises")
    suspend fun clearProgramExercises()

    @Query("DELETE FROM program_cycles")
    suspend fun clearProgramCycles()

    @Query("DELETE FROM program_workouts")
    suspend fun clearProgramWorkouts()

    @Query("DELETE FROM training_programs")
    suspend fun clearTrainingPrograms()

    @Query("DELETE FROM goals")
    suspend fun clearGoals()

    @Query("DELETE FROM body_measurements")
    suspend fun clearBodyMeasurements()

    @Query("DELETE FROM user_profile")
    suspend fun clearUserProfile()

    @Query("DELETE FROM exercises WHERE isCustom = 1")
    suspend fun clearCustomExercises()

    @Query("DELETE FROM exercises")
    suspend fun clearAllExercises()
}
