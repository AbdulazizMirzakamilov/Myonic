package com.myonic.app.data.backup

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.room.withTransaction
import com.myonic.app.R
import com.myonic.app.core.i18n.AppStrings
import com.myonic.app.core.share.ProgramQrCodec
import com.myonic.app.data.local.MyonicDatabase
import com.myonic.app.data.local.entity.ExerciseEntity
import com.myonic.app.data.local.entity.ProgramCycleEntity
import com.myonic.app.data.local.entity.ProgramExerciseEntity
import com.myonic.app.data.local.entity.ProgramWorkoutEntity
import com.myonic.app.data.local.entity.TrainingProgramEntity
import com.myonic.app.data.repository.normalizeKey
import com.myonic.app.domain.model.ProgramCycleModel
import com.myonic.app.domain.model.WorkoutSessionFull
import com.myonic.app.domain.program.TexasMethodEngine
import com.myonic.app.domain.program.TexasMethodOptions
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.ByteArrayOutputStream
import java.io.File
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

@Serializable
data class MyonicProgramShareRoot(
    val kind: String = "MyonicProgram",
    val schemaVersion: Int = 1,
    val exportedAtMillis: Long,
    val program: SharedProgramDto,
)

@Serializable
data class SharedProgramDto(
    val name: String,
    val description: String = "",
    val cycle: SharedProgramCycleDto? = null,
    val workouts: List<SharedProgramWorkoutDto> = emptyList(),
)

@Serializable
data class SharedProgramCycleDto(
    val cycleType: String,
    val currentWeekIndex: Int = 1,
    val totalWeeks: Int = 12,
    val configJson: String = "",
)

@Serializable
data class SharedProgramWorkoutDto(
    val name: String,
    val orderIndex: Int,
    val defaultDayOfWeek: Int? = null,
    val exercises: List<SharedProgramExerciseDto> = emptyList(),
)

@Serializable
data class SharedProgramExerciseDto(
    val exerciseName: String,
    val exerciseType: Int = 0,
    val muscleGroup: Int = 0,
    val secondaryMuscleGroup: Int? = null,
    val orderIndex: Int,
    val sets: Int,
    val reps: Int,
    val repsMax: Int? = null,
    val weight: Double? = null,
    val rpe: Double? = null,
    val rpeMax: Double? = null,
    val restSeconds: Int? = null,
    val notes: String = "",
)

/**
 * Exports / imports a single training program as a standalone JSON file so friends
 * can exchange programs without overwriting workout history, PRs, goals, or other programs.
 */
