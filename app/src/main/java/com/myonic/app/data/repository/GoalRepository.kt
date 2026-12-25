package com.myonic.app.data.repository

import androidx.room.withTransaction
import com.myonic.app.R
import com.myonic.app.core.i18n.AppStrings
import com.myonic.app.core.time.DateTimeUtils
import com.myonic.app.data.local.MyonicDatabase
import com.myonic.app.data.local.dao.BodyMeasurementDao
import com.myonic.app.data.local.dao.ExerciseDao
import com.myonic.app.data.local.dao.GoalDao
import com.myonic.app.data.local.dao.PersonalRecordDao
import com.myonic.app.data.local.dao.SessionDao
import com.myonic.app.data.local.entity.GoalEntity
import com.myonic.app.domain.model.BodyPartMetric
import com.myonic.app.domain.model.GoalModel
import com.myonic.app.domain.model.GoalStatus
import com.myonic.app.domain.model.GoalType
import com.myonic.app.domain.model.RecordType
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class GoalRepository @Inject constructor(
    private val db: MyonicDatabase,
    private val goalDao: GoalDao,
    private val recordDao: PersonalRecordDao,
    private val measurementDao: BodyMeasurementDao,
    private val exerciseDao: ExerciseDao,
    private val sessionDao: SessionDao,
    private val goalSync: GoalSyncCoordinator,
    private val appStrings: AppStrings,
) {
    fun observeAll(): Flow<List<GoalModel>> =
        goalDao.observeAll().map { list -> list.map { it.toDomain() } }

    fun observeActiveCount(): Flow<Int> = goalDao.observeActiveCount()

    suspend fun getById(id: Long): GoalModel? = goalDao.getById(id)?.toDomain()

    suspend fun suggestCurrentValue(
        type: GoalType,
        exerciseId: Long?,
        bodyPart: BodyPartMetric?,
    ): Double {
        return when (type) {
            GoalType.EXERCISE_WEIGHT -> if (exerciseId != null) {
                recordDao.getMaxWeight(exerciseId, RecordType.MAX_WEIGHT.dbValue) ?: 0.0
            } else 0.0
            GoalType.BODY_WEIGHT -> measurementDao.getLatest()?.weightKg ?: 0.0
            GoalType.BODY_MEASUREMENT -> if (bodyPart != null) {
                goalSync.getLatestMetricValue(bodyPart) ?: 0.0
            } else 0.0
            GoalType.WORKOUTS_FREQUENCY -> {
                val monthStart = DateTimeUtils.today().withDayOfMonth(1)
                sessionDao.countCompletedSince(
                    DateTimeUtils.startOfDayEpochMillis(monthStart, ZoneId.systemDefault())
                ).toDouble()
            }
        }
    }

    suspend fun save(model: GoalModel): Long {
        require(model.title.trim().isNotEmpty()) { appStrings.get(R.string.dom_goal_err_empty_title) }
        require(model.targetValue.isFinite() && model.targetValue > 0.0) { appStrings.get(R.string.dom_goal_err_target_positive) }
        val id = db.withTransaction {
            val exName = if (model.type == GoalType.EXERCISE_WEIGHT && model.exerciseId != null) {
                exerciseDao.getById(model.exerciseId)?.name ?: model.exerciseName
            } else null

            val resolvedCurrent = if (model.id == 0L) {
                suggestCurrentValue(model.type, model.exerciseId, BodyPartMetric.fromKey(model.bodyPart))
            } else {
                model.currentValue
            }

            val draft = model.copy(
                title = model.title.trim(),
                exerciseName = exName,
                currentValue = resolvedCurrent,
            )
            val finalStatus = if (draft.status == GoalStatus.ACTIVE && draft.isTargetMet) {
                GoalStatus.ACHIEVED
            } else {
                draft.status
            }
            val now = System.currentTimeMillis()
            val entity = GoalEntity(
                id = draft.id,
                title = draft.title,
                type = draft.type.dbValue,
                exerciseId = if (draft.type == GoalType.EXERCISE_WEIGHT) draft.exerciseId else null,
                exerciseName = exName,
                bodyPart = if (draft.type == GoalType.BODY_MEASUREMENT) draft.bodyPart else null,
                startValue = draft.startValue,
                targetValue = draft.targetValue,
                currentValue = draft.currentValue,
                targetDateEpochDay = draft.targetDate?.toEpochDay(),
                status = finalStatus.dbValue,
                notes = draft.notes.trim(),
                createdAtMillis = if (draft.createdAtEpochMillis > 0L) draft.createdAtEpochMillis else now,
                achievedAtMillis = when {
                    finalStatus == GoalStatus.ACHIEVED -> draft.achievedAtEpochMillis ?: now
                    else -> null
                },
            )
            if (draft.id == 0L) goalDao.insert(entity) else {
                goalDao.update(entity)
                draft.id
            }
        }
        goalSync.syncAll(revertAchievedIfUnmet = false)
        return id
    }

    suspend fun delete(id: Long) {
        db.withTransaction { goalDao.deleteById(id) }
    }
}
