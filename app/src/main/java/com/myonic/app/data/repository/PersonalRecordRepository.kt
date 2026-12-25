package com.myonic.app.data.repository

import androidx.room.withTransaction
import com.myonic.app.R
import com.myonic.app.core.i18n.AppStrings
import com.myonic.app.data.local.MyonicDatabase
import com.myonic.app.data.local.dao.ExerciseDao
import com.myonic.app.data.local.dao.PersonalRecordDao
import com.myonic.app.data.local.dao.SessionDao
import com.myonic.app.data.local.entity.PersonalRecordEntity
import com.myonic.app.domain.model.PersonalRecordModel
import com.myonic.app.domain.model.RecordType
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class PersonalRecordRepository @Inject constructor(
    private val db: MyonicDatabase,
    private val recordDao: PersonalRecordDao,
    private val exerciseDao: ExerciseDao,
    private val sessionDao: SessionDao,
    private val goalSync: GoalSyncCoordinator,
    private val appStrings: AppStrings,
) {
    fun observeAllWithExercises(): Flow<List<PersonalRecordModel>> =
        combine(recordDao.observeAll(), exerciseDao.observeAll()) { records, exercises ->
            val byId = exercises.associateBy { it.id }
            records.mapNotNull { rec ->
                val ex = byId[rec.exerciseId]
                rec.toDomain(ex)
            }
        }

    fun observeCount(): Flow<Int> = recordDao.observeCount()

    fun observeForExercise(exerciseId: Long): Flow<List<PersonalRecordModel>> =
        combine(recordDao.observeForExercise(exerciseId), exerciseDao.observeById(exerciseId)) { records, ex ->
            records.map { it.toDomain(ex) }
        }

    suspend fun getBestMaxWeight(exerciseId: Long): Double? =
        recordDao.getMaxWeight(exerciseId, RecordType.MAX_WEIGHT.dbValue)

    /**
     * Checks and records only ACTUAL lifted MAX_WEIGHT PRs for a logged set.
     * Estimated 1RM is never auto-calculated or auto-saved as a personal record.
     */
    suspend fun checkAndRecordForSet(
        exerciseId: Long,
        setEntryId: Long,
        weightKg: Double,
        reps: Int,
        achievedAtMillis: Long,
    ): Boolean {
        if (weightKg <= 0.0 || reps <= 0) return false
        val awarded = db.withTransaction {
            val existingForSet = recordDao.getBySetEntryId(setEntryId)
            if (existingForSet.isNotEmpty()) return@withTransaction false

            if (exerciseDao.getById(exerciseId) == null) return@withTransaction false

            val prevMax = recordDao.getMaxWeight(exerciseId, RecordType.MAX_WEIGHT.dbValue) ?: 0.0
            if (weightKg > prevMax + 0.001) {
                recordDao.insert(
                    PersonalRecordEntity(
                        exerciseId = exerciseId,
                        type = RecordType.MAX_WEIGHT.dbValue,
                        weight = weightKg,
                        reps = reps,
                        achievedAtMillis = achievedAtMillis,
                        setEntryId = setEntryId,
                    )
                )
                true
            } else {
                false
            }
        }
        if (awarded) {
            goalSync.syncAfterRecordMutation(setOf(exerciseId), revertAchievedIfUnmet = false)
        }
        return awarded
    }

    suspend fun addManualRecord(
        exerciseId: Long,
        weightKg: Double,
        reps: Int,
        type: RecordType = RecordType.MAX_WEIGHT,
    ): Long {
        require(weightKg.isFinite() && weightKg > 0.0) { appStrings.get(R.string.dom_pr_err_weight_positive) }
        require(reps > 0) { appStrings.get(R.string.dom_err_reps_positive) }
        val id = db.withTransaction {
            require(exerciseDao.getById(exerciseId) != null) { appStrings.get(R.string.dom_err_exercise_not_found) }
            recordDao.insert(
                PersonalRecordEntity(
                    exerciseId = exerciseId,
                    type = type.dbValue,
                    weight = weightKg,
                    reps = reps,
                    achievedAtMillis = System.currentTimeMillis(),
                    setEntryId = null,
                )
            )
        }
        goalSync.syncAfterRecordMutation(setOf(exerciseId), revertAchievedIfUnmet = false)
        return id
    }

    suspend fun deleteRecord(recordId: Long, exerciseId: Long) {
        db.withTransaction {
            recordDao.deleteById(recordId)
        }
        goalSync.syncAfterRecordMutation(setOf(exerciseId), revertAchievedIfUnmet = true)
    }

    suspend fun recalculateExerciseInTransaction(exId: Long) {
        if (exerciseDao.getById(exId) == null) return
        val completedSets = sessionDao.getCompletedSetsForExercise(exId)
            .filter { it.weight > 0.0 && it.reps > 0 }
        val existing = recordDao.getForExercise(exId)

        val bestWeightSet = completedSets.maxWithOrNull(
            compareBy({ it.weight }, { it.reps }, { -it.completedAtMillis })
        )
        val maxExistingWeight = existing
            .filter { it.type == RecordType.MAX_WEIGHT.dbValue }
            .maxOfOrNull { it.weight } ?: 0.0
        if (bestWeightSet != null && bestWeightSet.weight > maxExistingWeight + 0.001) {
            recordDao.insert(
                PersonalRecordEntity(
                    exerciseId = exId,
                    type = RecordType.MAX_WEIGHT.dbValue,
                    weight = bestWeightSet.weight,
                    reps = bestWeightSet.reps,
                    achievedAtMillis = bestWeightSet.completedAtMillis,
                    setEntryId = bestWeightSet.id,
                )
            )
        }
    }

    suspend fun checkAndRecordForSetInTransaction(
        exerciseId: Long,
        setEntryId: Long,
        weightKg: Double,
        reps: Int,
        achievedAtMillis: Long,
    ): Boolean {
        if (weightKg <= 0.0 || reps <= 0) return false
        val existingForSet = recordDao.getBySetEntryId(setEntryId)
        if (existingForSet.isNotEmpty()) return false
        if (exerciseDao.getById(exerciseId) == null) return false
        val prevMax = recordDao.getMaxWeight(exerciseId, RecordType.MAX_WEIGHT.dbValue) ?: 0.0
        return if (weightKg > prevMax + 0.001) {
            recordDao.insert(
                PersonalRecordEntity(
                    exerciseId = exerciseId,
                    type = RecordType.MAX_WEIGHT.dbValue,
                    weight = weightKg,
                    reps = reps,
                    achievedAtMillis = achievedAtMillis,
                    setEntryId = setEntryId,
                )
            )
            true
        } else {
            false
        }
    }

    /**
     * Recomputes best PRs strictly from COMPLETED sessions after deleting sets/exercises/sessions.
     * Fixes MAUI bug where unfinished active session sets could become PRs during recalculation.
     */
    suspend fun recalculateAfterDeletion(exerciseIds: Set<Long>) {
        if (exerciseIds.isEmpty()) return
        db.withTransaction {
            exerciseIds.forEach { exId ->
                recalculateExerciseInTransaction(exId)
            }
        }
        goalSync.syncAfterRecordMutation(exerciseIds, revertAchievedIfUnmet = true)
    }
}
