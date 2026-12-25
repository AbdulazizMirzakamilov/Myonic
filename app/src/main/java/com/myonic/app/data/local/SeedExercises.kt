package com.myonic.app.data.local

import com.myonic.app.data.local.entity.ExerciseEntity
import com.myonic.app.domain.model.ExerciseType
import com.myonic.app.domain.model.MuscleGroup

/**
 * Exact 26 default exercises matching original Myonic seed data.
 */
object SeedExercises {
    val all: List<ExerciseEntity> = listOf(
        // Chest (6)
        ExerciseEntity(name = "Жим лёжа", type = ExerciseType.COMPOUND.dbValue, muscleGroup = MuscleGroup.CHEST.dbValue, secondaryMuscleGroup = MuscleGroup.TRICEPS.dbValue),
        ExerciseEntity(name = "Жим лёжа на наклонной скамье", type = ExerciseType.COMPOUND.dbValue, muscleGroup = MuscleGroup.CHEST.dbValue, secondaryMuscleGroup = MuscleGroup.SHOULDERS.dbValue),
        ExerciseEntity(name = "Жим гантелей лёжа", type = ExerciseType.COMPOUND.dbValue, muscleGroup = MuscleGroup.CHEST.dbValue, secondaryMuscleGroup = MuscleGroup.TRICEPS.dbValue),
        ExerciseEntity(name = "Отжимания на брусьях", type = ExerciseType.COMPOUND.dbValue, muscleGroup = MuscleGroup.CHEST.dbValue, secondaryMuscleGroup = MuscleGroup.TRICEPS.dbValue),
        ExerciseEntity(name = "Разведение гантелей лёжа", type = ExerciseType.ISOLATION.dbValue, muscleGroup = MuscleGroup.CHEST.dbValue),
        ExerciseEntity(name = "Сведение рук в кроссовере", type = ExerciseType.ISOLATION.dbValue, muscleGroup = MuscleGroup.CHEST.dbValue),
        // Back (5)
        ExerciseEntity(name = "Становая тяга", type = ExerciseType.COMPOUND.dbValue, muscleGroup = MuscleGroup.BACK.dbValue, secondaryMuscleGroup = MuscleGroup.HAMSTRINGS.dbValue),
        ExerciseEntity(name = "Подтягивания", type = ExerciseType.COMPOUND.dbValue, muscleGroup = MuscleGroup.BACK.dbValue, secondaryMuscleGroup = MuscleGroup.BICEPS.dbValue),
        ExerciseEntity(name = "Тяга штанги в наклоне", type = ExerciseType.COMPOUND.dbValue, muscleGroup = MuscleGroup.BACK.dbValue, secondaryMuscleGroup = MuscleGroup.BICEPS.dbValue),
        ExerciseEntity(name = "Тяга верхнего блока", type = ExerciseType.COMPOUND.dbValue, muscleGroup = MuscleGroup.BACK.dbValue, secondaryMuscleGroup = MuscleGroup.BICEPS.dbValue),
        ExerciseEntity(name = "Тяга нижнего блока", type = ExerciseType.COMPOUND.dbValue, muscleGroup = MuscleGroup.BACK.dbValue, secondaryMuscleGroup = MuscleGroup.BICEPS.dbValue),
        // Shoulders (3)
        ExerciseEntity(name = "Жим штанги стоя", type = ExerciseType.COMPOUND.dbValue, muscleGroup = MuscleGroup.SHOULDERS.dbValue, secondaryMuscleGroup = MuscleGroup.TRICEPS.dbValue),
        ExerciseEntity(name = "Махи гантелей в стороны", type = ExerciseType.ISOLATION.dbValue, muscleGroup = MuscleGroup.SHOULDERS.dbValue),
        ExerciseEntity(name = "Разведение гантелей в наклоне", type = ExerciseType.ISOLATION.dbValue, muscleGroup = MuscleGroup.SHOULDERS.dbValue),
        // Biceps (2)
        ExerciseEntity(name = "Подъём штанги на бицепс", type = ExerciseType.ISOLATION.dbValue, muscleGroup = MuscleGroup.BICEPS.dbValue),
        ExerciseEntity(name = "Молотковые сгибания", type = ExerciseType.ISOLATION.dbValue, muscleGroup = MuscleGroup.BICEPS.dbValue, secondaryMuscleGroup = MuscleGroup.FOREARMS.dbValue),
        // Triceps (2)
        ExerciseEntity(name = "Разгибание рук на блоке", type = ExerciseType.ISOLATION.dbValue, muscleGroup = MuscleGroup.TRICEPS.dbValue),
        ExerciseEntity(name = "Французский жим", type = ExerciseType.ISOLATION.dbValue, muscleGroup = MuscleGroup.TRICEPS.dbValue),
        // Quadriceps (5)
        ExerciseEntity(name = "Приседания со штангой", type = ExerciseType.COMPOUND.dbValue, muscleGroup = MuscleGroup.QUADRICEPS.dbValue, secondaryMuscleGroup = MuscleGroup.GLUTES.dbValue),
        ExerciseEntity(name = "Фронтальные приседания", type = ExerciseType.COMPOUND.dbValue, muscleGroup = MuscleGroup.QUADRICEPS.dbValue, secondaryMuscleGroup = MuscleGroup.GLUTES.dbValue),
        ExerciseEntity(name = "Жим ногами", type = ExerciseType.COMPOUND.dbValue, muscleGroup = MuscleGroup.QUADRICEPS.dbValue, secondaryMuscleGroup = MuscleGroup.GLUTES.dbValue),
        ExerciseEntity(name = "Выпады с гантелями", type = ExerciseType.COMPOUND.dbValue, muscleGroup = MuscleGroup.QUADRICEPS.dbValue, secondaryMuscleGroup = MuscleGroup.GLUTES.dbValue),
        ExerciseEntity(name = "Разгибание ног в тренажёре", type = ExerciseType.ISOLATION.dbValue, muscleGroup = MuscleGroup.QUADRICEPS.dbValue),
        // Hamstrings (2)
        ExerciseEntity(name = "Румынская тяга", type = ExerciseType.COMPOUND.dbValue, muscleGroup = MuscleGroup.HAMSTRINGS.dbValue, secondaryMuscleGroup = MuscleGroup.GLUTES.dbValue),
        ExerciseEntity(name = "Сгибание ног лёжа", type = ExerciseType.ISOLATION.dbValue, muscleGroup = MuscleGroup.HAMSTRINGS.dbValue),
        // Calves (1)
        ExerciseEntity(name = "Подъём на носки стоя", type = ExerciseType.ISOLATION.dbValue, muscleGroup = MuscleGroup.CALVES.dbValue),
    )
}
