package com.myonic.app.data.repository

import androidx.room.withTransaction
import com.myonic.app.R
import com.myonic.app.core.i18n.AppStrings
import com.myonic.app.data.local.MyonicDatabase
import com.myonic.app.data.local.dao.ProfileDao
import com.myonic.app.data.local.entity.UserProfileEntity
import com.myonic.app.domain.model.UserProfileModel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ProfileRepository @Inject constructor(
    private val db: MyonicDatabase,
    private val profileDao: ProfileDao,
    private val measurementRepo: BodyMeasurementRepository,
    private val appStrings: AppStrings,
) {
    @Volatile
    var cached: UserProfileModel? = null
        private set

    fun clearCache() {
        cached = null
    }

    fun observe(): Flow<UserProfileModel> =
        profileDao.observe().map { (it?.toDomain() ?: UserProfileModel()).also { p -> cached = p } }

    suspend fun get(): UserProfileModel =
        (profileDao.get()?.toDomain() ?: UserProfileModel()).also { cached = it }

    suspend fun save(
        name: String,
        birthDate: LocalDate?,
        heightCm: Double?,
        newWeightKg: Double? = null,
    ) {
        val trimmed = name.trim().take(100)
        if (birthDate != null) {
            require(birthDate.year >= UserProfileModel.MIN_BIRTH_YEAR && !birthDate.isAfter(LocalDate.now())) {
                appStrings.get(R.string.dom_profile_err_birthdate)
            }
        }
        if (heightCm != null) {
            require(heightCm.isFinite() && heightCm in UserProfileModel.MIN_HEIGHT_CM..UserProfileModel.MAX_HEIGHT_CM) {
                appStrings.get(R.string.dom_profile_err_height)
            }
        }
        val updatedAt = System.currentTimeMillis()
        db.withTransaction {
            profileDao.upsert(
                UserProfileEntity(
                    id = 1L,
                    name = trimmed,
                    birthDateEpochDay = birthDate?.toEpochDay(),
                    heightCm = heightCm?.let { kotlin.math.round(it * 10.0) / 10.0 },
                    updatedAtMillis = updatedAt,
                )
            )
        }
        cached = UserProfileModel(
            name = trimmed,
            birthDate = birthDate,
            heightCm = heightCm?.let { kotlin.math.round(it * 10.0) / 10.0 },
            updatedAtEpochMillis = updatedAt,
        )
        if (newWeightKg != null && newWeightKg > 0.0) {
            measurementRepo.recordWeightForToday(newWeightKg)
        }
    }
}
