package com.myonic.app.data.repository

import androidx.room.withTransaction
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
) {
    fun observeAll(): Flow<List<BodyMeasurementModel>> =
        measurementDao.observeAll().map { list -> list.map { it.toDomain() } }

    fun observeLatest(): Flow<BodyMeasurementModel?> =
        measurementDao.observeLatest().map { it?.toDomain() }

    suspend fun getById(id: Long): BodyMeasurementModel? = measurementDao.getById(id)?.toDomain()

    suspend fun getLatest(): BodyMeasurementModel? = measurementDao.getLatest()?.toDomain()

    suspend fun save(model: BodyMeasurementModel): Long {
        require(model.weightKg.isFinite() && model.weightKg in 20.0..350.0) {
            "Вес должен быть от 20 до 350 кг"
        }
        val id = db.withTransaction {
            val entity = BodyMeasurementEntity(
                id = model.id,
                dateEpochDay = model.date.toEpochDay(),
                weightKg = model.weightKg,
                bodyFatPercentage = model.bodyFatPercentage?.takeIf { it in 1.0..70.0 },
                neckCm = model.neckCm?.takeIf { it > 0 },
                chestCm = model.chestCm?.takeIf { it > 0 },
                waistCm = model.waistCm?.takeIf { it > 0 },
                hipsCm = model.hipsCm?.takeIf { it > 0 },
                bicepsCm = model.bicepsCm?.takeIf { it > 0 },
                thighCm = model.thighCm?.takeIf { it > 0 },
                calfCm = model.calfCm?.takeIf { it > 0 },
                notes = model.notes.trim(),
                createdAtMillis = if (model.createdAtEpochMillis > 0L) model.createdAtEpochMillis else System.currentTimeMillis(),
            )
            if (model.id == 0L) measurementDao.insert(entity) else {
                measurementDao.update(entity)
                model.id
            }
        }
        goalSync.syncAfterMeasurementMutation(revertAchievedIfUnmet = true)
        return id
    }

    suspend fun recordWeightForToday(weightKg: Double) {
        require(weightKg.isFinite() && weightKg in 20.0..350.0) {
            "Вес должен быть от 20 до 350 кг"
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
        goalSync.syncAfterMeasurementMutation(revertAchievedIfUnmet = true)
    }

    suspend fun delete(id: Long) {
        db.withTransaction { measurementDao.deleteById(id) }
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
