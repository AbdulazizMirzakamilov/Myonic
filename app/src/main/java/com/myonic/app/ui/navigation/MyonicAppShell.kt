package com.myonic.app.ui.navigation

import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.myonic.app.ui.screens.exercises.ExerciseDetailScreen
import com.myonic.app.ui.screens.exercises.ExerciseEditScreen
import com.myonic.app.ui.screens.exercises.ExercisesScreen
import com.myonic.app.ui.screens.profile.OneRepMaxScreen
import com.myonic.app.ui.screens.profile.ProfileEditScreen
import com.myonic.app.ui.screens.profile.ProfileScreen
import com.myonic.app.ui.screens.profile.SettingsScreen
import com.myonic.app.ui.screens.programs.ProgramEditScreen
import com.myonic.app.ui.screens.programs.ProgramExerciseEditScreen
import com.myonic.app.ui.screens.programs.ProgramsScreen
import com.myonic.app.ui.screens.programs.TexasMethodScreen
import com.myonic.app.ui.screens.programs.WorkoutEditScreen
import com.myonic.app.ui.screens.progress.AnalyticsChartsScreen
import com.myonic.app.ui.screens.progress.BodyMeasurementEditScreen
import com.myonic.app.ui.screens.progress.BodyMeasurementsScreen
import com.myonic.app.ui.screens.progress.GoalEditScreen
import com.myonic.app.ui.screens.progress.GoalsScreen
import com.myonic.app.ui.screens.progress.HistoryScreen
import com.myonic.app.ui.screens.progress.PersonalRecordsScreen
import com.myonic.app.ui.screens.progress.ProgressDashboardScreen
import com.myonic.app.ui.screens.schedule.ScheduleScreen
import com.myonic.app.ui.screens.workout.ActiveWorkoutScreen
import com.myonic.app.ui.screens.workout.SessionDetailScreen

