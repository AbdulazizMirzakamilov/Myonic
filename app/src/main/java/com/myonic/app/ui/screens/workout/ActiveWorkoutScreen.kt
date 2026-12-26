package com.myonic.app.ui.screens.workout

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import kotlinx.coroutines.delay
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.myonic.app.R
import com.myonic.app.core.format.Formatters
import com.myonic.app.core.format.RussianPlural
import com.myonic.app.core.haptics.HapticController
import com.myonic.app.core.i18n.AppStrings
import com.myonic.app.core.i18n.ExerciseLocalization
import com.myonic.app.core.notification.MyonicNotificationService
import com.myonic.app.data.preferences.AppPreferences
import com.myonic.app.data.preferences.UserSettings
import com.myonic.app.data.repository.ExerciseRepository
import com.myonic.app.data.repository.ProgramRepository
import com.myonic.app.data.repository.WorkoutSessionRepository
import com.myonic.app.domain.analysis.PlanFactAnalyzer
import com.myonic.app.domain.model.CycleAdvancePrompt
import com.myonic.app.domain.model.ExerciseModel
import com.myonic.app.domain.model.SetEntryModel
import com.myonic.app.domain.model.WorkoutExerciseDetail
import com.myonic.app.domain.model.WorkoutSessionFull
import com.myonic.app.ui.components.ConfirmActionDialog
import com.myonic.app.ui.components.EmptyStateCard
import com.myonic.app.ui.components.LabeledStepSlider
import com.myonic.app.ui.components.MyonicCard
import com.myonic.app.ui.components.StatusBadge
import com.myonic.app.ui.components.StepperField
import com.myonic.app.ui.screens.exercises.ExercisePickerSheet
import com.myonic.app.ui.state.ActiveWorkoutController
import com.myonic.app.ui.state.RestTimerState
import com.myonic.app.ui.theme.MyonicTheme
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed interface ActiveWorkoutEvent {
    data class PrAchieved(val exerciseName: String, val weightKg: Double, val reps: Int) : ActiveWorkoutEvent
    data class Error(val message: String) : ActiveWorkoutEvent
    data class Finished(val sessionId: Long, val cyclePrompt: CycleAdvancePrompt?) : ActiveWorkoutEvent
}