@Singleton
class ProgramShareManager @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val db: MyonicDatabase,
    private val appStrings: AppStrings,
) {
    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val compactJson = Json {
        prettyPrint = false
        ignoreUnknownKeys = true
        encodeDefaults = false
    }

    data class QrExportResult(
        val title: String,
        val payload: String,
        val fitsInQr: Boolean,
    )

    suspend fun exportProgramQrPayload(programId: Long): QrExportResult = withContext(Dispatchers.IO) {
        val root = buildShareRoot(programId).copy(exportedAtMillis = 0L)
        val encoded = compactJson.encodeToString(MyonicProgramShareRoot.serializer(), root)
        val payload = ProgramQrCodec.encodeToQrPayload(encoded)
        QrExportResult(
            title = root.program.name,
            payload = payload,
            fitsInQr = ProgramQrCodec.fitsInQr(payload),
        )
    }

    suspend fun exportWorkoutQrPayload(programWorkoutId: Long): QrExportResult = withContext(Dispatchers.IO) {
        val root = buildWorkoutShareRoot(programWorkoutId)
        val encoded = compactJson.encodeToString(MyonicProgramShareRoot.serializer(), root)
        val payload = ProgramQrCodec.encodeToQrPayload(encoded)
        QrExportResult(
            title = root.program.name,
            payload = payload,
            fitsInQr = ProgramQrCodec.fitsInQr(payload),
        )
    }

    suspend fun exportSessionQrPayload(session: WorkoutSessionFull): QrExportResult = withContext(Dispatchers.IO) {
        val exById = db.exerciseDao().getAll().associateBy { it.id }
        val exercises = session.exercises
            .filter { !it.isSkipped }
            .sortedBy { it.order }
            .mapIndexed { idx, ex ->
                val entity = exById[ex.exerciseId]
                val setsCount = ex.sets.size.takeIf { it > 0 } ?: (ex.plannedSets ?: 1)
                val firstSet = ex.sets.firstOrNull()
                val reps = firstSet?.reps ?: (ex.plannedReps ?: 1)
                val weight = ex.sets.maxOfOrNull { it.weight }?.takeIf { it > 0.0 } ?: ex.plannedWeight
                SharedProgramExerciseDto(
                    exerciseName = ex.exerciseName,
                    exerciseType = entity?.type ?: 0,
                    muscleGroup = entity?.muscleGroup ?: ex.muscleGroup.dbValue,
                    secondaryMuscleGroup = entity?.secondaryMuscleGroup,
                    orderIndex = idx + 1,
                    sets = setsCount.coerceAtLeast(1),
                    reps = reps.coerceAtLeast(1),
                    repsMax = ex.plannedRepsMax,
                    weight = weight,
                    rpe = ex.plannedRpe,
                    rpeMax = ex.plannedRpeMaxDouble,
                    restSeconds = ex.plannedRestSeconds,
                    notes = ex.notes,
                )
            }
        val title = session.title.trim().ifBlank { appStrings.get(R.string.dom_free_workout) }
        val root = MyonicProgramShareRoot(
            exportedAtMillis = 0L,
            program = SharedProgramDto(
                name = title,
                description = session.comment.trim(),
                workouts = listOf(
                    SharedProgramWorkoutDto(
                        name = title,
                        orderIndex = 1,
                        exercises = exercises,
                    )
                ),
            ),
        )
        val encoded = compactJson.encodeToString(MyonicProgramShareRoot.serializer(), root)
        val payload = ProgramQrCodec.encodeToQrPayload(encoded)
        QrExportResult(
            title = title,
            payload = payload,
            fitsInQr = ProgramQrCodec.fitsInQr(payload),
        )
    }

    suspend fun importProgramFromQrPayload(rawPayload: String): Pair<Long, String> = withContext(Dispatchers.IO) {
        val text = runCatching {
            ProgramQrCodec.decodeFromQrPayload(rawPayload)
        }.getOrElse {
            throw IllegalArgumentException(appStrings.get(R.string.dom_prog_share_err_format))
        }
        importProgramJsonText(text)
    }

    suspend fun exportProgramToShareFile(programId: Long): File = withContext(Dispatchers.IO) {
        val root = buildShareRoot(programId)
        val encoded = json.encodeToString(MyonicProgramShareRoot.serializer(), root)
        val exportsDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val safeSlug = root.program.name
            .lowercase()
            .replace(Regex("[^a-zа-яё0-9]+"), "_")
            .trim('_')
            .take(40)
            .ifBlank { "program" }
        val target = File(exportsDir, "myonic_program_${safeSlug}.json")
        target.writeText(encoded, Charsets.UTF_8)
        target
    }

    suspend fun shareProgramFile(activityContext: Context, programId: Long) {
        val file = exportProgramToShareFile(programId)
        val uri = FileProvider.getUriForFile(
            activityContext,
            "${activityContext.packageName}.fileprovider",
            file,
        )
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "application/json"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        activityContext.startActivity(Intent.createChooser(send, appStrings.get(R.string.dom_prog_share_chooser)))
    }

    suspend fun importProgramFromUri(uri: Uri): Pair<Long, String> = withContext(Dispatchers.IO) {
        val maxBytes = 4 * 1024 * 1024 // 4 MB safety limit
        val text = context.contentResolver.openInputStream(uri)?.use { input ->
            val buf = ByteArray(8 * 1024)
            val out = ByteArrayOutputStream()
            var total = 0
            while (true) {
                val read = input.read(buf)
                if (read <= 0) break
                total += read
                require(total <= maxBytes) { appStrings.get(R.string.dom_prog_share_err_too_large) }
                out.write(buf, 0, read)
            }
            out.toString(Charsets.UTF_8.name())
        } ?: error(appStrings.get(R.string.dom_prog_share_err_read))

        importProgramJsonText(text)
    }

    suspend fun importProgramJsonText(text: String): Pair<Long, String> = withContext(Dispatchers.IO) {
        val root = runCatching {
            json.decodeFromString(MyonicProgramShareRoot.serializer(), text)
        }.getOrElse {
            throw IllegalArgumentException(appStrings.get(R.string.dom_prog_share_err_format))
        }
        require(root.kind == "MyonicProgram") { appStrings.get(R.string.dom_prog_share_err_not_program) }
        require(root.schemaVersion == 1) { appStrings.get(R.string.dom_prog_share_err_version, root.schemaVersion) }
        val pDto = root.program
        require(pDto.name.isNotBlank()) { appStrings.get(R.string.dom_prog_share_err_no_name) }

        db.withTransaction {
            val programDao = db.programDao()
            val exerciseDao = db.exerciseDao()

            val existingNames = programDao.getActivePrograms().map { it.name.normalizeKey() }.toSet()
            val baseName = pDto.name.trim()
            val uniqueName = if (baseName.normalizeKey() !in existingNames) {
                baseName
            } else {
                var n = 2
                while ("$baseName ($n)".normalizeKey() in existingNames) n++
                "$baseName ($n)"
            }

            val hasPrimary = programDao.getPrimaryProgram() != null
            val newProgramId = programDao.insertProgram(
                TrainingProgramEntity(
                    name = uniqueName,
                    description = pDto.description.trim(),
                    isArchived = false,
                    isActive = !hasPrimary,
                    createdAtEpochDay = LocalDate.now().toEpochDay(),
                )
            )

            val allExercises = exerciseDao.getAllActive().associateBy { it.name.normalizeKey() }.toMutableMap()
            suspend fun resolveExerciseId(ex: SharedProgramExerciseDto): Long {
                val key = ex.exerciseName.normalizeKey()
                allExercises[key]?.let { return it.id }
                val newEx = ExerciseEntity(
                    name = ex.exerciseName.trim().ifBlank { appStrings.get(R.string.dom_default_exercise) },
                    type = ex.exerciseType,
                    muscleGroup = ex.muscleGroup,
                    secondaryMuscleGroup = ex.secondaryMuscleGroup,
                    isCustom = true,
                    isArchived = false,
                )
                val insertedId = exerciseDao.insert(newEx)
                allExercises[key] = newEx.copy(id = insertedId)
                return insertedId
            }

            pDto.workouts.sortedBy { it.orderIndex }.forEachIndexed { wIdx, wDto ->
                val newWorkoutId = programDao.insertWorkout(
                    ProgramWorkoutEntity(
                        programId = newProgramId,
                        name = wDto.name.trim().ifBlank { appStrings.get(R.string.dom_default_day, wIdx + 1) },
                        orderIndex = wIdx + 1,
                        defaultDayOfWeek = wDto.defaultDayOfWeek?.takeIf { it in 1..7 },
                    )
                )
                val peEntities = wDto.exercises.sortedBy { it.orderIndex }.mapIndexed { eIdx, exDto ->
                    ProgramExerciseEntity(
                        programWorkoutId = newWorkoutId,
                        exerciseId = resolveExerciseId(exDto),
                        orderIndex = eIdx + 1,
                        sets = exDto.sets.coerceAtLeast(1),
                        reps = exDto.reps.coerceAtLeast(1),
                        repsMax = exDto.repsMax?.takeIf { it > exDto.reps },
                        weight = exDto.weight?.takeIf { it.isFinite() && it >= 0.0 },
                        rpe = exDto.rpe?.takeIf { it.isFinite() && it in 5.5..10.0 },
                        rpeMax = exDto.rpeMax?.takeIf { it.isFinite() && it in 5.5..10.0 },
                        restSeconds = exDto.restSeconds?.takeIf { it >= 0 },
                        notes = exDto.notes.trim(),
                    )
                }
                if (peEntities.isNotEmpty()) {
                    programDao.insertProgramExercises(peEntities)
                }
            }

            pDto.cycle?.let { c ->
                val sanitizedConfig = if (c.cycleType == ProgramCycleModel.TEXAS_METHOD_TYPE) {
                    val opts = runCatching {
                        json.decodeFromString(TexasMethodOptions.serializer(), c.configJson)
                    }.getOrElse {
                        throw IllegalArgumentException(appStrings.get(R.string.dom_prog_err_cycle_read))
                    }
                    TexasMethodEngine.validate(opts)?.let { throw IllegalArgumentException(it) }
                    json.encodeToString(TexasMethodOptions.serializer(), opts)
                } else {
                    c.configJson
                }
                programDao.upsertCycle(
                    ProgramCycleEntity(
                        programId = newProgramId,
                        cycleType = c.cycleType,
                        currentWeekIndex = c.currentWeekIndex.coerceAtLeast(1),
                        totalWeeks = c.totalWeeks.coerceAtLeast(1),
                        configJson = sanitizedConfig,
                        updatedAtMillis = System.currentTimeMillis(),
                    )
                )
            }

            newProgramId to uniqueName
        }
    }

    private suspend fun buildShareRoot(programId: Long): MyonicProgramShareRoot = db.withTransaction {
        val programDao = db.programDao()
        val exerciseDao = db.exerciseDao()
        val program = programDao.getProgramById(programId) ?: error(appStrings.get(R.string.dom_err_program_not_found))
        val exById = exerciseDao.getAll().associateBy { it.id }
        val workouts = programDao.getWorkoutsForProgram(programId).sortedBy { it.orderIndex }
        val cycle = programDao.getCycleForProgram(programId)

        MyonicProgramShareRoot(
            exportedAtMillis = System.currentTimeMillis(),
            program = SharedProgramDto(
                name = program.name,
                description = program.description,
                cycle = cycle?.let {
                    SharedProgramCycleDto(
                        cycleType = it.cycleType,
                        currentWeekIndex = it.currentWeekIndex,
                        totalWeeks = it.totalWeeks,
                        configJson = it.configJson,
                    )
                },
                workouts = workouts.map { w ->
                    val pExercises = programDao.getExercisesForWorkout(w.id).sortedBy { it.orderIndex }
                    SharedProgramWorkoutDto(
                        name = w.name,
                        orderIndex = w.orderIndex,
                        defaultDayOfWeek = w.defaultDayOfWeek,
                        exercises = pExercises.map { pe ->
                            val ex = exById[pe.exerciseId]
                            SharedProgramExerciseDto(
                                exerciseName = ex?.name ?: appStrings.get(R.string.dom_default_exercise),
                                exerciseType = ex?.type ?: 0,
                                muscleGroup = ex?.muscleGroup ?: 0,
                                secondaryMuscleGroup = ex?.secondaryMuscleGroup,
                                orderIndex = pe.orderIndex,
                                sets = pe.sets,
                                reps = pe.reps,
                                repsMax = pe.repsMax,
                                weight = pe.weight,
                                rpe = pe.rpe,
                                rpeMax = pe.rpeMax,
                                restSeconds = pe.restSeconds,
                                notes = pe.notes,
                            )
                        },
                    )
                },
            ),
        )
    }

    private suspend fun buildWorkoutShareRoot(programWorkoutId: Long): MyonicProgramShareRoot = db.withTransaction {
        val programDao = db.programDao()
        val exerciseDao = db.exerciseDao()
        val workout = programDao.getWorkoutById(programWorkoutId)
            ?: error(appStrings.get(R.string.dom_err_workout_not_found))
        val exById = exerciseDao.getAll().associateBy { it.id }
        val pExercises = programDao.getExercisesForWorkout(workout.id).sortedBy { it.orderIndex }

        MyonicProgramShareRoot(
            exportedAtMillis = 0L,
            program = SharedProgramDto(
                name = workout.name,
                workouts = listOf(
                    SharedProgramWorkoutDto(
                        name = workout.name,
                        orderIndex = 1,
                        defaultDayOfWeek = workout.defaultDayOfWeek,
                        exercises = pExercises.map { pe ->
                            val ex = exById[pe.exerciseId]
                            SharedProgramExerciseDto(
                                exerciseName = ex?.name ?: appStrings.get(R.string.dom_default_exercise),
                                exerciseType = ex?.type ?: 0,
                                muscleGroup = ex?.muscleGroup ?: 0,
                                secondaryMuscleGroup = ex?.secondaryMuscleGroup,
                                orderIndex = pe.orderIndex,
                                sets = pe.sets,
                                reps = pe.reps,
                                repsMax = pe.repsMax,
                                weight = pe.weight,
                                rpe = pe.rpe,
                                rpeMax = pe.rpeMax,
                                restSeconds = pe.restSeconds,
                                notes = pe.notes,
                            )
                        },
                    )
                ),
            ),
        )
    }
}