@Composable
fun MyonicAppShell(
    bannerState: ActiveWorkoutBannerState?,
    onSkipRest: () -> Unit,
) {
    val navController = rememberNavController()
    val backStack by navController.currentBackStackEntryAsState()
    val dest = backStack?.destination

    val currentTab: BottomTab? = when {
        dest?.hasRoute<MyonicRoute.Schedule>() == true -> BottomTab.SCHEDULE
        dest?.hasRoute<MyonicRoute.Progress>() == true -> BottomTab.PROGRESS
        dest?.hasRoute<MyonicRoute.Programs>() == true -> BottomTab.PROGRAMS
        dest?.hasRoute<MyonicRoute.Profile>() == true -> BottomTab.PROFILE
        else -> null
    }
    val showDock = currentTab != null
    val bottomClearance = if (bannerState != null) 172.dp else 96.dp

    fun switchTab(tab: BottomTab) {
        navController.navigate(tab.route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        NavHost(
            navController = navController,
            startDestination = MyonicRoute.Schedule,
            enterTransition = { fadeIn(tween(190)) },
            exitTransition = { fadeOut(tween(140)) },
            popEnterTransition = { fadeIn(tween(190)) },
            popExitTransition = { fadeOut(tween(140)) },
        ) {
            composable<MyonicRoute.Schedule> {
                ScheduleScreen(
                    contentBottomPadding = bottomClearance,
                    onOpenActiveWorkout = { id -> navController.navigate(MyonicRoute.ActiveWorkout(id)) },
                    onOpenSessionDetail = { id -> navController.navigate(MyonicRoute.SessionDetail(id)) },
                )
            }

            composable<MyonicRoute.Progress> {
                ProgressDashboardScreen(
                    contentBottomPadding = bottomClearance,
                    onOpenHistory = { navController.navigate(MyonicRoute.History) },
                    onOpenCharts = { navController.navigate(MyonicRoute.AnalyticsCharts) },
                    onOpenPersonalRecords = { navController.navigate(MyonicRoute.PersonalRecords) },
                    onOpenGoals = { navController.navigate(MyonicRoute.Goals) },
                    onAddGoal = { navController.navigate(MyonicRoute.GoalEdit(0L)) },
                    onOpenMeasurements = { navController.navigate(MyonicRoute.BodyMeasurements) },
                    onAddMeasurement = { navController.navigate(MyonicRoute.BodyMeasurementEdit(0L)) },
                )
            }

            composable<MyonicRoute.Programs> {
                ProgramsScreen(
                    contentBottomPadding = bottomClearance,
                    onOpenExercises = { navController.navigate(MyonicRoute.Exercises) },
                    onCreateProgram = { navController.navigate(MyonicRoute.ProgramEdit(0L)) },
                    onEditProgram = { id -> navController.navigate(MyonicRoute.ProgramEdit(id)) },
                    onEditWorkout = { pId, wId -> navController.navigate(MyonicRoute.WorkoutEdit(pId, wId)) },
                    onOpenTexasMethod = { pId -> navController.navigate(MyonicRoute.TexasMethod(pId)) },
                    onOpenActiveWorkout = { id -> navController.navigate(MyonicRoute.ActiveWorkout(id)) },
                )
            }

            composable<MyonicRoute.Profile> {
                ProfileScreen(
                    contentBottomPadding = bottomClearance,
                    onEditProfile = { navController.navigate(MyonicRoute.ProfileEdit) },
                    onOpenHistory = { navController.navigate(MyonicRoute.History) },
                    onOpenPersonalRecords = { navController.navigate(MyonicRoute.PersonalRecords) },
                    onOpenPrograms = { switchTab(BottomTab.PROGRAMS) },
                    onOpenOneRepMax = { navController.navigate(MyonicRoute.OneRepMax) },
                    onOpenSettings = { navController.navigate(MyonicRoute.Settings) },
                )
            }

            composable<MyonicRoute.ActiveWorkout>(
                enterTransition = { slideInVertically(tween(260)) { it / 4 } + fadeIn(tween(200)) },
                popExitTransition = { slideOutVertically(tween(220)) { it / 4 } + fadeOut(tween(180)) },
            ) {
                ActiveWorkoutScreen(
                    onBack = { navController.popBackStack() },
                    onOpenExercise = { exId -> navController.navigate(MyonicRoute.ExerciseDetail(exId)) },
                    onFinishedToSummary = { sId ->
                        navController.navigate(MyonicRoute.SessionDetail(sId)) {
                            popUpTo<MyonicRoute.ActiveWorkout> { inclusive = true }
                        }
                    },
                )
            }

            composable<MyonicRoute.SessionDetail> {
                SessionDetailScreen(
                    onBack = { navController.popBackStack() },
                    onOpenExercise = { exId -> navController.navigate(MyonicRoute.ExerciseDetail(exId)) },
                )
            }

            composable<MyonicRoute.History> {
                HistoryScreen(
                    onBack = { navController.popBackStack() },
                    onOpenSession = { sId -> navController.navigate(MyonicRoute.SessionDetail(sId)) },
                )
            }

            composable<MyonicRoute.AnalyticsCharts> {
                AnalyticsChartsScreen(onBack = { navController.popBackStack() })
            }

            composable<MyonicRoute.PersonalRecords> {
                PersonalRecordsScreen(
                    onBack = { navController.popBackStack() },
                    onOpenExercise = { exId -> navController.navigate(MyonicRoute.ExerciseDetail(exId)) },
                )
            }

            composable<MyonicRoute.Goals> {
                GoalsScreen(
                    onBack = { navController.popBackStack() },
                    onCreateGoal = { navController.navigate(MyonicRoute.GoalEdit(0L)) },
                    onEditGoal = { id -> navController.navigate(MyonicRoute.GoalEdit(id)) },
                )
            }

            composable<MyonicRoute.GoalEdit> {
                GoalEditScreen(onBack = { navController.popBackStack() })
            }

            composable<MyonicRoute.BodyMeasurements> {
                BodyMeasurementsScreen(
                    onBack = { navController.popBackStack() },
                    onAdd = { navController.navigate(MyonicRoute.BodyMeasurementEdit(0L)) },
                    onEdit = { id -> navController.navigate(MyonicRoute.BodyMeasurementEdit(id)) },
                )
            }

            composable<MyonicRoute.BodyMeasurementEdit> {
                BodyMeasurementEditScreen(onBack = { navController.popBackStack() })
            }

            composable<MyonicRoute.ProgramEdit> {
                ProgramEditScreen(onBack = { navController.popBackStack() })
            }

            composable<MyonicRoute.WorkoutEdit> {
                WorkoutEditScreen(
                    onBack = { navController.popBackStack() },
                    onEditExercise = { wId, eId, peId ->
                        navController.navigate(MyonicRoute.ProgramExerciseEdit(wId, eId, peId))
                    },
                )
            }

            composable<MyonicRoute.ProgramExerciseEdit> {
                ProgramExerciseEditScreen(onBack = { navController.popBackStack() })
            }

            composable<MyonicRoute.TexasMethod> {
                TexasMethodScreen(onBack = { navController.popBackStack() })
            }

            composable<MyonicRoute.Exercises> {
                ExercisesScreen(
                    onBack = { navController.popBackStack() },
                    onOpenExercise = { exId -> navController.navigate(MyonicRoute.ExerciseDetail(exId)) },
                    onCreateExercise = { navController.navigate(MyonicRoute.ExerciseEdit(0L)) },
                )
            }

            composable<MyonicRoute.ExerciseDetail> {
                ExerciseDetailScreen(
                    onBack = { navController.popBackStack() },
                    onEdit = { exId -> navController.navigate(MyonicRoute.ExerciseEdit(exId)) },
                    onOpenSession = { sId -> navController.navigate(MyonicRoute.SessionDetail(sId)) },
                )
            }

            composable<MyonicRoute.ExerciseEdit> {
                ExerciseEditScreen(
                    onBack = { navController.popBackStack() },
                    onDeleted = {
                        navController.popBackStack<MyonicRoute.Exercises>(inclusive = false)
                    },
                )
            }

            composable<MyonicRoute.ProfileEdit> {
                ProfileEditScreen(
                    onBack = { navController.popBackStack() },
                    onOpenMeasurements = { navController.navigate(MyonicRoute.BodyMeasurements) },
                )
            }

            composable<MyonicRoute.OneRepMax> {
                OneRepMaxScreen(onBack = { navController.popBackStack() })
            }

            composable<MyonicRoute.Settings> {
                SettingsScreen(onBack = { navController.popBackStack() })
            }
        }

        // Persistent floating ActiveWorkoutMiniPill + FloatingBottomDock (PixelPlayer vibe)
        if (showDock) {
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ActiveWorkoutMiniPill(
                    state = bannerState,
                    onOpenWorkout = { id -> navController.navigate(MyonicRoute.ActiveWorkout(id)) },
                    onSkipRest = onSkipRest,
                )
                FloatingBottomDock(
                    selectedTab = currentTab,
                    onTabSelected = ::switchTab,
                )
            }
        }
    }
}