@HiltViewModel
class ActiveWorkoutViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val sessionRepo: WorkoutSessionRepository,
    exerciseRepo: ExerciseRepository,
    private val programRepo: ProgramRepository,
    private val preferences: AppPreferences,
    private val controller: ActiveWorkoutController,
    private val notificationService: MyonicNotificationService,
    private val haptics: HapticController,
    private val appStrings: AppStrings,
) : ViewModel() {
    val sessionId: Long = savedStateHandle.get<Long>("sessionId") ?: 0L

    val session: StateFlow<WorkoutSessionFull?> = sessionRepo.observeSessionFull(sessionId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val allExercises: StateFlow<List<ExerciseModel>> = exerciseRepo.observeActive()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val settings: StateFlow<UserSettings> = preferences.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UserSettings())

    val bannerState = controller.bannerState
    val restTimer: StateFlow<RestTimerState> = controller.restTimer

    private val _events = Channel<ActiveWorkoutEvent>(Channel.BUFFERED)
    val events = _events.receiveAsFlow()

    fun addExercise(exerciseId: Long) {
        viewModelScope.launch {
            runCatching { sessionRepo.addExerciseToSession(sessionId, exerciseId) }
                .onFailure { _events.trySend(ActiveWorkoutEvent.Error(it.message ?: appStrings.get(R.string.wk_err_add_exercise))) }
        }
    }

    fun removeExercise(workoutExerciseId: Long) {
        viewModelScope.launch { sessionRepo.removeExerciseFromSession(workoutExerciseId) }
    }

    fun logSet(
        we: WorkoutExerciseDetail,
        weightKg: Double,
        reps: Int,
        rpe: Double?,
    ) {
        viewModelScope.launch {
            runCatching {
                sessionRepo.addSet(we.id, weightKg, reps, rpe)
            }.onSuccess { result ->
                if (settings.value.restTimerEnabled) {
                    val defaultRest = settings.value.defaultRestSeconds
                    controller.startRestTimer(result.restSecondsSuggested?.takeIf { it > 0 } ?: defaultRest)
                }
                if (result.isPr && settings.value.showPrBadges) {
                    haptics.success()
                    _events.trySend(ActiveWorkoutEvent.PrAchieved(we.exerciseName, weightKg, reps))
                } else {
                    haptics.click()
                }
            }.onFailure {
                _events.trySend(ActiveWorkoutEvent.Error(it.message ?: appStrings.get(R.string.wk_err_check_weight_reps)))
            }
        }
    }

    fun updateSet(
        setId: Long,
        weightKg: Double,
        reps: Int,
        rpe: Double?,
        onDone: () -> Unit,
        onError: (String) -> Unit,
    ) {
        viewModelScope.launch {
            runCatching {
                sessionRepo.updateSet(setId, weightKg, reps, rpe)
            }.onSuccess {
                haptics.click()
                onDone()
            }.onFailure {
                onError(it.message ?: appStrings.get(R.string.wk_err_check_weight_reps))
            }
        }
    }

    fun deleteSet(setId: Long) {
        haptics.tick()
        viewModelScope.launch { sessionRepo.deleteSet(setId) }
    }

    fun adjustRest(delta: Int) {
        haptics.tick()
        controller.adjustRestTimer(delta)
    }

    fun toggleRestPause() {
        haptics.click()
        controller.toggleRestPause()
    }

    fun skipRest() {
        haptics.tick()
        controller.skipRestTimer()
    }

    fun startQuickRest() {
        haptics.click()
        controller.startRestTimer(settings.value.defaultRestSeconds)
    }

    fun finish(comment: String) {
        viewModelScope.launch {
            controller.skipRestTimer()
            runCatching { sessionRepo.finishSession(sessionId, comment) }
                .onSuccess { res ->
                    runCatching { notificationService.syncScheduledReminders() }
                    haptics.success()
                    _events.trySend(ActiveWorkoutEvent.Finished(res.sessionId, res.cyclePrompt))
                }
                .onFailure { _events.trySend(ActiveWorkoutEvent.Error(it.message ?: appStrings.get(R.string.wk_err_finish_workout))) }
        }
    }

    fun advanceCycleWeek(prompt: CycleAdvancePrompt, onDone: () -> Unit) {
        viewModelScope.launch {
            runCatching { programRepo.setCycleWeek(prompt.programId, prompt.nextWeek) }
                .onFailure { err ->
                    _events.trySend(ActiveWorkoutEvent.Error(err.message ?: appStrings.get(R.string.dom_prog_err_cycle_read)))
                }
            onDone()
        }
    }

    fun discard(onDone: () -> Unit) {
        viewModelScope.launch {
            controller.skipRestTimer()
            sessionRepo.discardSession(sessionId)
            runCatching { notificationService.syncScheduledReminders() }
            onDone()
        }
    }
}

