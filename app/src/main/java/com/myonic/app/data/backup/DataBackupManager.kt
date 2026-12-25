package com.myonic.app.data.backup

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import androidx.room.withTransaction
import com.myonic.app.R
import com.myonic.app.core.i18n.AppStrings
import com.myonic.app.data.local.MyonicDatabase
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
import com.myonic.app.data.preferences.AppPreferences
import com.myonic.app.data.repository.BodyMeasurementRepository
import com.myonic.app.data.repository.ProfileRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import javax.inject.Inject
import javax.inject.Singleton

@Serializable
data class MyonicBackupRoot(
    val schemaVersion: Int = 1,
    val appName: String = "Myonic",
    val exportedAtMillis: Long,
    val exercises: List<ExerciseDto> = emptyList(),
    val programs: List<TrainingProgramDto> = emptyList(),
    val programWorkouts: List<ProgramWorkoutDto> = emptyList(),
    val programExercises: List<ProgramExerciseDto> = emptyList(),
    val programCycles: List<ProgramCycleDto> = emptyList(),
    val scheduledWorkouts: List<ScheduledWorkoutDto> = emptyList(),
    val workoutSessions: List<WorkoutSessionDto> = emptyList(),
    val workoutExercises: List<WorkoutExerciseDto> = emptyList(),
    val setEntries: List<SetEntryDto> = emptyList(),
    val personalRecords: List<PersonalRecordDto> = emptyList(),
    val bodyMeasurements: List<BodyMeasurementDto> = emptyList(),
    val goals: List<GoalDto> = emptyList(),
    val userProfile: UserProfileDto? = null,
)

@Serializable data class ExerciseDto(val id: Long, val name: String, val description: String = "", val type: Int = 0, val muscleGroup: Int = 0, val secondaryMuscleGroup: Int? = null, val notes: String = "", val isCustom: Boolean = false, val isArchived: Boolean = false)
@Serializable data class TrainingProgramDto(val id: Long, val name: String, val description: String = "", val isArchived: Boolean = false, val isActive: Boolean = false, val createdAtEpochDay: Long = 0L)
@Serializable data class ProgramWorkoutDto(val id: Long, val programId: Long, val name: String, val orderIndex: Int, val defaultDayOfWeek: Int? = null)
@Serializable data class ProgramExerciseDto(val id: Long, val programWorkoutId: Long, val exerciseId: Long, val orderIndex: Int, val sets: Int, val reps: Int, val repsMax: Int? = null, val weight: Double? = null, val rpe: Double? = null, val rpeMax: Double? = null, val restSeconds: Int? = null, val notes: String = "")
@Serializable data class ProgramCycleDto(val id: Long, val programId: Long, val cycleType: String, val currentWeekIndex: Int, val totalWeeks: Int, val configJson: String, val updatedAtMillis: Long)
@Serializable data class ScheduledWorkoutDto(val id: Long, val programWorkoutId: Long, val dateEpochDay: Long, val originalDateEpochDay: Long? = null, val status: Int = 0)
@Serializable data class WorkoutSessionDto(val id: Long, val scheduledWorkoutId: Long? = null, val title: String, val startedAtMillis: Long, val finishedAtMillis: Long? = null, val comment: String = "")
@Serializable data class WorkoutExerciseDto(val id: Long, val workoutSessionId: Long, val exerciseId: Long, val orderIndex: Int, val plannedSets: Int? = null, val plannedReps: Int? = null, val plannedRepsMax: Int? = null, val plannedWeight: Double? = null, val plannedRpe: Double? = null, val plannedRpeMax: Double? = null, val plannedRestSeconds: Int? = null, val isSkipped: Boolean = false, val notes: String = "")
@Serializable data class SetEntryDto(val id: Long, val workoutExerciseId: Long, val setNumber: Int, val weight: Double, val reps: Int, val rpe: Double? = null, val restSeconds: Int? = null, val comment: String = "", val completedAtMillis: Long)
@Serializable data class PersonalRecordDto(val id: Long, val exerciseId: Long, val type: Int, val weight: Double, val reps: Int = 1, val achievedAtMillis: Long, val setEntryId: Long? = null)
@Serializable data class BodyMeasurementDto(val id: Long, val dateEpochDay: Long, val weightKg: Double, val bodyFatPercentage: Double? = null, val neckCm: Double? = null, val chestCm: Double? = null, val waistCm: Double? = null, val hipsCm: Double? = null, val bicepsCm: Double? = null, val thighCm: Double? = null, val calfCm: Double? = null, val notes: String = "", val createdAtMillis: Long)
@Serializable data class GoalDto(val id: Long, val title: String, val type: Int, val exerciseId: Long? = null, val exerciseName: String? = null, val bodyPart: String? = null, val startValue: Double, val targetValue: Double, val currentValue: Double, val targetDateEpochDay: Long? = null, val status: Int = 0, val notes: String = "", val createdAtMillis: Long, val achievedAtMillis: Long? = null)
@Serializable data class UserProfileDto(val name: String = "", val birthDateEpochDay: Long? = null, val heightCm: Double? = null, val updatedAtMillis: Long = 0L)

