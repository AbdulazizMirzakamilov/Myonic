package com.myonic.app.data.repository

import androidx.room.withTransaction
import com.myonic.app.core.time.DateTimeUtils
import com.myonic.app.data.local.MyonicDatabase
import com.myonic.app.data.local.dao.BodyMeasurementDao
import com.myonic.app.data.local.dao.GoalDao
import com.myonic.app.data.local.dao.PersonalRecordDao
import com.myonic.app.data.local.dao.SessionDao
import com.myonic.app.domain.model.BodyPartMetric
import com.myonic.app.domain.model.GoalStatus
import com.myonic.app.domain.model.GoalType
import com.myonic.app.domain.model.RecordType
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Keeps Goals automatically synchronized with PersonalRecords, BodyMeasurements, and WorkoutSessions.
 * Fixes MAUI's .Take(20) circumference cap using explicit per-metric SQL queries.
 */
@Singleton
class GoalSyncCoordinator @Inject constructor(
    private val db: MyonicDatabase,
    private val goalDao: GoalDao,
    private val recordDao: PersonalRecordDao,
    private val measurementDao: BodyMeasurementDao,
    private val sessionDao: SessionDao,
) {
    suspend fun syncAfterRecordMutation(
        exerciseIds: Set<Long>? = null,
        revertAchievedIfUnmet: Boolean = true,
    ) = db.withTransaction {
        val goals = goalDao.getByTypeExcludingStatus(
            type = GoalType.EXERCISE_WEIGHT.dbValue,
            excludedStatus = GoalStatus.ARCHIVED.dbValue,
        ).filter {
            exerciseIds == null || (it.exerciseId != null && it.exerciseId in exerciseIds)
        }
        if (goals.isEmpty()) return@withTransaction
        val targetExIds = goals.mapNotNull { it.exerciseId }.distinct()
        val maxByExercise = if (targetExIds.isEmpty()) emptyMap() else {
            recordDao.getMaxWeightsForExercises(targetExIds, RecordType.MAX_WEIGHT.dbValue)
                .associate { it.exerciseId to it.maxWeight }
        }
        val now = System.currentTimeMillis()
        goals.forEach { entity ->
            val exId = entity.exerciseId ?: return@forEach
            val maxWeight = maxByExercise[exId] ?: 0.0
            applyValue(entity, maxWeight, now, revertAchievedIfUnmet)
        }
    }

    suspend fun syncAfterMeasurementMutation(revertAchievedIfUnmet: Boolean = true) = db.withTransaction {
        val goals = goalDao.getAll().filter {
            it.status != GoalStatus.ARCHIVED.dbValue &&
                (it.type == GoalType.BODY_WEIGHT.dbValue || it.type == GoalType.BODY_MEASUREMENT.dbValue)
        }
        if (goals.isEmpty()) return@withTransaction
        val latestWeight = measurementDao.getLatest()?.weightKg
        val now = System.currentTimeMillis()
        goals.forEach { entity ->
            val newValue = when (GoalType.fromDb(entity.type)) {
                GoalType.BODY_WEIGHT -> latestWeight ?: entity.startValue
                GoalType.BODY_MEASUREMENT -> latestMetricValue(BodyPartMetric.fromKey(entity.bodyPart))
                    ?: entity.startValue
                else -> return@forEach
            }
            applyValue(entity, newValue, now, revertAchievedIfUnmet)
        }
    }

    suspend fun syncWorkoutFrequencyGoals(revertAchievedIfUnmet: Boolean = true) = db.withTransaction {
        val monthStart = DateTimeUtils.today().withDayOfMonth(1)
        val fromMillis = DateTimeUtils.startOfDayEpochMillis(monthStart, ZoneId.systemDefault())
        val monthCount = sessionDao.countCompletedSince(fromMillis).toDouble()
        val now = System.currentTimeMillis()
        val goals = goalDao.getAll().filter {
            it.type == GoalType.WORKOUTS_FREQUENCY.dbValue && it.status != GoalStatus.ARCHIVED.dbValue
        }
        goals.forEach { entity ->
            val isAchievedBeforeThisMonth = entity.status == GoalStatus.ACHIEVED.dbValue &&
                (entity.achievedAtMillis ?: 0L) < fromMillis
            if (!isAchievedBeforeThisMonth) {
                applyValue(entity, monthCount, now, revertAchievedIfUnmet)
            }
        }
    }

    suspend fun syncAll(revertAchievedIfUnmet: Boolean = false) {
        syncAfterRecordMutation(null, revertAchievedIfUnmet)
        syncAfterMeasurementMutation(revertAchievedIfUnmet)
        syncWorkoutFrequencyGoals(revertAchievedIfUnmet)
    }

    private suspend fun latestMetricValue(metric: BodyPartMetric?): Double? = when (metric) {
        BodyPartMetric.BODY_FAT -> measurementDao.getLatestBodyFat()
        BodyPartMetric.NECK -> measurementDao.getLatestNeck()
        BodyPartMetric.CHEST -> measurementDao.getLatestChest()
        BodyPartMetric.WAIST -> measurementDao.getLatestWaist()
        BodyPartMetric.HIPS -> measurementDao.getLatestHips()
        BodyPartMetric.BICEPS -> measurementDao.getLatestBiceps()
        BodyPartMetric.THIGH -> measurementDao.getLatestThigh()
        BodyPartMetric.CALF -> measurementDao.getLatestCalf()
        null -> null
    }

    suspend fun getLatestMetricValue(metric: BodyPartMetric): Double? = latestMetricValue(metric)

    private suspend fun applyValue(
        entity: com.myonic.app.data.local.entity.GoalEntity,
        newValue: Double,
        nowMillis: Long,
        revertAchievedIfUnmet: Boolean,
    ) {
        val model = entity.copy(currentValue = newValue).toDomain()
        val newStatus: Int
        val newAchievedAt: Long?
        when {
            entity.status == GoalStatus.ACTIVE.dbValue && model.isTargetMet -> {
                newStatus = GoalStatus.ACHIEVED.dbValue
                newAchievedAt = nowMillis
            }
            entity.status == GoalStatus.ACHIEVED.dbValue && !model.isTargetMet && revertAchievedIfUnmet -> {
                newStatus = GoalStatus.ACTIVE.dbValue
                newAchievedAt = null
            }
            else -> {
                newStatus = entity.status
                newAchievedAt = entity.achievedAtMillis
            }
        }
        val valueChanged = kotlin.math.abs(entity.currentValue - newValue) > 0.0001
        if (valueChanged || newStatus != entity.status || newAchievedAt != entity.achievedAtMillis) {
            goalDao.update(
                entity.copy(
                    currentValue = newValue,
                    status = newStatus,
                    achievedAtMillis = newAchievedAt,
                )
            )
        }
    }
}
