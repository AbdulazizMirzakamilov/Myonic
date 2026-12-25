package com.myonic.app.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import java.time.LocalDate
import com.myonic.app.data.local.dao.BodyMeasurementDao
import com.myonic.app.data.local.dao.ExerciseDao
import com.myonic.app.data.local.dao.GoalDao
import com.myonic.app.data.local.dao.MaintenanceDao
import com.myonic.app.data.local.dao.PersonalRecordDao
import com.myonic.app.data.local.dao.ProfileDao
import com.myonic.app.data.local.dao.ProgramDao
import com.myonic.app.data.local.dao.ScheduleDao
import com.myonic.app.data.local.dao.SessionDao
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

@Database(
    entities = [
        ExerciseEntity::class,
        TrainingProgramEntity::class,
        ProgramWorkoutEntity::class,
        ProgramExerciseEntity::class,
        ProgramCycleEntity::class,
        ScheduledWorkoutEntity::class,
        WorkoutSessionEntity::class,
        WorkoutExerciseEntity::class,
        SetEntryEntity::class,
        PersonalRecordEntity::class,
        BodyMeasurementEntity::class,
        GoalEntity::class,
        UserProfileEntity::class,
    ],
    version = 2,
    exportSchema = true,
)
abstract class MyonicDatabase : RoomDatabase() {
    abstract fun exerciseDao(): ExerciseDao
    abstract fun programDao(): ProgramDao
    abstract fun scheduleDao(): ScheduleDao
    abstract fun sessionDao(): SessionDao
    abstract fun personalRecordDao(): PersonalRecordDao
    abstract fun bodyMeasurementDao(): BodyMeasurementDao
    abstract fun goalDao(): GoalDao
    abstract fun profileDao(): ProfileDao
    abstract fun maintenanceDao(): MaintenanceDao

    companion object {
        const val DB_NAME = "myonic.db3"

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                val todayEpochDay = LocalDate.now().toEpochDay()
                db.execSQL(
                    "ALTER TABLE training_programs ADD COLUMN createdAtEpochDay INTEGER NOT NULL DEFAULT 0"
                )
                db.execSQL(
                    "UPDATE training_programs SET createdAtEpochDay = ?",
                    arrayOf<Any>(todayEpochDay),
                )
                db.execSQL(
                    """
                    DELETE FROM scheduled_workouts
                    WHERE status = 0
                      AND dateEpochDay < ?
                      AND id NOT IN (
                          SELECT scheduledWorkoutId FROM workout_sessions
                          WHERE scheduledWorkoutId IS NOT NULL
                      )
                    """.trimIndent(),
                    arrayOf<Any>(todayEpochDay),
                )
            }
        }
    }
}
