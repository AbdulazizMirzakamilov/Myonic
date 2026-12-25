package com.myonic.app.data.repository

import androidx.room.withTransaction
import com.myonic.app.R
import com.myonic.app.core.i18n.AppStrings
import com.myonic.app.data.local.MyonicDatabase
import com.myonic.app.data.local.dao.BodyMeasurementDao
import com.myonic.app.data.local.entity.BodyMeasurementEntity
import com.myonic.app.domain.model.BodyMeasurementModel
import com.myonic.app.domain.model.WeightDataPoint
import com.myonic.app.domain.model.WeightTrendStats
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class BodyMeasurementRepository @Inject constructor(
    private val db: MyonicDatabase,
    private val measurementDao: BodyMeasurementDao,
    private val goalSync: GoalSyncCoordinator,
    private val appStrings: AppStrings,
) {
    @Volatile
    var cachedLatest: BodyMeasurementModel? = null
        private set

    fun clearCache() {
        cachedLatest = null
    }

    fun observeAll(): Flow<List<BodyMeasurementModel>> =
        measurementDao.observeAll().map { list -> list.map { it.toDomain() } }

    fun observeLatest(): Flow<BodyMeasurementModel?> =
        measurementDao.observeLatest().map { entity -> entity?.toDomain().also { cachedLatest = it } }

    suspend fun getById(id: Long): BodyMeasurementModel? = measurementDao.getById(id)?.toDomain()

    suspend fun getLatest(): BodyMeasurementModel? =
        measurementDao.getLatest()?.toDomain().also { cachedLatest = it }

    suspend fun save(model: BodyMeasurementModel): Long {
        require(model.weightKg.isFinite() && model.weightKg in 20.0..350.0) {
            appStrings.get(R.string.dom_meas_err_weight_range)
        }
        model.bodyFatPercentage?.let {
            require(it.isFinite() && it in 1.0..70.0) { appStrings.get(R.string.dom_meas_err_bodyfat_range) }
        }
        fun validateCm(value: Double?, labelRes: Int): Double? {
            if (value == null) return null
            val label = appStrings.get(labelRes)
            require(value.isFinite() && value in 1.0..300.0) { appStrings.get(R.string.dom_meas_err_field_invalid, label) }
            return value
        }
        val neck = validateCm(model.neckCm, R.string.body_part_neck)
        val chest = validateCm(model.chestCm, R.string.body_part_chest)
        val waist = validateCm(model.waistCm, R.string.body_part_waist)
        val hips = validateCm(model.hipsCm, R.string.body_part_hips)
        val biceps = validateCm(model.bicepsCm, R.string.body_part_biceps)
        val thigh = validateCm(model.thighCm, R.string.body_part_thigh)
        val calf = validateCm(model.calfCm, R.string.body_part_calf)

        val id = db.withTransaction {
            val epochDay = model.date.toEpochDay()
            val existingSameDay = if (model.id == 0L) measurementDao.getByDate(epochDay) else null
            val targetId = if (model.id != 0L) model.id else existingSameDay?.id ?: 0L
            val entity = BodyMeasurementEntity(
                id = targetId,
                dateEpochDay = epochDay,
                weightKg = model.weightKg,
                bodyFatPercentage = model.bodyFatPercentage,
                neckCm = neck,
                chestCm = chest,
                waistCm = waist,
                hipsCm = hips,
                bicepsCm = biceps,
                thighCm = thigh,
                calfCm = calf,
                notes = model.notes.trim(),
                createdAtMillis = existingSameDay?.createdAtMillis
                    ?: model.createdAtEpochMillis.takeIf { it > 0L }
                    ?: System.currentTimeMillis(),
            )
            if (targetId == 0L) measurementDao.insert(entity) else {
                measurementDao.update(entity)
                targetId
            }
        }
        cachedLatest = measurementDao.getLatest()?.toDomain()
        goalSync.syncAfterMeasurementMutation(revertAchievedIfUnmet = true)
        return id
    }

    suspend fun recordWeightForToday(weightKg: Double) {
        require(weightKg.isFinite() && weightKg in 20.0..350.0) {
            appStrings.get(R.string.dom_meas_err_weight_range)
        }
        val today = LocalDate.now()
        db.withTransaction {
            val existingToday = measurementDao.getByDate(today.toEpochDay())
            if (existingToday != null) {
                measurementDao.update(existingToday.copy(weightKg = weightKg))
            } else {
                measurementDao.insert(
                    BodyMeasurementEntity(
                        dateEpochDay = today.toEpochDay(),
                        weightKg = weightKg,
                        createdAtMillis = System.currentTimeMillis(),
                    )
                )
            }
        }
        cachedLatest = measurementDao.getLatest()?.toDomain()
        goalSync.syncAfterMeasurementMutation(revertAchievedIfUnmet = true)
    }

    suspend fun delete(id: Long) {
        db.withTransaction { measurementDao.deleteById(id) }
        cachedLatest = measurementDao.getLatest()?.toDomain()
        goalSync.syncAfterMeasurementMutation(revertAchievedIfUnmet = true)
    }

    suspend fun hasMeasurementOn(date: LocalDate): Boolean =
        measurementDao.getByDate(date.toEpochDay()) != null

    fun computeTrend(
        measurements: List<BodyMeasurementModel>,
        days: Int,
        today: LocalDate = LocalDate.now(),
    ): Pair<List<WeightDataPoint>, WeightTrendStats?> {
        val filtered = if (days > 0) {
            val from = today.minusDays(days.toLong())
            measurements.filter { !it.date.isBefore(from) }
        } else {
            measurements
        }.sortedBy { it.date }

        if (filtered.isEmpty()) return emptyList<WeightDataPoint>() to null
        val points = filtered.map { WeightDataPoint(it.date, it.weightKg) }
        val start = points.first().weightKg
        val current = points.last().weightKg
        return points to WeightTrendStats(
            currentWeight = current,
            startWeight = start,
            deltaKg = current - start,
            minWeight = points.minOf { it.weightKg },
            maxWeight = points.maxOf { it.weightKg },
            count = points.size,
        )
    }
}