@Composable
fun ActiveWorkoutScreen(
    onBack: () -> Unit,
    onOpenExercise: (Long) -> Unit,
    onFinishedToSummary: (Long) -> Unit,
    viewModel: ActiveWorkoutViewModel = hiltViewModel(),
) {
    val session by viewModel.session.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()

    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    var showPicker by remember { mutableStateOf(false) }
    var showFinishDialog by remember { mutableStateOf(false) }
    var showDiscardDialog by remember { mutableStateOf(false) }
    var removingExercise by remember { mutableStateOf<WorkoutExerciseDetail?>(null) }
    var editingSet by remember { mutableStateOf<Pair<WorkoutExerciseDetail, SetEntryModel>?>(null) }
    var pendingCyclePrompt by remember { mutableStateOf<Pair<Long, CycleAdvancePrompt>?>(null) }

    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                is ActiveWorkoutEvent.PrAchieved -> {
                    scope.launch {
                        snackbarHostState.showSnackbar(
                            context.getString(
                                R.string.wk_pr_snackbar,
                                ExerciseLocalization.displayName(context, event.exerciseName),
                                Formatters.weight(event.weightKg),
                                event.reps,
                            )
                        )
                    }
                }
                is ActiveWorkoutEvent.Error -> {
                    scope.launch { snackbarHostState.showSnackbar(event.message) }
                }
                is ActiveWorkoutEvent.Finished -> {
                    if (event.cyclePrompt != null) {
                        pendingCyclePrompt = event.sessionId to event.cyclePrompt
                    } else {
                        onFinishedToSummary(event.sessionId)
                    }
                }
            }
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        containerColor = MaterialTheme.colorScheme.background,
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = innerPadding.calculateTopPadding())
                .consumeWindowInsets(innerPadding)
                .imePadding(),
        ) {
            // Top bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
                    Icon(painterResource(R.drawable.ic_expand_more), contentDescription = stringResource(R.string.action_collapse))
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = session?.title ?: stringResource(R.string.wk_default_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    WorkoutElapsedText(
                        bannerFlow = viewModel.bannerState,
                        sessionId = viewModel.sessionId,
                    )
                }
                Spacer(Modifier.width(12.dp))
                Button(
                    onClick = { showFinishDialog = true },
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                    modifier = Modifier.padding(end = 12.dp),
                ) {
                    Text(
                        text = stringResource(R.string.action_finish),
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            // Live Rest Timer Strip (isolated leaf collector so 1Hz ticks never recompose the list)
            RestTimerSlot(
                enabled = settings.restTimerEnabled,
                restTimerFlow = viewModel.restTimer,
                onAdjust = viewModel::adjustRest,
                onTogglePause = viewModel::toggleRestPause,
                onSkip = viewModel::skipRest,
            )

            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = 8.dp,
                    bottom = innerPadding.calculateBottomPadding() + 36.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item(key = "header_actions", contentType = "actions") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        FilledTonalButton(
                            onClick = { showPicker = true },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(painterResource(R.drawable.ic_add), contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.wk_exercise_fallback))
                        }
                        QuickRestButtonSlot(
                            enabled = settings.restTimerEnabled,
                            restTimerFlow = viewModel.restTimer,
                            onStart = viewModel::startQuickRest,
                        )
                    }
                }

                val weList = session?.exercises.orEmpty()
                if (weList.isEmpty()) {
                    item(key = "empty_state", contentType = "empty") {
                        EmptyStateCard(
                            iconRes = R.drawable.ic_dumbbell,
                            title = stringResource(R.string.wk_empty_title),
                            subtitle = stringResource(R.string.wk_empty_subtitle),
                            actionLabel = stringResource(R.string.wk_pick_exercise),
                            onAction = { showPicker = true },
                        )
                    }
                } else {
                    items(weList, key = { it.id }, contentType = { "exercise_card" }) { we ->
                        ActiveExerciseCard(
                            we = we,
                            weightStep = settings.weightStepKg,
                            showPrBadges = settings.showPrBadges,
                            onLogSet = { w, r, rpe -> viewModel.logSet(we, w, r, rpe) },
                            onEditSet = { s -> editingSet = we to s },
                            onDeleteSet = viewModel::deleteSet,
                            onOpenHistory = { onOpenExercise(we.exerciseId) },
                            onRemoveExercise = {
                                if (we.sets.isNotEmpty()) removingExercise = we
                                else viewModel.removeExercise(we.id)
                            },
                        )
                    }
                }

                item(key = "discard_footer", contentType = "footer") {
                    Spacer(Modifier.height(4.dp))
                    TextButton(
                        onClick = { showDiscardDialog = true },
                        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text(stringResource(R.string.wk_discard_footer)) }
                }
            }
        }
    }

    if (showPicker) {
        val exercises by viewModel.allExercises.collectAsStateWithLifecycle()
        ExercisePickerSheet(
            exercises = exercises,
            onSelect = { ex ->
                showPicker = false
                viewModel.addExercise(ex.id)
            },
            onDismiss = { showPicker = false },
        )
    }

    if (showFinishDialog) {
        var comment by rememberSaveable { mutableStateOf(session?.comment.orEmpty()) }
        AlertDialog(
            onDismissRequest = { showFinishDialog = false },
            title = { Text(stringResource(R.string.wk_finish_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        stringResource(R.string.wk_finish_sets_count, session?.exercises?.sumOf { it.sets.size } ?: 0),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    OutlinedTextField(
                        value = comment,
                        onValueChange = { comment = it },
                        label = { Text(stringResource(R.string.wk_finish_comment_label)) },
                        minLines = 2,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showFinishDialog = false
                        viewModel.finish(comment)
                    },
                    shape = RoundedCornerShape(12.dp),
                ) { Text(stringResource(R.string.action_finish)) }
            },
            dismissButton = { TextButton(onClick = { showFinishDialog = false }) { Text(stringResource(R.string.wk_welcome_continue)) } },
            shape = RoundedCornerShape(24.dp),
        )
    }

    editingSet?.let { (we, setItem) ->
        var editWeightText by rememberSaveable(setItem.id) { mutableStateOf(Formatters.numberCompact(setItem.weight)) }
        var editRepsText by rememberSaveable(setItem.id) { mutableStateOf(setItem.reps.toString()) }
        var editRpe by rememberSaveable(setItem.id) { mutableStateOf(setItem.rpe) }
        var editError by rememberSaveable(setItem.id) { mutableStateOf<String?>(null) }

        AlertDialog(
            onDismissRequest = { editingSet = null },
            title = {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(stringResource(R.string.wk_set_number, setItem.setNumber), style = MaterialTheme.typography.titleLarge)
                    Text(
                        text = ExerciseLocalization.displayName(context, we.exerciseName),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    StepperField(
                        label = stringResource(R.string.wk_weight_kg_label),
                        valueText = editWeightText,
                        onValueChange = { editWeightText = it; editError = null },
                        onDecrement = {
                            val v = ((Formatters.parseDecimal(editWeightText) ?: 0.0) - settings.weightStepKg)
                                .coerceAtLeast(0.0)
                            editWeightText = Formatters.numberCompact(v)
                        },
                        onIncrement = {
                            val v = (Formatters.parseDecimal(editWeightText) ?: 0.0) + settings.weightStepKg
                            editWeightText = Formatters.numberCompact(v)
                        },
                        buttonSize = 44.dp,
                    )
                    StepperField(
                        label = stringResource(R.string.wk_reps_label),
                        valueText = editRepsText,
                        onValueChange = { editRepsText = it.filter(Char::isDigit); editError = null },
                        onDecrement = {
                            editRepsText = ((editRepsText.toIntOrNull() ?: 1) - 1).coerceAtLeast(1).toString()
                        },
                        onIncrement = {
                            editRepsText = ((editRepsText.toIntOrNull() ?: 1) + 1).coerceAtMost(100).toString()
                        },
                        keyboardType = KeyboardType.Number,
                        buttonSize = 44.dp,
                    )
                    LabeledStepSlider(
                        label = stringResource(R.string.wk_rpe_label),
                        valueText = editRpe?.let { Formatters.rpe(it) } ?: stringResource(R.string.wk_no_rpe),
                        value = editRpe?.toFloat() ?: 5.5f,
                        valueRange = 5.5f..10.0f,
                        stepSize = 0.5f,
                        minLabel = stringResource(R.string.action_none),
                        maxLabel = "10",
                        onValueChange = { v ->
                            editRpe = if (v <= 5.55f) null else v.toDouble()
                        },
                    )
                    editError?.let {
                        Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    val trimmedW = editWeightText.trim()
                    val w = if (trimmedW.isEmpty()) 0.0 else Formatters.parseDecimal(trimmedW)
                    val r = editRepsText.toIntOrNull() ?: 0
                    if (w == null || w < 0.0) {
                        editError = context.getString(R.string.wk_err_invalid_weight)
                        return@Button
                    }
                    viewModel.updateSet(
                        setId = setItem.id,
                        weightKg = w,
                        reps = r,
                        rpe = editRpe,
                        onDone = { editingSet = null },
                        onError = { editError = it },
                    )
                }) { Text(stringResource(R.string.action_save)) }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(
                        onClick = {
                            editingSet = null
                            viewModel.deleteSet(setItem.id)
                        },
                        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    ) { Text(stringResource(R.string.action_delete)) }
                    TextButton(onClick = { editingSet = null }) { Text(stringResource(R.string.action_cancel)) }
                }
            },
            shape = RoundedCornerShape(24.dp),
        )
    }

    removingExercise?.let { target ->
        ConfirmActionDialog(
            title = stringResource(R.string.wk_remove_ex_title),
            message = stringResource(
                R.string.wk_remove_ex_msg,
                ExerciseLocalization.displayName(context, target.exerciseName),
                RussianPlural.sets(target.sets.size),
            ),
            confirmLabel = stringResource(R.string.action_delete),
            isDestructive = true,
            onConfirm = {
                removingExercise = null
                viewModel.removeExercise(target.id)
            },
            onDismiss = { removingExercise = null },
        )
    }

    if (showDiscardDialog) {
        ConfirmActionDialog(
            title = stringResource(R.string.wk_discard_title),
            message = stringResource(R.string.wk_discard_msg),
            confirmLabel = stringResource(R.string.action_delete),
            isDestructive = true,
            onConfirm = {
                showDiscardDialog = false
                viewModel.discard(onBack)
            },
            onDismiss = { showDiscardDialog = false },
        )
    }

    pendingCyclePrompt?.let { (finishedId, prompt) ->
        ConfirmActionDialog(
            title = stringResource(R.string.wk_cycle_title, prompt.nextWeek),
            message = stringResource(
                R.string.wk_cycle_msg,
                prompt.currentWeek,
                prompt.programName,
                prompt.nextWeek,
                prompt.totalWeeks,
            ),
            confirmLabel = stringResource(R.string.wk_cycle_confirm, prompt.nextWeek),
            onConfirm = {
                pendingCyclePrompt = null
                viewModel.advanceCycleWeek(prompt) { onFinishedToSummary(finishedId) }
            },
            onDismiss = {
                pendingCyclePrompt = null
                onFinishedToSummary(finishedId)
            },
        )
    }
}