data class BackupFileInfo(
    val file: File,
    val name: String,
    val sizeBytes: Long,
    val lastModifiedMillis: Long,
)

@Singleton
class DataBackupManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val db: MyonicDatabase,
    private val preferences: AppPreferences,
    private val profileRepository: ProfileRepository,
    private val bodyMeasurementRepository: BodyMeasurementRepository,
    private val appStrings: AppStrings,
) {
    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
    }
    private val stampFmt = DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss")

    fun backupsDir(): File = File(context.filesDir, "backups").apply { mkdirs() }
    fun exportsDir(): File = File(context.cacheDir, "exports").apply { mkdirs() }

    suspend fun getDatabaseSizeBytes(): Long = withContext(Dispatchers.IO) {
        val dbFile = context.getDatabasePath(MyonicDatabase.DB_NAME)
        val walFile = File(dbFile.path + "-wal")
        (if (dbFile.exists()) dbFile.length() else 0L) + (if (walFile.exists()) walFile.length() else 0L)
    }

    suspend fun listLocalBackups(): List<BackupFileInfo> = withContext(Dispatchers.IO) {
        backupsDir().listFiles()
            ?.filter { it.isFile && (it.extension == "json" || it.extension == "db3") }
            ?.sortedByDescending { it.lastModified() }
            ?.map { BackupFileInfo(it, it.name, it.length(), it.lastModified()) }
            .orEmpty()
    }

    suspend fun createJsonBackupFile(): File = withContext(Dispatchers.IO) {
        val payload = buildBackupRoot()
        val encoded = json.encodeToString(MyonicBackupRoot.serializer(), payload)
        val target = File(backupsDir(), "myonic_backup_${LocalDateTime.now().format(stampFmt)}.json")
        val tmp = File(backupsDir(), "${target.name}.tmp")
        tmp.writeText(encoded, Charsets.UTF_8)
        if (!tmp.renameTo(target)) {
            tmp.copyTo(target, overwrite = true)
            tmp.delete()
        }
        target
    }

    suspend fun exportJsonToUri(uri: Uri): Int = withContext(Dispatchers.IO) {
        val payload = buildBackupRoot()
        val encoded = json.encodeToString(MyonicBackupRoot.serializer(), payload)
        val stream = runCatching { context.contentResolver.openOutputStream(uri, "wt") }.getOrNull()
            ?: context.contentResolver.openOutputStream(uri)
            ?: error(appStrings.get(R.string.dom_backup_err_open_write))
        stream.use { out ->
            out.write(encoded.toByteArray(Charsets.UTF_8))
        }
        payload.workoutSessions.size
    }

    suspend fun importJsonFromUri(uri: Uri): Int = withContext(Dispatchers.IO) {
        val maxBytes = 32 * 1024 * 1024 // 32 MB safety limit
        val text = context.contentResolver.openInputStream(uri)?.use { input ->
            val buffer = ByteArray(16 * 1024)
            val out = java.io.ByteArrayOutputStream()
            var total = 0
            while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                total += read
                require(total <= maxBytes) { appStrings.get(R.string.dom_backup_err_too_large) }
                out.write(buffer, 0, read)
            }
            out.toString(Charsets.UTF_8.name())
        } ?: error(appStrings.get(R.string.dom_backup_err_read))
        importJsonText(text)
    }

    suspend fun importJsonFile(file: File): Int = withContext(Dispatchers.IO) {
        val maxBytes = 32L * 1024L * 1024L // 32 MB safety limit
        require(file.exists() && file.length() > 0) { appStrings.get(R.string.dom_backup_err_missing_or_empty) }
        require(file.length() <= maxBytes) { appStrings.get(R.string.dom_backup_err_too_large) }
        importJsonText(file.readText(Charsets.UTF_8))
    }

    private suspend fun importJsonText(text: String): Int {
        val root = runCatching {
            json.decodeFromString(MyonicBackupRoot.serializer(), text)
        }.getOrElse { throw IllegalArgumentException(appStrings.get(R.string.dom_backup_err_format)) }

        require(root.appName == "Myonic") { appStrings.get(R.string.dom_backup_err_not_myonic) }
        require(root.schemaVersion == 1) { appStrings.get(R.string.dom_backup_err_version, root.schemaVersion) }
        require(root.exercises.isNotEmpty()) { appStrings.get(R.string.dom_backup_err_no_exercises) }

        db.withTransaction {
            val m = db.maintenanceDao()
            m.clearPersonalRecords()
            m.clearSetEntries()
            m.clearWorkoutExercises()
            m.clearWorkoutSessions()
            m.clearScheduledWorkouts()
            m.clearProgramExercises()
            m.clearProgramCycles()
            m.clearProgramWorkouts()
            m.clearTrainingPrograms()
            m.clearGoals()
            m.clearBodyMeasurements()
            m.clearUserProfile()
            m.clearAllExercises()

            db.exerciseDao().insertAll(root.exercises.map {
                ExerciseEntity(it.id, it.name, it.description, it.type, it.muscleGroup, it.secondaryMuscleGroup, it.notes, it.isCustom, it.isArchived)
            })
            db.programDao().insertPrograms(root.programs.map {
                TrainingProgramEntity(it.id, it.name, it.description, it.isArchived, it.isActive, it.createdAtEpochDay)
            })
            db.programDao().insertWorkouts(root.programWorkouts.map {
                ProgramWorkoutEntity(it.id, it.programId, it.name, it.orderIndex, it.defaultDayOfWeek)
            })
            db.programDao().insertProgramExercises(root.programExercises.map {
                ProgramExerciseEntity(it.id, it.programWorkoutId, it.exerciseId, it.orderIndex, it.sets, it.reps, it.repsMax, it.weight, it.rpe, it.rpeMax, it.restSeconds, it.notes)
            })
            db.programDao().insertCycles(root.programCycles.map {
                ProgramCycleEntity(it.id, it.programId, it.cycleType, it.currentWeekIndex, it.totalWeeks, it.configJson, it.updatedAtMillis)
            })
            db.scheduleDao().insertAll(root.scheduledWorkouts.map {
                ScheduledWorkoutEntity(it.id, it.programWorkoutId, it.dateEpochDay, it.originalDateEpochDay, it.status)
            })
            db.sessionDao().insertSessions(root.workoutSessions.map {
                WorkoutSessionEntity(it.id, it.scheduledWorkoutId, it.title, it.startedAtMillis, it.finishedAtMillis, it.comment)
            })
            db.sessionDao().insertWorkoutExercises(root.workoutExercises.map {
                WorkoutExerciseEntity(it.id, it.workoutSessionId, it.exerciseId, it.orderIndex, it.plannedSets, it.plannedReps, it.plannedRepsMax, it.plannedWeight, it.plannedRpe, it.plannedRpeMax, it.plannedRestSeconds, it.isSkipped, it.notes)
            })
            db.sessionDao().insertSets(root.setEntries.map {
                SetEntryEntity(it.id, it.workoutExerciseId, it.setNumber, it.weight, it.reps, it.rpe, it.restSeconds, it.comment, it.completedAtMillis)
            })
            db.personalRecordDao().insertAll(root.personalRecords.map {
                PersonalRecordEntity(it.id, it.exerciseId, it.type, it.weight, it.reps, it.achievedAtMillis, it.setEntryId)
            })
            db.bodyMeasurementDao().insertAll(root.bodyMeasurements.map {
                BodyMeasurementEntity(it.id, it.dateEpochDay, it.weightKg, it.bodyFatPercentage, it.neckCm, it.chestCm, it.waistCm, it.hipsCm, it.bicepsCm, it.thighCm, it.calfCm, it.notes, it.createdAtMillis)
            })
            db.goalDao().insertAll(root.goals.map {
                GoalEntity(it.id, it.title, it.type, it.exerciseId, it.exerciseName, it.bodyPart, it.startValue, it.targetValue, it.currentValue, it.targetDateEpochDay, it.status, it.notes, it.createdAtMillis, it.achievedAtMillis)
            })
            root.userProfile?.let { p ->
                db.profileDao().upsert(UserProfileEntity(1L, p.name, p.birthDateEpochDay, p.heightCm, p.updatedAtMillis))
            }
        }
        profileRepository.clearCache()
        bodyMeasurementRepository.clearCache()
        return root.workoutSessions.size
    }

    suspend fun createSqliteSnapshot(): File = withContext(Dispatchers.IO) {
        val target = File(backupsDir(), "myonic_snapshot_${LocalDateTime.now().format(stampFmt)}.db3")
        val tmp = File(backupsDir(), "${target.name}.tmp")
        if (tmp.exists()) tmp.delete()
        val escapedPath = tmp.absolutePath.replace("'", "''")
        db.openHelper.writableDatabase.execSQL("VACUUM INTO '$escapedPath'")
        if (!tmp.renameTo(target)) {
            tmp.copyTo(target, overwrite = true)
            tmp.delete()
        }
        target
    }

    suspend fun verifySqliteBackup(file: File): Boolean = withContext(Dispatchers.IO) {
        validateSqliteFile(file, db.openHelper.readableDatabase.version)
    }

    /**
     * Stages a verified SQLite snapshot for atomic swap on next process startup
     * (avoids closing the live Hilt singleton RoomDatabase while Flows are active).
     */
    suspend fun restoreSqliteSnapshot(sourceFile: File) = withContext(Dispatchers.IO) {
        require(verifySqliteBackup(sourceFile)) { appStrings.get(R.string.dom_backup_err_sqlite_corrupt) }
        val dbFile = context.getDatabasePath(MyonicDatabase.DB_NAME)
        val pendingFile = File(dbFile.parentFile, "${dbFile.name}$PENDING_RESTORE_SUFFIX")
        val tmpPending = File(dbFile.parentFile, "${pendingFile.name}.tmp")
        dbFile.parentFile?.mkdirs()

        try {
            sourceFile.copyTo(tmpPending, overwrite = true)
            require(validateSqliteFile(tmpPending, db.openHelper.readableDatabase.version)) {
                appStrings.get(R.string.dom_backup_err_sqlite_corrupt)
            }
            if (!tmpPending.renameTo(pendingFile)) {
                tmpPending.copyTo(pendingFile, overwrite = true)
                tmpPending.delete()
            }
            preferences.resetUserStateKeepTheme()
        } catch (e: Exception) {
            if (tmpPending.exists()) tmpPending.delete()
            if (pendingFile.exists()) pendingFile.delete()
            throw e
        }
    }

    companion object {
        const val PENDING_RESTORE_SUFFIX = ".pending"

        private val REQUIRED_TABLES = setOf(
            "exercises",
            "training_programs",
            "program_workouts",
            "program_exercises",
            "scheduled_workouts",
            "workout_sessions",
            "workout_exercises",
            "set_entries",
            "personal_records",
            "body_measurements",
            "goals",
            "user_profile",
        )

        fun validateSqliteFile(file: File, maxSchemaVersion: Int): Boolean {
            if (!file.exists() || file.length() < 100L) return false
            val header = ByteArray(16)
            val readCount = file.inputStream().use { it.read(header) }
            if (readCount < 16 || String(header, Charsets.US_ASCII) != "SQLite format 3\u0000") return false
            return runCatching {
                SQLiteDatabase.openDatabase(file.absolutePath, null, SQLiteDatabase.OPEN_READONLY).use { sqlite ->
                    val integrityOk = sqlite.rawQuery("PRAGMA integrity_check", null).use { c ->
                        c.moveToFirst() && c.getString(0) == "ok"
                    }
                    if (!integrityOk) return@use false

                    val version = sqlite.rawQuery("PRAGMA user_version", null).use { c ->
                        if (c.moveToFirst()) c.getInt(0) else 0
                    }
                    if (version !in 1..maxSchemaVersion) return@use false

                    val existingTables = mutableSetOf<String>()
                    sqlite.rawQuery(
                        "SELECT name FROM sqlite_master WHERE type = 'table'",
                        null,
                    ).use { c ->
                        while (c.moveToNext()) {
                            existingTables += c.getString(0)
                        }
                    }
                    REQUIRED_TABLES.all { it in existingTables }
                }
            }.getOrDefault(false)
        }
    }

    suspend fun deleteBackupFile(file: File) = withContext(Dispatchers.IO) {
        if (file.exists()) file.delete()
    }

    suspend fun clearAllUserData(keepDefaultExercises: Boolean = true) = withContext(Dispatchers.IO) {
        db.withTransaction {
            val m = db.maintenanceDao()
            m.clearPersonalRecords()
            m.clearSetEntries()
            m.clearWorkoutExercises()
            m.clearWorkoutSessions()
            m.clearScheduledWorkouts()
            m.clearProgramExercises()
            m.clearProgramCycles()
            m.clearProgramWorkouts()
            m.clearTrainingPrograms()
            m.clearGoals()
            m.clearBodyMeasurements()
            if (keepDefaultExercises) {
                m.clearCustomExercises()
            } else {
                m.clearAllExercises()
                db.exerciseDao().insertAll(SeedExercises.all)
            }
        }
        preferences.resetUserStateKeepTheme()
        profileRepository.clearCache()
        bodyMeasurementRepository.clearCache()
        db.openHelper.writableDatabase.execSQL("VACUUM")
    }

    private suspend fun buildBackupRoot(): MyonicBackupRoot = db.withTransaction {
        MyonicBackupRoot(
            schemaVersion = 1,
            appName = "Myonic",
            exportedAtMillis = System.currentTimeMillis(),
            exercises = db.exerciseDao().getAll().map {
                ExerciseDto(it.id, it.name, it.description, it.type, it.muscleGroup, it.secondaryMuscleGroup, it.notes, it.isCustom, it.isArchived)
            },
            programs = db.programDao().getAllPrograms().map {
                TrainingProgramDto(it.id, it.name, it.description, it.isArchived, it.isActive, it.createdAtEpochDay)
            },
            programWorkouts = db.programDao().getAllWorkouts().map {
                ProgramWorkoutDto(it.id, it.programId, it.name, it.orderIndex, it.defaultDayOfWeek)
            },
            programExercises = db.programDao().getAllProgramExercises().map {
                ProgramExerciseDto(it.id, it.programWorkoutId, it.exerciseId, it.orderIndex, it.sets, it.reps, it.repsMax, it.weight, it.rpe, it.rpeMax, it.restSeconds, it.notes)
            },
            programCycles = db.programDao().getAllCycles().map {
                ProgramCycleDto(it.id, it.programId, it.cycleType, it.currentWeekIndex, it.totalWeeks, it.configJson, it.updatedAtMillis)
            },
            scheduledWorkouts = db.scheduleDao().getAll().map {
                ScheduledWorkoutDto(it.id, it.programWorkoutId, it.dateEpochDay, it.originalDateEpochDay, it.status)
            },
            workoutSessions = db.sessionDao().getAllSessions().map {
                WorkoutSessionDto(it.id, it.scheduledWorkoutId, it.title, it.startedAtMillis, it.finishedAtMillis, it.comment)
            },
            workoutExercises = db.sessionDao().getAllWorkoutExercises().map {
                WorkoutExerciseDto(it.id, it.workoutSessionId, it.exerciseId, it.orderIndex, it.plannedSets, it.plannedReps, it.plannedRepsMax, it.plannedWeight, it.plannedRpe, it.plannedRpeMax, it.plannedRestSeconds, it.isSkipped, it.notes)
            },
            setEntries = db.sessionDao().getAllSets().map {
                SetEntryDto(it.id, it.workoutExerciseId, it.setNumber, it.weight, it.reps, it.rpe, it.restSeconds, it.comment, it.completedAtMillis)
            },
            personalRecords = db.personalRecordDao().getAll().map {
                PersonalRecordDto(it.id, it.exerciseId, it.type, it.weight, it.reps, it.achievedAtMillis, it.setEntryId)
            },
            bodyMeasurements = db.bodyMeasurementDao().getAll().map {
                BodyMeasurementDto(it.id, it.dateEpochDay, it.weightKg, it.bodyFatPercentage, it.neckCm, it.chestCm, it.waistCm, it.hipsCm, it.bicepsCm, it.thighCm, it.calfCm, it.notes, it.createdAtMillis)
            },
            goals = db.goalDao().getAll().map {
                GoalDto(it.id, it.title, it.type, it.exerciseId, it.exerciseName, it.bodyPart, it.startValue, it.targetValue, it.currentValue, it.targetDateEpochDay, it.status, it.notes, it.createdAtMillis, it.achievedAtMillis)
            },
            userProfile = db.profileDao().get()?.let {
                UserProfileDto(it.name, it.birthDateEpochDay, it.heightCm, it.updatedAtMillis)
            },
        )
    }
}
