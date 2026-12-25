package com.myonic.app.ui.screens.workout

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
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
import com.myonic.app.data.preferences.AppPreferences
import com.myonic.app.data.preferences.UserSettings
import com.myonic.app.data.repository.ExerciseRepository
import com.myonic.app.data.repository.ProgramRepository
import com.myonic.app.data.repository.WorkoutSessionRepository
import com.myonic.app.domain.analysis.PlanFactAnalyzer
import com.myonic.app.domain.model.CycleAdvancePrompt
import com.myonic.app.domain.model.ExerciseModel
import com.myonic.app.domain.model.WorkoutExerciseDetail
import com.myonic.app.domain.model.WorkoutSessionFull
import com.myonic.app.ui.components.ConfirmActionDialog
import com.myonic.app.ui.components.EmptyStateCard
import com.myonic.app.ui.components.MyonicCard
import com.myonic.app.ui.components.StatusBadge
import com.myonic.app.ui.components.StepperField
import com.myonic.app.ui.screens.exercises.ExercisePickerSheet
import com.myonic.app.ui.state.ActiveWorkoutController
import com.myonic.app.ui.state.RestTimerState
import com.myonic.app.ui.theme.MyonicTheme
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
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
    private val haptics: HapticController,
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

    private val _events = MutableSharedFlow<ActiveWorkoutEvent>()
    val events = _events.asSharedFlow()

    fun addExercise(exerciseId: Long) {
        viewModelScope.launch {
            runCatching { sessionRepo.addExerciseToSession(sessionId, exerciseId) }
                .onFailure { _events.emit(ActiveWorkoutEvent.Error(it.message ?: "Ошибка добавления")) }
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
                    _events.emit(ActiveWorkoutEvent.PrAchieved(we.exerciseName, weightKg, reps))
                } else {
                    haptics.click()
                }
            }.onFailure {
                _events.emit(ActiveWorkoutEvent.Error(it.message ?: "Проверьте вес и повторы"))
            }
        }
    }

    fun deleteSet(setId: Long) {
        viewModelScope.launch { sessionRepo.deleteSet(setId) }
    }

    fun adjustRest(delta: Int) = controller.adjustRestTimer(delta)
    fun toggleRestPause() = controller.toggleRestPause()
    fun skipRest() = controller.skipRestTimer()
    fun startQuickRest() = controller.startRestTimer(settings.value.defaultRestSeconds)

    fun finish(comment: String) {
        viewModelScope.launch {
            controller.skipRestTimer()
            runCatching { sessionRepo.finishSession(sessionId, comment) }
                .onSuccess { res ->
                    haptics.success()
                    _events.emit(ActiveWorkoutEvent.Finished(res.sessionId, res.cyclePrompt))
                }
                .onFailure { _events.emit(ActiveWorkoutEvent.Error(it.message ?: "Ошибка завершения")) }
        }
    }

    fun advanceCycleWeek(prompt: CycleAdvancePrompt, onDone: () -> Unit) {
        viewModelScope.launch {
            programRepo.setCycleWeek(prompt.programId, prompt.nextWeek)
            onDone()
        }
    }

    fun discard(onDone: () -> Unit) {
        viewModelScope.launch {
            controller.skipRestTimer()
            sessionRepo.discardSession(sessionId)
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
    val exercises by viewModel.allExercises.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val banner by viewModel.bannerState.collectAsStateWithLifecycle()
    val restTimer by viewModel.restTimer.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    var showPicker by remember { mutableStateOf(false) }
    var showFinishDialog by remember { mutableStateOf(false) }
    var showDiscardDialog by remember { mutableStateOf(false) }
    var removingExercise by remember { mutableStateOf<WorkoutExerciseDetail?>(null) }
    var pendingCyclePrompt by remember { mutableStateOf<Pair<Long, CycleAdvancePrompt>?>(null) }

    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                is ActiveWorkoutEvent.PrAchieved -> {
                    scope.launch {
                        snackbarHostState.showSnackbar(
                            "🏆 Новый рекорд! ${event.exerciseName}: ${Formatters.weight(event.weightKg)} × ${event.reps}"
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

    val elapsedSeconds = banner?.takeIf { it.sessionId == viewModel.sessionId }?.elapsedSeconds ?: 0L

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
                    Icon(painterResource(R.drawable.ic_expand_more), contentDescription = "Свернуть")
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = session?.title ?: "Тренировка",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = Formatters.durationElapsed(elapsedSeconds),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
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
                        text = "Завершить",
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            // Live Rest Timer Strip (shown only when rest timer is enabled)
            AnimatedVisibility(visible = settings.restTimerEnabled && restTimer.isRunning) {
                RestTimerCard(
                    state = restTimer,
                    onAdjust = viewModel::adjustRest,
                    onTogglePause = viewModel::toggleRestPause,
                    onSkip = viewModel::skipRest,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                )
            }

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
                item {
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
                            Text("Упражнение")
                        }
                        if (settings.restTimerEnabled && !restTimer.isRunning) {
                            OutlinedButton(
                                onClick = viewModel::startQuickRest,
                                shape = RoundedCornerShape(14.dp),
                            ) {
                                Icon(painterResource(R.drawable.ic_timer), contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Отдых")
                            }
                        }
                    }
                }

                val weList = session?.exercises.orEmpty()
                if (weList.isEmpty()) {
                    item {
                        EmptyStateCard(
                            iconRes = R.drawable.ic_dumbbell,
                            title = "Добавьте первое упражнение",
                            subtitle = "Нажмите «Упражнение», чтобы начать записывать подходы",
                            actionLabel = "Выбрать упражнение",
                            onAction = { showPicker = true },
                        )
                    }
                } else {
                    items(weList, key = { it.id }) { we ->
                        ActiveExerciseCard(
                            we = we,
                            weightStep = settings.weightStepKg,
                            showPrBadges = settings.showPrBadges,
                            onLogSet = { w, r, rpe -> viewModel.logSet(we, w, r, rpe) },
                            onDeleteSet = viewModel::deleteSet,
                            onOpenHistory = { onOpenExercise(we.exerciseId) },
                            onRemoveExercise = {
                                if (we.sets.isNotEmpty()) removingExercise = we
                                else viewModel.removeExercise(we.id)
                            },
                        )
                    }
                }

                item {
                    Spacer(Modifier.height(4.dp))
                    TextButton(
                        onClick = { showDiscardDialog = true },
                        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("Отменить и удалить тренировку") }
                }
            }
        }
    }

    if (showPicker) {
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
        var comment by remember { mutableStateOf(session?.comment.orEmpty()) }
        AlertDialog(
            onDismissRequest = { showFinishDialog = false },
            title = { Text("Завершить тренировку?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Записано подходов: ${session?.exercises?.sumOf { it.sets.size } ?: 0}",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    OutlinedTextField(
                        value = comment,
                        onValueChange = { comment = it },
                        label = { Text("Комментарий (опционально)") },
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
                ) { Text("Завершить") }
            },
            dismissButton = { TextButton(onClick = { showFinishDialog = false }) { Text("Продолжить") } },
            shape = RoundedCornerShape(24.dp),
        )
    }

    removingExercise?.let { target ->
        ConfirmActionDialog(
            title = "Убрать упражнение?",
            message = "«${target.exerciseName}» и ${RussianPlural.sets(target.sets.size)} будут удалены из тренировки.",
            confirmLabel = "Удалить",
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
            title = "Отменить тренировку?",
            message = "Все записанные подходы и полученные в этой сессии рекорды будут удалены.",
            confirmLabel = "Удалить",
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
            title = "Перейти на неделю ${prompt.nextWeek}?",
            message = "Вы завершили 3-й день недели ${prompt.currentWeek} программы «${prompt.programName}». Пересчитать веса на неделю ${prompt.nextWeek} из ${prompt.totalWeeks}?",
            confirmLabel = "Неделя ${prompt.nextWeek}",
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
                TextButton(onClick = { onAdjust(-15) }) { Text("−15с") }
                TextButton(onClick = { onAdjust(+15) }) { Text("+15с") }
                FilledTonalIconButton(onClick = onTogglePause, modifier = Modifier.size(38.dp)) {
                    Icon(
                        painterResource(if (state.isPaused) R.drawable.ic_play else R.drawable.ic_pause),
                        contentDescription = if (state.isPaused) "Продолжить" else "Пауза",
                        modifier = Modifier.size(18.dp),
                    )
                }
                IconButton(onClick = onSkip, modifier = Modifier.size(38.dp)) {
                    Icon(painterResource(R.drawable.ic_skip_next), contentDescription = "Пропустить", modifier = Modifier.size(20.dp))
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

    var weightText by remember(we.id) { mutableStateOf(Formatters.numberCompact(defaultWeight)) }
    var repsText by remember(we.id) { mutableStateOf(defaultReps.toString()) }
    var selectedRpe by remember(we.id) { mutableStateOf(we.plannedRpe) }
    var showRpePicker by remember { mutableStateOf(false) }

    val bringIntoViewRequester = remember { BringIntoViewRequester() }
    val cardScope = rememberCoroutineScope()
    fun scrollCardAboveKeyboard() {
        cardScope.launch {
            delay(220L)
            bringIntoViewRequester.bringIntoView()
        }
    }

    val planLine = remember(we) {
        PlanFactAnalyzer.formatPlanSummary(
            we.plannedSets, we.plannedReps, we.plannedRepsMax, we.plannedWeight, we.plannedRpe, we.plannedRpeMaxDouble, we.plannedRestSeconds
        )
    }

    MyonicCard(
        modifier = Modifier
            .bringIntoViewRequester(bringIntoViewRequester)
            .animateContentSize(),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(we.exerciseName, style = MaterialTheme.typography.titleMedium)
                    if (planLine.isNotBlank()) {
                        Text(
                            text = "План: $planLine",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    we.previousHint?.let { hint ->
                        Text(
                            text = "В прошлый раз (${hint.dateLabel}): ${hint.setsSummary}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                IconButton(onClick = onOpenHistory, modifier = Modifier.size(40.dp)) {
                    Icon(painterResource(R.drawable.ic_history), contentDescription = "История", modifier = Modifier.size(20.dp))
                }
                IconButton(onClick = onRemoveExercise, modifier = Modifier.size(40.dp)) {
                    Icon(
                        painterResource(R.drawable.ic_close),
                        contentDescription = "Убрать",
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
                            IconButton(onClick = { onDeleteSet(s.id) }, modifier = Modifier.size(32.dp)) {
                                Icon(
                                    painterResource(R.drawable.ic_close),
                                    contentDescription = "Удалить подход",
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
                    label = "Вес (кг)",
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
                    label = "Повторы",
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
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    item {
                        FilterChip(
                            selected = selectedRpe == null,
                            onClick = { selectedRpe = null },
                            label = { Text("Без RPE") },
                        )
                    }
                    items(listOf(6.0, 6.5, 7.0, 7.5, 8.0, 8.5, 9.0, 9.5, 10.0)) { r ->
                        FilterChip(
                            selected = selectedRpe == r,
                            onClick = { selectedRpe = r },
                            label = { Text(Formatters.rpe(r)) },
                        )
                    }
                }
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
                    Text("Записать подход", fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}
