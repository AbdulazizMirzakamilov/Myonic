package com.myonic.app.ui.navigation

import kotlinx.serialization.Serializable

sealed interface MyonicRoute {
    // Root bottom-dock tabs
    @Serializable data object Schedule : MyonicRoute
    @Serializable data object Progress : MyonicRoute
    @Serializable data object Programs : MyonicRoute
    @Serializable data object Profile : MyonicRoute

    // Workout flow
    @Serializable data class ActiveWorkout(val sessionId: Long) : MyonicRoute
    @Serializable data class SessionDetail(val sessionId: Long) : MyonicRoute

    // Progress sub-screens
    @Serializable data object History : MyonicRoute
    @Serializable data object AnalyticsCharts : MyonicRoute
    @Serializable data object PersonalRecords : MyonicRoute
    @Serializable data object Goals : MyonicRoute
    @Serializable data class GoalEdit(val goalId: Long = 0L) : MyonicRoute
    @Serializable data object BodyMeasurements : MyonicRoute
    @Serializable data class BodyMeasurementEdit(val measurementId: Long = 0L) : MyonicRoute

    // Programs & exercises
    @Serializable data class ProgramEdit(val programId: Long = 0L) : MyonicRoute
    @Serializable data class WorkoutEdit(val programId: Long, val workoutId: Long = 0L) : MyonicRoute
    @Serializable data class ProgramExerciseEdit(
        val workoutId: Long,
        val exerciseId: Long,
        val programExerciseId: Long = 0L,
    ) : MyonicRoute
    @Serializable data class TexasMethod(val programId: Long = 0L) : MyonicRoute
    @Serializable data object Exercises : MyonicRoute
    @Serializable data class ExerciseDetail(val exerciseId: Long) : MyonicRoute
    @Serializable data class ExerciseEdit(val exerciseId: Long = 0L) : MyonicRoute

    // Profile & settings
    @Serializable data object ProfileEdit : MyonicRoute
    @Serializable data object OneRepMax : MyonicRoute
    @Serializable data object Settings : MyonicRoute
}
