package com.myonic.app.di

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import com.myonic.app.data.backup.DataBackupManager
import com.myonic.app.data.local.MyonicDatabase
import com.myonic.app.data.local.SeedExercises
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.io.File
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    private fun applyPendingRestoreIfAny(context: Context) {
        val dbFile = context.getDatabasePath(MyonicDatabase.DB_NAME)
        val pendingFile = File(dbFile.parentFile, "${dbFile.name}${DataBackupManager.PENDING_RESTORE_SUFFIX}")
        if (!pendingFile.exists()) return
        if (!DataBackupManager.validateSqliteFile(pendingFile, maxSchemaVersion = 2)) {
            pendingFile.delete()
            return
        }
        val walFile = File(dbFile.path + "-wal")
        val shmFile = File(dbFile.path + "-shm")
        val rollback = File(dbFile.parentFile, "${dbFile.name}.prerestore")
        runCatching {
            if (dbFile.exists()) {
                dbFile.copyTo(rollback, overwrite = true)
            }
            if (walFile.exists()) walFile.delete()
            if (shmFile.exists()) shmFile.delete()
            if (!pendingFile.renameTo(dbFile)) {
                pendingFile.copyTo(dbFile, overwrite = true)
                pendingFile.delete()
            }
            if (rollback.exists()) rollback.delete()
        }.onFailure {
            if (rollback.exists()) {
                runCatching { rollback.copyTo(dbFile, overwrite = true) }
                rollback.delete()
            }
            if (pendingFile.exists()) pendingFile.delete()
        }
    }

    @Provides
    @Singleton
    fun provideDatabase(
        @ApplicationContext context: Context,
    ): MyonicDatabase {
        applyPendingRestoreIfAny(context)
        return Room.databaseBuilder(
            context,
            MyonicDatabase::class.java,
            MyonicDatabase.DB_NAME,
        )
            .setJournalMode(RoomDatabase.JournalMode.WRITE_AHEAD_LOGGING)
            .addMigrations(MyonicDatabase.MIGRATION_1_2)
            .addCallback(object : RoomDatabase.Callback() {
                override fun onCreate(db: SupportSQLiteDatabase) {
                    super.onCreate(db)
                    db.beginTransaction()
                    try {
                        SeedExercises.all.forEach { ex ->
                            val values = ContentValues().apply {
                                put("name", ex.name)
                                put("description", ex.description)
                                put("type", ex.type)
                                put("muscleGroup", ex.muscleGroup)
                                if (ex.secondaryMuscleGroup != null) {
                                    put("secondaryMuscleGroup", ex.secondaryMuscleGroup)
                                } else {
                                    putNull("secondaryMuscleGroup")
                                }
                                put("notes", ex.notes)
                                put("isCustom", if (ex.isCustom) 1 else 0)
                                put("isArchived", if (ex.isArchived) 1 else 0)
                            }
                            db.insert("exercises", SQLiteDatabase.CONFLICT_ABORT, values)
                        }
                        db.setTransactionSuccessful()
                    } finally {
                        db.endTransaction()
                    }
                }

                override fun onOpen(db: SupportSQLiteDatabase) {
                    super.onOpen(db)
                    db.execSQL("PRAGMA foreign_keys = ON;")
                    db.query("PRAGMA busy_timeout = 5000;").use { it.moveToFirst() }
                }
            })
            .build()
    }

    @Provides fun provideExerciseDao(db: MyonicDatabase) = db.exerciseDao()
    @Provides fun provideProgramDao(db: MyonicDatabase) = db.programDao()
    @Provides fun provideScheduleDao(db: MyonicDatabase) = db.scheduleDao()
    @Provides fun provideSessionDao(db: MyonicDatabase) = db.sessionDao()
    @Provides fun providePersonalRecordDao(db: MyonicDatabase) = db.personalRecordDao()
    @Provides fun provideBodyMeasurementDao(db: MyonicDatabase) = db.bodyMeasurementDao()
    @Provides fun provideGoalDao(db: MyonicDatabase) = db.goalDao()
    @Provides fun provideProfileDao(db: MyonicDatabase) = db.profileDao()
    @Provides fun provideMaintenanceDao(db: MyonicDatabase) = db.maintenanceDao()
}
