package com.myonic.app.data.repository

import androidx.room.withTransaction
import com.myonic.app.R
import com.myonic.app.core.i18n.AppStrings
import com.myonic.app.data.local.MyonicDatabase
import com.myonic.app.data.local.dao.ExerciseDao
import com.myonic.app.data.local.entity.ExerciseEntity
import com.myonic.app.domain.model.ExerciseModel
import com.myonic.app.domain.model.ExerciseType
import com.myonic.app.domain.model.MuscleGroup
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

enum class ExerciseRemovalResult { DELETED, ARCHIVED }

@Singleton
class ExerciseRepository @Inject constructor(
    private val db: MyonicDatabase,
    private val exerciseDao: ExerciseDao,
    private val appStrings: AppStrings,
) {
    fun observeActive(): Flow<List<ExerciseModel>> =
        exerciseDao.observeActive().map { list ->
            list.map { it.toDomain() }.sortedBy { it.name.normalizeKey() }
        }

    fun observeActiveCount(): Flow<Int> = exerciseDao.observeActiveCount()

    fun observeById(id: Long): Flow<ExerciseModel?> =
        exerciseDao.observeById(id).map { it?.toDomain() }

    suspend fun getById(id: Long): ExerciseModel? = exerciseDao.getById(id)?.toDomain()

    suspend fun getAllActive(): List<ExerciseModel> =
        exerciseDao.getAllActive().map { it.toDomain() }.sortedBy { it.name.normalizeKey() }

    suspend fun save(
        id: Long = 0L,
        name: String,
        description: String,
        type: ExerciseType,
        muscleGroup: MuscleGroup,
        secondaryMuscleGroup: MuscleGroup?,
        notes: String,
    ): Long = db.withTransaction {
        val trimmed = name.trim()
        require(trimmed.isNotEmpty()) { appStrings.get(R.string.dom_ex_err_empty_name) }
        val normalized = trimmed.normalizeKey()
        val duplicate = exerciseDao.getAllActive().firstOrNull {
            it.id != id && it.name.normalizeKey() == normalized
        }
        require(duplicate == null) { appStrings.get(R.string.dom_ex_err_duplicate, trimmed) }

        val secondary = secondaryMuscleGroup?.takeIf { it != MuscleGroup.NONE && it != muscleGroup }?.dbValue

        if (id == 0L) {
            exerciseDao.insert(
                ExerciseEntity(
                    name = trimmed,
                    description = description.trim(),
                    type = type.dbValue,
                    muscleGroup = muscleGroup.dbValue,
                    secondaryMuscleGroup = secondary,
                    notes = notes.trim(),
                    isCustom = true,
                    isArchived = false,
                )
            )
        } else {
            val existing = exerciseDao.getById(id) ?: error(appStrings.get(R.string.dom_err_exercise_not_found))
            exerciseDao.update(
                existing.copy(
                    name = trimmed,
                    description = description.trim(),
                    type = type.dbValue,
                    muscleGroup = muscleGroup.dbValue,
                    secondaryMuscleGroup = secondary,
                    notes = notes.trim(),
                )
            )
            id
        }
    }

    suspend fun deleteOrArchive(id: Long): ExerciseRemovalResult = db.withTransaction {
        val existing = exerciseDao.getById(id) ?: return@withTransaction ExerciseRemovalResult.DELETED
        val used = exerciseDao.countInSessions(id) > 0 ||
            exerciseDao.countInPrograms(id) > 0 ||
            exerciseDao.countInRecords(id) > 0
        if (used) {
            exerciseDao.update(existing.copy(isArchived = true))
            ExerciseRemovalResult.ARCHIVED
        } else {
            exerciseDao.deleteById(id)
            ExerciseRemovalResult.DELETED
        }
    }
}