@Composable
private fun WorkoutElapsedText(
    bannerFlow: StateFlow<com.myonic.app.ui.navigation.ActiveWorkoutBannerState?>,
    sessionId: Long,
) {
    val elapsedSeconds by remember(bannerFlow, sessionId) {
        bannerFlow.map { it?.takeIf { s -> s.sessionId == sessionId }?.elapsedSeconds ?: 0L }
            .distinctUntilChanged()
    }.collectAsStateWithLifecycle(initialValue = bannerFlow.value?.takeIf { it.sessionId == sessionId }?.elapsedSeconds ?: 0L)
    Text(
        text = Formatters.durationElapsed(elapsedSeconds),
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.primary,
    )
}

@Composable
private fun RestTimerSlot(
    enabled: Boolean,
    restTimerFlow: StateFlow<RestTimerState>,
    onAdjust: (Int) -> Unit,
    onTogglePause: () -> Unit,
    onSkip: () -> Unit,
) {
    if (!enabled) return
    val restTimer by restTimerFlow.collectAsStateWithLifecycle()
    AnimatedVisibility(visible = restTimer.isRunning) {
        RestTimerCard(
            state = restTimer,
            onAdjust = onAdjust,
            onTogglePause = onTogglePause,
            onSkip = onSkip,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
        )
    }
}

