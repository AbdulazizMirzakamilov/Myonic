package com.myonic.app.ui.navigation

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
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
import kotlinx.coroutines.delay

@Composable
fun MyonicAppShell(
    bannerStateFlow: StateFlow<ActiveWorkoutBannerState?>,
    openSessionRequest: StateFlow<Long?>,
    onConsumeOpenSession: () -> Unit,
    onSkipRest: () -> Unit,
) {
    val navController = rememberNavController()
    val backStack by navController.currentBackStackEntryAsState()
    val dest = backStack?.destination

    val pendingOpenSession by openSessionRequest.collectAsStateWithLifecycle()
    val hasBanner by remember(bannerStateFlow) {
        bannerStateFlow.map { it != null }
    }.collectAsStateWithLifecycle(initialValue = bannerStateFlow.value != null)

    var selectedTabOrdinal by rememberSaveable { mutableIntStateOf(BottomTab.SCHEDULE.ordinal) }
    val currentTab = BottomTab.entries[selectedTabOrdinal.coerceIn(0, BottomTab.entries.lastIndex)]
    var visitedTabs by remember { mutableStateOf(setOf(currentTab)) }

    val showDock = dest == null || dest.hasRoute<MyonicRoute.Schedule>()
    val bottomClearance = if (hasBanner) 172.dp else 96.dp

    LaunchedEffect(pendingOpenSession) {
        val targetId = pendingOpenSession ?: return@LaunchedEffect
        onConsumeOpenSession()
        if (targetId > 0L) {
            navController.navigate(MyonicRoute.ActiveWorkout(targetId)) {
                launchSingleTop = true
            }
        }
    }

    fun switchTab(tab: BottomTab) {
        if (tab !in visitedTabs) {
            visitedTabs = visitedTabs + tab
        }
        selectedTabOrdinal = tab.ordinal
        if (dest?.hasRoute<MyonicRoute.Schedule>() != true) {
            navController.popBackStack<MyonicRoute.Schedule>(inclusive = false)
        }
    }

    // Gently pre-warm remaining root tabs after first paint so switching feels instant without spiking startup frames
    LaunchedEffect(Unit) {
        delay(500L)
        BottomTab.entries.forEach { tab ->
            if (tab !in visitedTabs) {
                visitedTabs = visitedTabs + tab
                delay(180L)
                withFrameNanos { }
            }
        }
    }

    BackHandler(enabled = showDock && currentTab != BottomTab.SCHEDULE) {
        selectedTabOrdinal = BottomTab.SCHEDULE.ordinal
    }

    Box(modifier = Modifier.fillMaxSize()) {
        NavHost(
            navController = navController,
            startDestination = MyonicRoute.Schedule,
            enterTransition = { fadeIn(tween(180)) },
            exitTransition = { fadeOut(tween(120)) },
            popEnterTransition = { fadeIn(tween(180)) },
            popExitTransition = { fadeOut(tween(120)) },
        ) {
            composable<MyonicRoute.Schedule> {
                Box(modifier = Modifier.fillMaxSize()) {
                    KeepAliveTab(tab = BottomTab.SCHEDULE, currentTab = currentTab, visitedTabs = visitedTabs) {
                        ScheduleScreen(
                            contentBottomPadding = bottomClearance,
                            onOpenActiveWorkout = { id -> navController.navigate(MyonicRoute.ActiveWorkout(id)) },
                            onOpenSessionDetail = { id -> navController.navigate(MyonicRoute.SessionDetail(id)) },
                        )
                    }
                    KeepAliveTab(tab = BottomTab.PROGRESS, currentTab = currentTab, visitedTabs = visitedTabs) {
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
                    KeepAliveTab(tab = BottomTab.PROGRAMS, currentTab = currentTab, visitedTabs = visitedTabs) {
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
                    KeepAliveTab(tab = BottomTab.PROFILE, currentTab = currentTab, visitedTabs = visitedTabs) {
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
                }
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
                ProgramEditScreen(
                    onBack = { navController.popBackStack() },
                    onOpenWorkout = { pId, wId ->
                        navController.navigate(MyonicRoute.WorkoutEdit(pId, wId))
                    },
                )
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
                        if (!navController.popBackStack<MyonicRoute.Exercises>(inclusive = false)) {
                            navController.popBackStack()
                            navController.popBackStack()
                        }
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
                ActiveWorkoutBannerSlot(
                    bannerStateFlow = bannerStateFlow,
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

@Composable
private fun ActiveWorkoutBannerSlot(
    bannerStateFlow: StateFlow<ActiveWorkoutBannerState?>,
    onOpenWorkout: (Long) -> Unit,
    onSkipRest: () -> Unit,
) {
    val bannerState by bannerStateFlow.collectAsStateWithLifecycle()
    ActiveWorkoutMiniPill(
        state = bannerState,
        onOpenWorkout = onOpenWorkout,
        onSkipRest = onSkipRest,
    )
}

@Composable
private fun KeepAliveTab(
    tab: BottomTab,
    currentTab: BottomTab,
    visitedTabs: Set<BottomTab>,
    content: @Composable () -> Unit,
) {
    if (tab !in visitedTabs) return
    val isActive = tab == currentTab
    val alphaState = animateFloatAsState(
        targetValue = if (isActive) 1f else 0f,
        animationSpec = tween(durationMillis = if (isActive) 140 else 90),
        label = "tabAlpha_${tab.name}",
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .zIndex(if (isActive) 1f else 0f)
            .graphicsLayer { alpha = alphaState.value }
            .layout { measurable, constraints ->
                val placeable = measurable.measure(constraints)
                layout(placeable.width, placeable.height) {
                    if (isActive || alphaState.value > 0.001f) {
                        placeable.place(0, 0)
                    }
                }
            }
            .then(if (!isActive) Modifier.clearAndSetSemantics {} else Modifier),
    ) {
        content()
    }
}