@Composable
private fun QuickRestButtonSlot(
    enabled: Boolean,
    restTimerFlow: StateFlow<RestTimerState>,
    onStart: () -> Unit,
) {
    if (!enabled) return
    val isRunning by remember(restTimerFlow) {
        restTimerFlow.map { it.isRunning }.distinctUntilChanged()
    }.collectAsStateWithLifecycle(initialValue = restTimerFlow.value.isRunning)
    if (!isRunning) {
        OutlinedButton(
            onClick = onStart,
            shape = RoundedCornerShape(14.dp),
        ) {
            Icon(painterResource(R.drawable.ic_timer), contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(stringResource(R.string.wk_rest))
        }
    }
}

@Composable
private fun RestTimerCard(
    state: RestTimerState,
    onAdjust: (Int) -> Unit,
    onTogglePause: () -> Unit,
    onSkip: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val progress = if (state.totalSeconds > 0) {
        (state.remainingSeconds.toFloat() / state.totalSeconds.toFloat()).coerceIn(0f, 1f)
    } else 0f

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.primaryContainer,
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    painterResource(R.drawable.ic_timer),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                )
                Text(
                    text = Formatters.durationElapsed(state.remainingSeconds.toLong()),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = { onAdjust(-15) }) { Text(stringResource(R.string.wk_rest_minus_15)) }
                TextButton(onClick = { onAdjust(+15) }) { Text(stringResource(R.string.wk_rest_plus_15)) }
                FilledTonalIconButton(onClick = onTogglePause, modifier = Modifier.size(48.dp)) {
                    Icon(
                        painterResource(if (state.isPaused) R.drawable.ic_play else R.drawable.ic_pause),
                        contentDescription = stringResource(if (state.isPaused) R.string.action_resume else R.string.action_pause),
                        modifier = Modifier.size(18.dp),
                    )
                }
                IconButton(onClick = onSkip, modifier = Modifier.size(48.dp)) {
                    Icon(painterResource(R.drawable.ic_skip_next), contentDescription = stringResource(R.string.action_skip), modifier = Modifier.size(20.dp))
                }
            }
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier.fillMaxWidth().height(4.dp),
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.2f),
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ActiveExerciseCard(
    we: WorkoutExerciseDetail,
    weightStep: Double,
    showPrBadges: Boolean,
    onLogSet: (Double, Int, Double?) -> Unit,
    onEditSet: (SetEntryModel) -> Unit,
    onDeleteSet: (Long) -> Unit,
    onOpenHistory: () -> Unit,
    onRemoveExercise: () -> Unit,
) {
    val defaultWeight = we.sets.lastOrNull()?.weight
        ?: we.plannedWeight
        ?: we.previousHint?.lastWeight
        ?: 0.0
    val defaultReps = we.sets.lastOrNull()?.reps
        ?: we.plannedReps
        ?: we.previousHint?.lastReps
        ?: 8

    var weightText by rememberSaveable(we.id) { mutableStateOf(Formatters.numberCompact(defaultWeight)) }
    var repsText by rememberSaveable(we.id) { mutableStateOf(defaultReps.toString()) }
    var selectedRpe by rememberSaveable(we.id) { mutableStateOf(we.plannedRpe) }
    var showRpePicker by rememberSaveable(we.id) { mutableStateOf(false) }

    val bringIntoViewRequester = remember { BringIntoViewRequester() }
    val cardScope = rememberCoroutineScope()
    fun scrollCardAboveKeyboard() {
        cardScope.launch {
            delay(220L)
            bringIntoViewRequester.bringIntoView()
        }
    }

    val context = LocalContext.current
    val restLabel = we.plannedRestSeconds?.takeIf { it > 0 }?.let {
        stringResource(R.string.wk_plan_rest, Formatters.restSeconds(it))
    }
    val planLine = remember(
        we.plannedSets,
        we.plannedReps,
        we.plannedRepsMax,
        we.plannedWeight,
        we.plannedRpe,
        we.plannedRpeMaxDouble,
        restLabel,
    ) {
        val base = PlanFactAnalyzer.formatPlanSummary(
            we.plannedSets, we.plannedReps, we.plannedRepsMax, we.plannedWeight, we.plannedRpe, we.plannedRpeMaxDouble, null
        )
        listOfNotNull(base.takeIf { it.isNotBlank() }, restLabel).joinToString(" • ")
    }

    MyonicCard(
        modifier = Modifier.bringIntoViewRequester(bringIntoViewRequester),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = ExerciseLocalization.displayName(context, we.exerciseName),
                        style = MaterialTheme.typography.titleMedium,
                    )
                    if (planLine.isNotBlank()) {
                        Text(
                            text = stringResource(R.string.wk_plan_prefix, planLine),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    we.previousHint?.let { hint ->
                        Text(
                            text = stringResource(R.string.wk_previous_hint, hint.dateLabel, hint.setsSummary),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                IconButton(onClick = onOpenHistory, modifier = Modifier.size(48.dp)) {
                    Icon(painterResource(R.drawable.ic_history), contentDescription = stringResource(R.string.wk_history), modifier = Modifier.size(20.dp))
                }
                IconButton(onClick = onRemoveExercise, modifier = Modifier.size(48.dp)) {
                    Icon(
                        painterResource(R.drawable.ic_close),
                        contentDescription = stringResource(R.string.wk_remove),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }

            // Logged sets chips/rows
            if (we.sets.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    we.sets.forEach { s ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainer)
                                .clickable { onEditSet(s) }
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(24.dp)
                                    .clip(CircleShape)
                                    .background(MyonicTheme.semantic.successContainer),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = s.setNumber.toString(),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MyonicTheme.semantic.success,
                                )
                            }
                            Text(
                                text = "${Formatters.weight(s.weight)} × ${s.reps}",
                                style = MaterialTheme.typography.titleSmall,
                                modifier = Modifier.weight(1f),
                            )
                            s.rpe?.let { r ->
                                Text(
                                    text = "RPE ${Formatters.rpe(r)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            if (showPrBadges && s.isPr) {
                                StatusBadge(
                                    text = "PR",
                                    containerColor = MyonicTheme.semantic.warningContainer,
                                    contentColor = MyonicTheme.semantic.prAccent,
                                    iconRes = R.drawable.ic_trophy,
                                )
                            }
                            Icon(
                                painterResource(R.drawable.ic_edit),
                                contentDescription = stringResource(R.string.wk_edit_set),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                                modifier = Modifier.size(14.dp),
                            )
                            IconButton(onClick = { onDeleteSet(s.id) }, modifier = Modifier.size(48.dp)) {
                                Icon(
                                    painterResource(R.drawable.ic_close),
                                    contentDescription = stringResource(R.string.wk_delete_set),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                    }
                }
            }

            // Stacked full-width steppers so numbers stay readable on 360dp phones & scroll above keyboard
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                StepperField(
                    label = stringResource(R.string.wk_weight_kg_label),
                    valueText = weightText,
                    onValueChange = { weightText = it },
                    onDecrement = {
                        val v = ((Formatters.parseDecimal(weightText) ?: 0.0) - weightStep).coerceAtLeast(0.0)
                        weightText = Formatters.numberCompact(v)
                    },
                    onIncrement = {
                        val v = (Formatters.parseDecimal(weightText) ?: 0.0) + weightStep
                        weightText = Formatters.numberCompact(v)
                    },
                    modifier = Modifier.fillMaxWidth(),
                    buttonSize = 44.dp,
                    onInputFocused = ::scrollCardAboveKeyboard,
                )
                StepperField(
                    label = stringResource(R.string.wk_reps_label),
                    valueText = repsText,
                    onValueChange = { repsText = it.filter(Char::isDigit) },
                    onDecrement = {
                        repsText = ((repsText.toIntOrNull() ?: 1) - 1).coerceAtLeast(1).toString()
                    },
                    onIncrement = {
                        repsText = ((repsText.toIntOrNull() ?: 1) + 1).coerceAtMost(100).toString()
                    },
                    keyboardType = KeyboardType.Number,
                    modifier = Modifier.fillMaxWidth(),
                    buttonSize = 44.dp,
                    onInputFocused = ::scrollCardAboveKeyboard,
                )
            }

            AnimatedVisibility(visible = showRpePicker) {
                LabeledStepSlider(
                    label = stringResource(R.string.wk_rpe_label),
                    valueText = selectedRpe?.let { Formatters.rpe(it) } ?: stringResource(R.string.wk_no_rpe),
                    value = selectedRpe?.toFloat() ?: 5.5f,
                    valueRange = 5.5f..10.0f,
                    stepSize = 0.5f,
                    minLabel = stringResource(R.string.action_none),
                    maxLabel = "10",
                    onValueChange = { v ->
                        selectedRpe = if (v <= 5.55f) null else v.toDouble()
                    },
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedButton(
                    onClick = { showRpePicker = !showRpePicker },
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Text(selectedRpe?.let { "RPE ${Formatters.rpe(it)}" } ?: "RPE")
                }
                Button(
                    onClick = {
                        val trimmedW = weightText.trim()
                        val w = if (trimmedW.isEmpty()) 0.0 else Formatters.parseDecimal(trimmedW)
                        if (w == null || w < 0.0) {
                            return@Button
                        }
                        val r = repsText.toIntOrNull() ?: 0
                        onLogSet(w, r, selectedRpe)
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f).height(46.dp),
                ) {
                    Icon(painterResource(R.drawable.ic_check), contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.wk_log_set), fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}
