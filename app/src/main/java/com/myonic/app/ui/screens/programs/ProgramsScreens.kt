package com.myonic.app.ui.screens.programs

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.myonic.app.R
import com.myonic.app.core.format.Formatters
import com.myonic.app.core.format.RussianPlural
import com.myonic.app.core.i18n.AppStrings
import com.myonic.app.core.i18n.ExerciseLocalization
import com.myonic.app.core.time.DateTimeUtils
import com.myonic.app.data.backup.ProgramShareManager
import com.myonic.app.data.preferences.AppPreferences
import com.myonic.app.data.preferences.UserSettings
import com.myonic.app.data.repository.ExerciseRepository
import com.myonic.app.data.repository.ProgramRepository
import com.myonic.app.data.repository.WorkoutSessionRepository
import com.myonic.app.domain.model.ExerciseModel
import com.myonic.app.domain.model.ProgramCycleModel
import com.myonic.app.domain.model.ProgramWithWorkouts
import com.myonic.app.ui.components.ActiveWorkoutConflictDialog
import com.myonic.app.ui.components.ConfirmActionDialog
import com.myonic.app.ui.components.EmptyStateCard
import com.myonic.app.ui.components.LabeledStepSlider
import com.myonic.app.ui.components.MyonicCard
import com.myonic.app.ui.components.MyonicTopHeader
import com.myonic.app.ui.components.NavActionCard
import com.myonic.app.ui.components.SectionKicker
import com.myonic.app.ui.components.StatusBadge
import com.myonic.app.ui.components.StepperField
import com.myonic.app.ui.screens.exercises.ExercisePickerSheet
import com.myonic.app.ui.theme.MyonicTheme
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import javax.inject.Inject

// ---------------- ViewModels ----------------

@HiltViewModel
class ProgramsViewModel @Inject constructor(
    private val programRepo: ProgramRepository,
    exerciseRepo: ExerciseRepository,
    private val sessionRepo: WorkoutSessionRepository,
    private val preferences: AppPreferences,
    private val programShareManager: ProgramShareManager,
    private val appStrings: AppStrings,
) : ViewModel() {
    val programs: StateFlow<List<ProgramWithWorkouts>> = programRepo.observeProgramsFull()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val exerciseCount: StateFlow<Int> = exerciseRepo.observeActiveCount()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 26)

    val settings: StateFlow<UserSettings> = preferences.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UserSettings())

    private val _conflict = MutableStateFlow<Pair<Long, Pair<Long, String>>?>(null)
    // Triple: (programWorkoutId to (activeSessionId to activeTitle))
    val conflict: StateFlow<Pair<Long, Pair<Long, String>>?> = _conflict.asStateFlow()

    private val _messages = MutableSharedFlow<String>()
    val messages = _messages.asSharedFlow()

    fun importProgram(uri: Uri) {
        viewModelScope.launch {
            runCatching {
                val (id, name) = programShareManager.importProgramFromUri(uri)
                preferences.setProgramExpanded(id, true)
                name
            }.onSuccess { name ->
                _messages.emit(appStrings.get(R.string.feat_programs_imported, name))
            }.onFailure { err ->
                _messages.emit(err.message ?: appStrings.get(R.string.feat_programs_import_error))
            }
        }
    }

    fun importProgramFromQr(payload: String) {
        viewModelScope.launch {
            runCatching {
                val (id, name) = programShareManager.importProgramFromQrPayload(payload)
                preferences.setProgramExpanded(id, true)
                name
            }.onSuccess { name ->
                _messages.emit(appStrings.get(R.string.feat_programs_imported, name))
            }.onFailure { err ->
                _messages.emit(err.message ?: appStrings.get(R.string.feat_programs_import_error))
            }
        }
    }

    fun prepareProgramQr(
        programId: Long,
        onReady: (ProgramShareManager.QrExportResult) -> Unit,
    ) {
        viewModelScope.launch {
            runCatching { programShareManager.exportProgramQrPayload(programId) }
                .onSuccess(onReady)
                .onFailure { err ->
                    _messages.emit(err.message ?: appStrings.get(R.string.feat_programs_share_error))
                }
        }
    }

    fun shareProgramFile(context: Context, programId: Long) {
        viewModelScope.launch {
            runCatching { programShareManager.shareProgramFile(context, programId) }
                .onFailure { err ->
                    _messages.emit(err.message ?: appStrings.get(R.string.feat_programs_share_error))
                }
        }
    }

    fun toggleExpanded(programId: Long) {
        viewModelScope.launch { preferences.toggleProgramExpanded(programId) }
    }

    fun setPrimary(programId: Long) {
        viewModelScope.launch { programRepo.setPrimaryProgram(programId) }
    }

    fun setCycleWeek(programId: Long, weekIndex: Int) {
        viewModelScope.launch {
            runCatching { programRepo.setCycleWeek(programId, weekIndex) }
                .onFailure { err ->
                    _messages.emit(err.message ?: appStrings.get(R.string.dom_prog_err_cycle_read))
                }
        }
    }

    fun requestStartWorkout(programWorkoutId: Long, onStarted: (Long) -> Unit) {
        viewModelScope.launch {
            val active = sessionRepo.getActiveSession()
            if (active != null) {
                _conflict.value = programWorkoutId to (active.id to active.title)
            } else {
                val id = sessionRepo.startFromProgramWorkout(programWorkoutId)
                onStarted(id)
            }
        }
    }

    fun resolveConflict(finishOld: Boolean, onStarted: (Long) -> Unit) {
        val c = _conflict.value ?: return
        _conflict.value = null
        viewModelScope.launch {
            if (finishOld) sessionRepo.finishSession(c.second.first)
            else sessionRepo.discardSession(c.second.first)
            val id = sessionRepo.startFromProgramWorkout(c.first)
            onStarted(id)
        }
    }

    fun dismissConflict() {
        _conflict.value = null
    }
}

@HiltViewModel
class ProgramEditViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val programRepo: ProgramRepository,
    private val preferences: AppPreferences,
    private val programShareManager: ProgramShareManager,
    private val appStrings: AppStrings,
) : ViewModel() {
    private var currentProgramId: Long = savedStateHandle.get<Long>("programId") ?: 0L
    private val _programIdFlow = MutableStateFlow(currentProgramId)
    val programIdFlow: StateFlow<Long> = _programIdFlow.asStateFlow()

    val programs: StateFlow<List<ProgramWithWorkouts>> = programRepo.observeProgramsFull()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _initial = MutableStateFlow<Pair<String, String>?>(null)
    val initial: StateFlow<Pair<String, String>?> = _initial.asStateFlow()

    init {
        if (currentProgramId > 0L) {
            viewModelScope.launch {
                programRepo.getProgramById(currentProgramId)?.let {
                    _initial.value = it.name to it.description
                }
            }
        }
    }

    fun save(name: String, description: String, onDone: (Long) -> Unit, onError: (String) -> Unit) {
        viewModelScope.launch {
            runCatching {
                val id = programRepo.saveProgram(currentProgramId, name, description)
                currentProgramId = id
                _programIdFlow.value = id
                preferences.setProgramExpanded(id, true)
                id
            }.onSuccess(onDone)
                .onFailure { onError(it.message ?: appStrings.get(R.string.feat_error_save)) }
        }
    }

    fun duplicate(onDone: (String) -> Unit, onError: (String) -> Unit) {
        if (currentProgramId <= 0L) return
        viewModelScope.launch {
            runCatching {
                val (newId, copyName) = programRepo.duplicateProgram(currentProgramId)
                preferences.setProgramExpanded(newId, true)
                copyName
            }.onSuccess(onDone)
                .onFailure { onError(it.message ?: appStrings.get(R.string.feat_programs_copy_error)) }
        }
    }

    fun share(context: Context, onError: (String) -> Unit) {
        if (currentProgramId <= 0L) return
        viewModelScope.launch {
            runCatching { programShareManager.shareProgramFile(context, currentProgramId) }
                .onFailure { onError(it.message ?: appStrings.get(R.string.feat_programs_share_error)) }
        }
    }

    fun prepareQr(
        onReady: (ProgramShareManager.QrExportResult) -> Unit,
        onError: (String) -> Unit,
    ) {
        if (currentProgramId <= 0L) return
        viewModelScope.launch {
            runCatching { programShareManager.exportProgramQrPayload(currentProgramId) }
                .onSuccess(onReady)
                .onFailure { onError(it.message ?: appStrings.get(R.string.feat_programs_share_error)) }
        }
    }

    fun delete(onDone: () -> Unit) {
        viewModelScope.launch {
            if (currentProgramId > 0L) {
                programRepo.deleteProgram(currentProgramId)
            }
            onDone()
        }
    }
}

@HiltViewModel
class WorkoutEditViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val programRepo: ProgramRepository,
    exerciseRepo: ExerciseRepository,
    private val programShareManager: ProgramShareManager,
    private val appStrings: AppStrings,
) : ViewModel() {
    val programId: Long = savedStateHandle.get<Long>("programId") ?: 0L
    private var currentWorkoutId: Long = savedStateHandle.get<Long>("workoutId") ?: 0L

    private val _name = MutableStateFlow("")
    val name: StateFlow<String> = _name.asStateFlow()

    private val _dayOfWeek = MutableStateFlow<DayOfWeek?>(null)
    val dayOfWeek: StateFlow<DayOfWeek?> = _dayOfWeek.asStateFlow()

    val programs: StateFlow<List<ProgramWithWorkouts>> = programRepo.observeProgramsFull()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val allExercises: StateFlow<List<ExerciseModel>> = exerciseRepo.observeActive()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _workoutIdFlow = MutableStateFlow(currentWorkoutId)
    val workoutIdFlow: StateFlow<Long> = _workoutIdFlow.asStateFlow()

    init {
        if (currentWorkoutId > 0L) {
            viewModelScope.launch {
                programRepo.getWorkoutById(currentWorkoutId)?.let { w ->
                    _name.value = w.name
                    _dayOfWeek.value = w.defaultDayOfWeek
                }
            }
        }
    }

    fun setName(v: String) { _name.value = v }
    fun setDayOfWeek(d: DayOfWeek?) { _dayOfWeek.value = d }

    fun ensureSavedThen(onSaved: (Long) -> Unit, onError: (String) -> Unit) {
        viewModelScope.launch {
            runCatching {
                val id = programRepo.saveWorkout(
                    programId = programId,
                    workoutId = currentWorkoutId,
                    name = _name.value.ifBlank { appStrings.get(R.string.feat_workout_default_name) },
                    defaultDayOfWeek = _dayOfWeek.value,
                )
                currentWorkoutId = id
                _workoutIdFlow.value = id
                id
            }.onSuccess(onSaved)
                .onFailure { onError(it.message ?: appStrings.get(R.string.feat_error_save)) }
        }
    }

    fun reorderExercises(orderedIds: List<Long>) {
        if (currentWorkoutId <= 0L || orderedIds.isEmpty()) return
        viewModelScope.launch { programRepo.reorderProgramExercises(currentWorkoutId, orderedIds) }
    }

    fun removeExercise(peId: Long) {
        viewModelScope.launch { programRepo.removeProgramExercise(peId) }
    }

    fun deleteWorkout(onDone: () -> Unit) {
        viewModelScope.launch {
            if (currentWorkoutId > 0L) programRepo.deleteWorkout(currentWorkoutId)
            onDone()
        }
    }

    fun prepareWorkoutQr(
        onReady: (ProgramShareManager.QrExportResult) -> Unit,
        onError: (String) -> Unit,
    ) {
        if (currentWorkoutId <= 0L) return
        viewModelScope.launch {
            runCatching { programShareManager.exportWorkoutQrPayload(currentWorkoutId) }
                .onSuccess(onReady)
                .onFailure { onError(it.message ?: appStrings.get(R.string.feat_programs_share_error)) }
        }
    }
}

@HiltViewModel
class ProgramExerciseEditViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val programRepo: ProgramRepository,
    private val exerciseRepo: ExerciseRepository,
    private val appStrings: AppStrings,
) : ViewModel() {
    val workoutId: Long = savedStateHandle.get<Long>("workoutId") ?: 0L
    val exerciseId: Long = savedStateHandle.get<Long>("exerciseId") ?: 0L
    val programExerciseId: Long = savedStateHandle.get<Long>("programExerciseId") ?: 0L

    private val _exerciseName = MutableStateFlow("")
    val exerciseName: StateFlow<String> = _exerciseName.asStateFlow()

    private val _existing = MutableStateFlow<com.myonic.app.domain.model.ProgramExerciseModel?>(null)
    val existing = _existing.asStateFlow()

    init {
        viewModelScope.launch {
            _exerciseName.value = exerciseRepo.getById(exerciseId)?.name.orEmpty()
            if (programExerciseId > 0L) {
                programRepo.getProgramExerciseById(programExerciseId)?.let { pe ->
                    _existing.value = pe
                    _exerciseName.value = pe.exerciseName
                }
            }
        }
    }

    fun save(
        sets: Int,
        reps: Int,
        repsMax: Int?,
        weight: Double?,
        rpe: Double?,
        rpeMax: Double?,
        restSeconds: Int?,
        notes: String,
        onSaved: () -> Unit,
        onError: (String) -> Unit,
    ) {
        viewModelScope.launch {
            runCatching {
                programRepo.saveProgramExercise(
                    programExerciseId = programExerciseId,
                    workoutId = workoutId,
                    exerciseId = exerciseId,
                    sets = sets,
                    reps = reps,
                    repsMax = repsMax,
                    weight = weight,
                    rpe = rpe,
                    rpeMax = rpeMax,
                    restSeconds = restSeconds,
                    notes = notes,
                )
            }.onSuccess { onSaved() }
                .onFailure { onError(it.message ?: appStrings.get(R.string.feat_error_save)) }
        }
    }

    fun delete(onDone: () -> Unit) {
        viewModelScope.launch {
            if (programExerciseId > 0L) programRepo.removeProgramExercise(programExerciseId)
            onDone()
        }
    }
}

// ---------------- Screens ----------------

@Composable
fun ProgramsScreen(
    contentBottomPadding: androidx.compose.ui.unit.Dp,
    onOpenExercises: () -> Unit,
    onCreateProgram: () -> Unit,
    onEditProgram: (Long) -> Unit,
    onEditWorkout: (programId: Long, workoutId: Long) -> Unit,
    onOpenTexasMethod: (programId: Long) -> Unit,
    onOpenActiveWorkout: (Long) -> Unit,
    viewModel: ProgramsViewModel = hiltViewModel(),
) {
    val programs by viewModel.programs.collectAsStateWithLifecycle()
    val exCount by viewModel.exerciseCount.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val conflict by viewModel.conflict.collectAsStateWithLifecycle()

    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    var showQrScanner by remember { mutableStateOf(false) }
    var qrShareTarget by remember { mutableStateOf<Pair<Long, ProgramShareManager.QrExportResult>?>(null) }
    val importProgramLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri -> uri?.let(viewModel::importProgram) }

    LaunchedEffect(Unit) {
        viewModel.messages.collect { snackbarHostState.showSnackbar(it) }
    }

    Scaffold(
        snackbarHost = {
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier.padding(bottom = contentBottomPadding),
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = onCreateProgram,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.padding(bottom = contentBottomPadding),
            ) {
                Icon(painterResource(R.drawable.ic_add), contentDescription = stringResource(R.string.feat_programs_create))
            }
        },
        containerColor = MaterialTheme.colorScheme.background,
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = innerPadding.calculateTopPadding()),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                bottom = contentBottomPadding + 92.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                MyonicTopHeader(
                    title = stringResource(R.string.nav_programs),
                    subtitle = stringResource(R.string.feat_programs_subtitle),
                    trailing = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = { showQrScanner = true }) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_qr_scan),
                                    contentDescription = stringResource(R.string.feat_qr_scan_title),
                                )
                            }
                            IconButton(
                                onClick = { importProgramLauncher.launch(arrayOf("application/json", "*/*")) },
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_download),
                                    contentDescription = stringResource(R.string.feat_programs_import),
                                )
                            }
                        }
                    },
                )
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    NavActionCard(
                        title = stringResource(R.string.feat_exercises_title),
                        subtitle = RussianPlural.exercises(exCount),
                        iconRes = R.drawable.ic_dumbbell,
                        onClick = onOpenExercises,
                    )
                }
            }

            item {
                NavActionCard(
                    title = stringResource(R.string.feat_texas_title),
                    subtitle = stringResource(R.string.feat_programs_texas_subtitle),
                    iconRes = R.drawable.ic_bolt,
                    iconBg = MyonicTheme.semantic.plannedContainer,
                    iconTint = MyonicTheme.semantic.planned,
                    onClick = { onOpenTexasMethod(0L) },
                )
            }

            item {
                SectionKicker(stringResource(R.string.feat_programs_mine_count, programs.size))
            }

            if (programs.isEmpty()) {
                item {
                    EmptyStateCard(
                        iconRes = R.drawable.ic_list,
                        title = stringResource(R.string.feat_programs_empty_title),
                        subtitle = stringResource(R.string.feat_programs_empty_subtitle),
                        actionLabel = stringResource(R.string.feat_programs_create),
                        onAction = onCreateProgram,
                    )
                }
            } else {
                items(programs, key = { it.program.id }) { pw ->
                    val expanded = pw.program.id in settings.expandedProgramIds
                    ProgramAccordionCard(
                        data = pw,
                        expanded = expanded,
                        onToggle = { viewModel.toggleExpanded(pw.program.id) },
                        onSetPrimary = { viewModel.setPrimary(pw.program.id) },
                        onEditProgram = { onEditProgram(pw.program.id) },
                        onAddWorkout = { onEditWorkout(pw.program.id, 0L) },
                        onEditWorkout = { wId -> onEditWorkout(pw.program.id, wId) },
                        onStartWorkout = { wId -> viewModel.requestStartWorkout(wId, onOpenActiveWorkout) },
                        onOpenTexasSettings = { onOpenTexasMethod(pw.program.id) },
                        onSelectWeek = { week -> viewModel.setCycleWeek(pw.program.id, week) },
                        onShowQr = {
                            viewModel.prepareProgramQr(pw.program.id) { res ->
                                qrShareTarget = pw.program.id to res
                            }
                        },
                    )
                }
            }
        }
    }

    if (showQrScanner) {
        ProgramQrScanDialog(
            onQrScanned = { payload ->
                showQrScanner = false
                viewModel.importProgramFromQr(payload)
            },
            onDismiss = { showQrScanner = false },
        )
    }

    qrShareTarget?.let { (programId, res) ->
        ProgramQrShareDialog(
            result = res,
            onDismiss = { qrShareTarget = null },
            onShareFile = { viewModel.shareProgramFile(context, programId) },
        )
    }

    conflict?.let { (_, active) ->
        ActiveWorkoutConflictDialog(
            activeTitle = active.second,
            onResumeActive = {
                viewModel.dismissConflict()
                onOpenActiveWorkout(active.first)
            },
            onFinishAndStartNew = { viewModel.resolveConflict(finishOld = true, onOpenActiveWorkout) },
            onDiscardAndStartNew = { viewModel.resolveConflict(finishOld = false, onOpenActiveWorkout) },
            onDismiss = viewModel::dismissConflict,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ProgramAccordionCard(
    data: ProgramWithWorkouts,
    expanded: Boolean,
    onToggle: () -> Unit,
    onSetPrimary: () -> Unit,
    onEditProgram: () -> Unit,
    onAddWorkout: () -> Unit,
    onEditWorkout: (Long) -> Unit,
    onStartWorkout: (Long) -> Unit,
    onOpenTexasSettings: () -> Unit,
    onSelectWeek: (Int) -> Unit,
    onShowQr: () -> Unit,
) {
    val activeDays = remember(data.workouts) {
        data.workouts.mapNotNull { it.workout.defaultDayOfWeek }.toSet()
    }
    val context = LocalContext.current
    val cycle = data.cycle
    val haptics = LocalHapticFeedback.current

    MyonicCard(
        modifier = Modifier.animateContentSize(animationSpec = spring(dampingRatio = 0.85f)),
        contentPadding = PaddingValues(8.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .clickable {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onToggle()
                }
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = data.program.name,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (data.program.isActive) {
                        StatusBadge(
                            text = stringResource(R.string.feat_programs_primary),
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.primary,
                            iconRes = R.drawable.ic_star,
                        )
                    }
                }
                val weekSuffix = cycle?.let {
                    " • " + stringResource(R.string.feat_programs_week_badge, it.currentWeekIndex, it.totalWeeks)
                }.orEmpty()
                Text(
                    text = RussianPlural.days(data.workouts.size) + weekSuffix,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Icon(
                painter = painterResource(R.drawable.ic_expand_more),
                contentDescription = stringResource(if (expanded) R.string.action_collapse else R.string.feat_action_expand),
                modifier = Modifier.rotate(if (expanded) 180f else 0f),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        AnimatedVisibility(visible = expanded) {
            Column(
                modifier = Modifier.padding(start = 8.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (data.program.description.isNotBlank()) {
                    Text(
                        text = data.program.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                // 7-day strip
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    DayOfWeek.entries.forEach { d ->
                        val active = d in activeDays
                        Box(
                            modifier = Modifier
                                .size(width = 38.dp, height = 30.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    if (active) MaterialTheme.colorScheme.primaryContainer
                                    else MaterialTheme.colorScheme.surfaceContainerHigh
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = DateTimeUtils.dayOfWeekShort(d),
                                style = MaterialTheme.typography.labelSmall,
                                color = if (active) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                // Texas Method week switcher
                if (cycle != null && cycle.cycleType == ProgramCycleModel.TEXAS_METHOD_TYPE) {
                    var weekMenuOpen by remember { mutableStateOf(false) }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        ExposedDropdownMenuBox(
                            expanded = weekMenuOpen,
                            onExpandedChange = { weekMenuOpen = it },
                            modifier = Modifier.weight(1f),
                        ) {
                            OutlinedTextField(
                                value = stringResource(R.string.feat_programs_week_of, cycle.currentWeekIndex, cycle.totalWeeks),
                                onValueChange = {},
                                readOnly = true,
                                singleLine = true,
                                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(weekMenuOpen) },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable),
                            )
                            ExposedDropdownMenu(
                                expanded = weekMenuOpen,
                                onDismissRequest = { weekMenuOpen = false },
                            ) {
                                (1..cycle.totalWeeks).forEach { w ->
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.feat_programs_week_n, w)) },
                                        onClick = { weekMenuOpen = false; onSelectWeek(w) },
                                    )
                                }
                            }
                        }
                        FilledTonalButton(
                            onClick = onOpenTexasSettings,
                            shape = RoundedCornerShape(12.dp),
                        ) { Text(stringResource(R.string.feat_programs_params)) }
                    }
                }

                // Workout days
                if (data.workouts.isEmpty()) {
                    EmptyStateCard(
                        iconRes = R.drawable.ic_dumbbell,
                        title = stringResource(R.string.feat_programs_no_workouts_title),
                        subtitle = stringResource(R.string.feat_programs_no_workouts_subtitle),
                        actionLabel = stringResource(R.string.feat_programs_add_workout),
                        onAction = onAddWorkout,
                    )
                } else {
                    data.workouts.forEach { wFull ->
                    val w = wFull.workout
                    MyonicCard(
                        containerColor = MaterialTheme.colorScheme.surfaceContainer,
                        contentPadding = PaddingValues(12.dp),
                        onClick = { onEditWorkout(w.id) },
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    w.defaultDayOfWeek?.let { d ->
                                        StatusBadge(
                                            text = DateTimeUtils.dayOfWeekShort(d),
                                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                                            contentColor = MaterialTheme.colorScheme.primary,
                                        )
                                    }
                                    Text(
                                        text = w.name,
                                        style = MaterialTheme.typography.titleSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Text(
                                    text = stringResource(R.string.feat_programs_workout_hint, RussianPlural.exercises(wFull.exercises.size)),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Button(
                                onClick = { onStartWorkout(w.id) },
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                            ) {
                                Text(stringResource(R.string.action_start), style = MaterialTheme.typography.labelMedium)
                            }
                        }
                        if (wFull.exercises.isNotEmpty()) {
                            Spacer(Modifier.height(6.dp))
                            wFull.exercises.take(4).forEach { pe ->
                                val weightHint = pe.weight?.takeIf { it > 0 }?.let { " • ${Formatters.weight(it)}" }.orEmpty()
                                val exDisplay = ExerciseLocalization.displayName(context, pe.exerciseName)
                                Text(
                                    text = "• $exDisplay (${pe.sets}×${pe.reps}$weightHint)",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
                }

                // Actions row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (!data.program.isActive) {
                        FilledTonalButton(
                            onClick = onSetPrimary,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f),
                        ) { Text(stringResource(R.string.feat_programs_primary), maxLines = 1) }
                    }
                    OutlinedButton(
                        onClick = onAddWorkout,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f),
                    ) { Text(stringResource(R.string.feat_programs_add_workout_short), maxLines = 1) }
                    IconButton(onClick = onShowQr) {
                        Icon(
                            painter = painterResource(R.drawable.ic_qr_code),
                            contentDescription = stringResource(R.string.feat_qr_share_title),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    TextButton(onClick = onEditProgram) { Text(stringResource(R.string.action_edit)) }
                }
            }
        }
    }
}

@Composable
fun ProgramEditScreen(
    onBack: () -> Unit,
    onOpenWorkout: (programId: Long, workoutId: Long) -> Unit,
    viewModel: ProgramEditViewModel = hiltViewModel(),
) {
    val initial by viewModel.initial.collectAsStateWithLifecycle()
    val programId by viewModel.programIdFlow.collectAsStateWithLifecycle()
    val programs by viewModel.programs.collectAsStateWithLifecycle()
    val isEdit = programId > 0L

    val workouts = remember(programs, programId) {
        if (programId <= 0L) emptyList()
        else programs.firstOrNull { it.program.id == programId }?.workouts.orEmpty()
    }

    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var initializedFromDb by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }
    var qrResult by remember { mutableStateOf<ProgramShareManager.QrExportResult?>(null) }

    LaunchedEffect(initial) {
        if (!initializedFromDb) {
            initial?.let { (n, d) ->
                name = n
                description = d
                initializedFromDb = true
            }
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        containerColor = MaterialTheme.colorScheme.background,
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = innerPadding.calculateTopPadding())
                .imePadding(),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                bottom = innerPadding.calculateBottomPadding() + 32.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                MyonicTopHeader(
                    title = stringResource(if (isEdit) R.string.feat_program_edit_title else R.string.feat_program_new_title),
                    subtitle = if (isEdit) RussianPlural.days(workouts.size) else stringResource(R.string.feat_program_step1_subtitle),
                    onBack = onBack,
                )
            }
            item {
                MyonicCard {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        OutlinedTextField(
                            value = name,
                            onValueChange = { name = it; error = null },
                            label = { Text(stringResource(R.string.feat_program_name_label)) },
                            placeholder = { Text(stringResource(R.string.feat_program_name_placeholder)) },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth(),
                        )
                        OutlinedTextField(
                            value = description,
                            onValueChange = { description = it },
                            label = { Text(stringResource(R.string.feat_program_desc_label)) },
                            minLines = 2,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth(),
                        )
                        error?.let {
                            Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }

            item {
                SectionKicker(
                    text = stringResource(R.string.feat_program_days_count, workouts.size),
                    trailing = {
                        TextButton(onClick = {
                            viewModel.save(
                                name = name,
                                description = description,
                                onDone = { savedId -> onOpenWorkout(savedId, 0L) },
                                onError = { error = it },
                            )
                        }) { Text(stringResource(R.string.feat_action_plus_add)) }
                    },
                )
            }

            if (workouts.isEmpty()) {
                item {
                    EmptyStateCard(
                        iconRes = R.drawable.ic_dumbbell,
                        title = stringResource(R.string.feat_programs_no_workouts_title),
                        subtitle = stringResource(
                            if (isEdit) R.string.feat_program_empty_edit_subtitle
                            else R.string.feat_program_empty_new_subtitle
                        ),
                        actionLabel = stringResource(R.string.feat_programs_add_workout),
                        onAction = {
                            viewModel.save(
                                name = name,
                                description = description,
                                onDone = { savedId -> onOpenWorkout(savedId, 0L) },
                                onError = { error = it },
                            )
                        },
                    )
                }
            } else {
                items(workouts, key = { it.workout.id }) { wFull ->
                    val w = wFull.workout
                    MyonicCard(
                        onClick = { onOpenWorkout(programId, w.id) },
                        contentPadding = PaddingValues(14.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            w.defaultDayOfWeek?.let { d ->
                                StatusBadge(
                                    text = DateTimeUtils.dayOfWeekShort(d),
                                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                                    contentColor = MaterialTheme.colorScheme.primary,
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(w.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    text = RussianPlural.exercises(wFull.exercises.size),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Icon(
                                painterResource(R.drawable.ic_chevron_right),
                                contentDescription = stringResource(R.string.feat_program_edit_day_cd),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            item {
                Spacer(Modifier.height(4.dp))
                if (workouts.isEmpty()) {
                    Button(
                        onClick = {
                            viewModel.save(
                                name = name,
                                description = description,
                                onDone = { savedId -> onOpenWorkout(savedId, 0L) },
                                onError = { error = it },
                            )
                        },
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth().height(52.dp),
                    ) {
                        Text(
                            text = stringResource(if (isEdit) R.string.feat_programs_add_workout else R.string.feat_program_next_add_workout),
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    TextButton(
                        onClick = { viewModel.save(name, description, { onBack() }, { error = it }) },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text(stringResource(if (isEdit) R.string.feat_program_save_exit else R.string.feat_program_save_empty)) }
                } else {
                    Button(
                        onClick = { viewModel.save(name, description, { onBack() }, { error = it }) },
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth().height(52.dp),
                    ) { Text(stringResource(R.string.feat_program_save_done), fontWeight = FontWeight.SemiBold) }
                }
            }

            if (isEdit) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        OutlinedButton(
                            onClick = {
                                viewModel.duplicate(
                                    onDone = { copyName ->
                                        scope.launch {
                                            snackbarHostState.showSnackbar(
                                                context.getString(R.string.feat_program_copied_msg, copyName)
                                            )
                                        }
                                    },
                                    onError = { msg -> error = msg },
                                )
                            },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f).height(48.dp),
                        ) {
                            Text(stringResource(R.string.action_copy), maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = {
                                viewModel.share(context) { msg -> error = msg }
                            },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f).height(48.dp),
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_share),
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.action_share), maxLines = 1)
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = {
                            viewModel.prepareQr(
                                onReady = { qrResult = it },
                                onError = { msg -> error = msg },
                            )
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_qr_code),
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.feat_qr_share_btn), maxLines = 1)
                    }
                }
                item {
                    FilledTonalButton(
                        onClick = { confirmDelete = true },
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer,
                            contentColor = MaterialTheme.colorScheme.onErrorContainer,
                        ),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                    ) { Text(stringResource(R.string.feat_program_delete)) }
                }
            }
        }
    }

    if (confirmDelete) {
        ConfirmActionDialog(
            title = stringResource(R.string.feat_program_delete_title),
            message = stringResource(R.string.feat_program_delete_msg),
            confirmLabel = stringResource(R.string.action_delete),
            isDestructive = true,
            onConfirm = { confirmDelete = false; viewModel.delete(onBack) },
            onDismiss = { confirmDelete = false },
        )
    }

    qrResult?.let { res ->
        ProgramQrShareDialog(
            result = res,
            onDismiss = { qrResult = null },
            onShareFile = { viewModel.share(context) { msg -> error = msg } },
        )
    }
}

@Composable
fun WorkoutEditScreen(
    onBack: () -> Unit,
    onEditExercise: (workoutId: Long, exerciseId: Long, programExerciseId: Long) -> Unit,
    viewModel: WorkoutEditViewModel = hiltViewModel(),
) {
    val name by viewModel.name.collectAsStateWithLifecycle()
    val dayOfWeek by viewModel.dayOfWeek.collectAsStateWithLifecycle()
    val programs by viewModel.programs.collectAsStateWithLifecycle()
    val allExercises by viewModel.allExercises.collectAsStateWithLifecycle()
    val workoutId by viewModel.workoutIdFlow.collectAsStateWithLifecycle()

    val exercises = remember(programs, workoutId) {
        programs.flatMap { it.workouts }.firstOrNull { it.workout.id == workoutId }?.exercises.orEmpty()
    }
    var orderedExercises by remember { mutableStateOf(exercises) }
    var draggedId by remember { mutableStateOf<Long?>(null) }
    var dragDeltaY by remember { mutableFloatStateOf(0f) }
    var lastCommittedOrder by remember { mutableStateOf<List<Long>?>(null) }
    val itemHeights = remember { mutableStateMapOf<Long, Int>() }
    val currentOrderedExercises by rememberUpdatedState(orderedExercises)
    val currentIncomingExercises by rememberUpdatedState(exercises)
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current
    val spacingPx = with(density) { 12.dp.toPx() }
    val dragElevationPx = with(density) { 12.dp.toPx() }
    val cardShape = remember { RoundedCornerShape(22.dp) }

    LaunchedEffect(exercises, draggedId) {
        if (draggedId == null) {
            val incomingIds = exercises.map { it.id }
            val currentIds = orderedExercises.map { it.id }
            if (
                lastCommittedOrder == null ||
                incomingIds == lastCommittedOrder ||
                incomingIds.toSet() != currentIds.toSet()
            ) {
                orderedExercises = exercises
                lastCommittedOrder = null
            }
        }
    }

    var showPicker by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var workoutQrResult by remember { mutableStateOf<ProgramShareManager.QrExportResult?>(null) }

    Scaffold(containerColor = MaterialTheme.colorScheme.background) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = innerPadding.calculateTopPadding())
                .imePadding(),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                bottom = innerPadding.calculateBottomPadding() + 32.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                MyonicTopHeader(
                    title = stringResource(if (workoutId > 0L) R.string.feat_workout_edit_title else R.string.feat_workout_default_name),
                    onBack = onBack,
                    trailing = {
                        if (workoutId > 0L) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    onClick = {
                                        viewModel.prepareWorkoutQr(
                                            onReady = { workoutQrResult = it },
                                            onError = { msg -> error = msg },
                                        )
                                    },
                                ) {
                                    Icon(
                                        painterResource(R.drawable.ic_qr_code),
                                        contentDescription = stringResource(R.string.feat_qr_share_title),
                                    )
                                }
                                IconButton(onClick = { confirmDelete = true }) {
                                    Icon(
                                        painterResource(R.drawable.ic_delete),
                                        contentDescription = stringResource(R.string.feat_workout_delete_cd),
                                        tint = MaterialTheme.colorScheme.error,
                                    )
                                }
                            }
                        }
                    },
                )
            }
            item {
                MyonicCard {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        OutlinedTextField(
                            value = name,
                            onValueChange = { viewModel.setName(it); error = null },
                            label = { Text(stringResource(R.string.feat_workout_name_label)) },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Text(
                            stringResource(R.string.feat_workout_weekday_label),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(DayOfWeek.entries) { d ->
                                FilterChip(
                                    selected = dayOfWeek == d,
                                    onClick = {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        viewModel.setDayOfWeek(if (dayOfWeek == d) null else d)
                                    },
                                    label = { Text(DateTimeUtils.dayOfWeekShort(d)) },
                                )
                            }
                        }
                        error?.let {
                            Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    SectionKicker(
                        text = stringResource(R.string.feat_workout_exercises_count, orderedExercises.size),
                        trailing = {
                            TextButton(onClick = {
                                viewModel.ensureSavedThen(
                                    onSaved = { showPicker = true },
                                    onError = { error = it },
                                )
                            }) { Text(stringResource(R.string.feat_action_plus_add)) }
                        },
                    )
                    if (orderedExercises.size > 1) {
                        Text(
                            text = stringResource(R.string.feat_workout_drag_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 4.dp),
                        )
                    }
                }
            }

            if (orderedExercises.isEmpty()) {
                item {
                    EmptyStateCard(
                        iconRes = R.drawable.ic_dumbbell,
                        title = stringResource(R.string.feat_workout_empty_title),
                        subtitle = stringResource(R.string.feat_workout_empty_subtitle),
                        actionLabel = stringResource(R.string.feat_exercises_add),
                        onAction = {
                            viewModel.ensureSavedThen(
                                onSaved = { showPicker = true },
                                onError = { error = it },
                            )
                        },
                    )
                }
            } else {
                itemsIndexed(orderedExercises, key = { _, pe -> pe.id }) { idx, pe ->
                    val isDragged = draggedId == pe.id
                    val cardContainerColor = if (isDragged) {
                        MaterialTheme.colorScheme.surfaceContainerHighest
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerLow
                    }
                    MyonicCard(
                        modifier = Modifier
                            .then(if (!isDragged) Modifier.animateItem(fadeInSpec = null, fadeOutSpec = null) else Modifier)
                            .zIndex(if (isDragged) 10f else 0f)
                            .onSizeChanged { itemHeights[pe.id] = it.height }
                            .graphicsLayer {
                                translationY = if (isDragged) dragDeltaY else 0f
                                val scale = if (isDragged) 1.025f else 1f
                                scaleX = scale
                                scaleY = scale
                                shadowElevation = if (isDragged) dragElevationPx else 0f
                                shape = cardShape
                                clip = false
                            }
                            .pointerInput(pe.id, orderedExercises.size > 1) {
                                if (orderedExercises.size <= 1) return@pointerInput
                                detectDragGesturesAfterLongPress(
                                    onDragStart = {
                                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                        draggedId = pe.id
                                        dragDeltaY = 0f
                                    },
                                    onDrag = { change, dragAmount ->
                                        change.consume()
                                        if (draggedId != pe.id) return@detectDragGesturesAfterLongPress
                                        dragDeltaY += dragAmount.y
                                        val listSnapshot = currentOrderedExercises
                                        val curIndex = listSnapshot.indexOfFirst { it.id == pe.id }
                                        if (curIndex == -1) return@detectDragGesturesAfterLongPress
                                        if (dragDeltaY > 0f && curIndex < listSnapshot.lastIndex) {
                                            val below = listSnapshot[curIndex + 1]
                                            val belowHeight = itemHeights[below.id] ?: itemHeights[pe.id] ?: 0
                                            val step = belowHeight + spacingPx
                                            if (step > 0f && dragDeltaY > step * 0.55f) {
                                                val mutable = listSnapshot.toMutableList()
                                                val moved = mutable.removeAt(curIndex)
                                                mutable.add(curIndex + 1, moved)
                                                orderedExercises = mutable
                                                dragDeltaY -= step
                                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            }
                                        } else if (dragDeltaY < 0f && curIndex > 0) {
                                            val above = listSnapshot[curIndex - 1]
                                            val aboveHeight = itemHeights[above.id] ?: itemHeights[pe.id] ?: 0
                                            val step = aboveHeight + spacingPx
                                            if (step > 0f && -dragDeltaY > step * 0.55f) {
                                                val mutable = listSnapshot.toMutableList()
                                                val moved = mutable.removeAt(curIndex)
                                                mutable.add(curIndex - 1, moved)
                                                orderedExercises = mutable
                                                dragDeltaY += step
                                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            }
                                        }
                                    },
                                    onDragEnd = {
                                        if (draggedId == pe.id) {
                                            val finalIds = currentOrderedExercises.map { it.id }
                                            lastCommittedOrder = finalIds
                                            draggedId = null
                                            dragDeltaY = 0f
                                            viewModel.reorderExercises(finalIds)
                                        }
                                    },
                                    onDragCancel = {
                                        if (draggedId == pe.id) {
                                            draggedId = null
                                            dragDeltaY = 0f
                                            orderedExercises = currentIncomingExercises
                                            lastCommittedOrder = null
                                        }
                                    },
                                )
                            },
                        containerColor = cardContainerColor,
                        onClick = { onEditExercise(workoutId, pe.exerciseId, pe.id) },
                        contentPadding = PaddingValues(12.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(30.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primaryContainer),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    "${idx + 1}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    ExerciseLocalization.displayName(context, pe.exerciseName),
                                    style = MaterialTheme.typography.titleSmall,
                                )
                                Text(
                                    formatLocalizedPlanSummary(
                                        context, pe.sets, pe.reps, pe.repsMax, pe.weight, pe.rpe, pe.rpeMax, pe.restSeconds
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            if (orderedExercises.size > 1) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_drag_indicator),
                                    contentDescription = stringResource(R.string.feat_workout_drag_cd),
                                    tint = if (isDragged) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                            IconButton(
                                onClick = { viewModel.removeExercise(pe.id) },
                                modifier = Modifier.size(38.dp),
                            ) {
                                Icon(
                                    painterResource(R.drawable.ic_close),
                                    contentDescription = stringResource(R.string.feat_action_remove),
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                }
            }

            item {
                Button(
                    onClick = { viewModel.ensureSavedThen({ onBack() }, { error = it }) },
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                ) { Text(stringResource(R.string.action_done), fontWeight = FontWeight.SemiBold) }
            }
        }
    }

    if (showPicker) {
        ExercisePickerSheet(
            exercises = allExercises,
            onSelect = { ex ->
                showPicker = false
                onEditExercise(workoutId, ex.id, 0L)
            },
            onDismiss = { showPicker = false },
        )
    }

    if (confirmDelete) {
        ConfirmActionDialog(
            title = stringResource(R.string.feat_workout_delete_title),
            message = stringResource(R.string.feat_workout_delete_msg),
            confirmLabel = stringResource(R.string.action_delete),
            isDestructive = true,
            onConfirm = { confirmDelete = false; viewModel.deleteWorkout(onBack) },
            onDismiss = { confirmDelete = false },
        )
    }

    workoutQrResult?.let { res ->
        ProgramQrShareDialog(
            result = res,
            onDismiss = { workoutQrResult = null },
        )
    }
}

@Composable
fun ProgramExerciseEditScreen(
    onBack: () -> Unit,
    viewModel: ProgramExerciseEditViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val exName by viewModel.exerciseName.collectAsStateWithLifecycle()
    val existing by viewModel.existing.collectAsStateWithLifecycle()
    val isEdit = viewModel.programExerciseId > 0L

    var setsText by remember { mutableStateOf("3") }
    var repsText by remember { mutableStateOf("8") }
    var repsMaxText by remember { mutableStateOf("") }
    var weightText by remember { mutableStateOf("") }
    var selectedRpe by remember { mutableStateOf<Double?>(null) }
    var restText by remember { mutableStateOf("120") }
    var notes by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(existing) {
        existing?.let { pe ->
            setsText = pe.sets.toString()
            repsText = pe.reps.toString()
            repsMaxText = pe.repsMax?.toString().orEmpty()
            weightText = pe.weight?.let { Formatters.numberCompact(it) }.orEmpty()
            selectedRpe = pe.rpe
            restText = pe.restSeconds?.toString().orEmpty()
            notes = pe.notes
        }
    }

    Scaffold(containerColor = MaterialTheme.colorScheme.background) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = innerPadding.calculateTopPadding())
                .imePadding(),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                bottom = innerPadding.calculateBottomPadding() + 32.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                MyonicTopHeader(
                    title = stringResource(R.string.feat_prog_ex_title),
                    subtitle = if (exName.isBlank()) stringResource(R.string.feat_exercise_fallback)
                    else ExerciseLocalization.displayName(context, exName),
                    onBack = onBack,
                )
            }
            item {
                MyonicCard {
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        StepperField(
                            label = stringResource(R.string.feat_prog_ex_sets),
                            valueText = setsText,
                            onValueChange = { setsText = it.filter(Char::isDigit) },
                            onDecrement = { setsText = ((setsText.toIntOrNull() ?: 1) - 1).coerceAtLeast(1).toString() },
                            onIncrement = { setsText = ((setsText.toIntOrNull() ?: 1) + 1).coerceAtMost(30).toString() },
                            keyboardType = KeyboardType.Number,
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.Bottom,
                        ) {
                            StepperField(
                                label = stringResource(R.string.feat_prog_ex_reps_min),
                                valueText = repsText,
                                onValueChange = { repsText = it.filter(Char::isDigit) },
                                onDecrement = { repsText = ((repsText.toIntOrNull() ?: 1) - 1).coerceAtLeast(1).toString() },
                                onIncrement = { repsText = ((repsText.toIntOrNull() ?: 1) + 1).coerceAtMost(100).toString() },
                                keyboardType = KeyboardType.Number,
                                modifier = Modifier.weight(1.25f),
                            )
                            Column(
                                modifier = Modifier.weight(0.75f),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    text = stringResource(R.string.feat_prog_ex_reps_max),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                OutlinedTextField(
                                    value = repsMaxText,
                                    onValueChange = { repsMaxText = it.filter(Char::isDigit) },
                                    placeholder = {
                                        Text(
                                            text = "—",
                                            textAlign = TextAlign.Center,
                                            modifier = Modifier.fillMaxWidth(),
                                        )
                                    },
                                    singleLine = true,
                                    textStyle = MaterialTheme.typography.titleMedium.copy(
                                        textAlign = TextAlign.Center,
                                        fontWeight = FontWeight.SemiBold,
                                    ),
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                        StepperField(
                            label = stringResource(R.string.feat_prog_ex_weight),
                            valueText = weightText,
                            onValueChange = { weightText = it },
                            onDecrement = {
                                val v = ((Formatters.parseDecimal(weightText) ?: 0.0) - 2.5).coerceAtLeast(0.0)
                                weightText = if (v == 0.0) "" else Formatters.numberCompact(v)
                            },
                            onIncrement = {
                                val v = (Formatters.parseDecimal(weightText) ?: 0.0) + 2.5
                                weightText = Formatters.numberCompact(v)
                            },
                        )
                        val noneLabel = stringResource(R.string.action_none)
                        LabeledStepSlider(
                            label = stringResource(R.string.feat_prog_ex_rpe),
                            valueText = selectedRpe?.let { Formatters.rpe(it) } ?: noneLabel,
                            value = selectedRpe?.toFloat() ?: 5.5f,
                            valueRange = 5.5f..10.0f,
                            stepSize = 0.5f,
                            minLabel = noneLabel,
                            maxLabel = "10",
                            onValueChange = { v ->
                                selectedRpe = if (v <= 5.55f) null else v.toDouble()
                            },
                        )
                        run {
                            val restSec = restText.toIntOrNull()?.coerceIn(0, 600) ?: 0
                            LabeledStepSlider(
                                label = stringResource(R.string.feat_prog_ex_rest),
                                valueText = if (restSec <= 0) stringResource(R.string.feat_default_full) else Formatters.restSeconds(restSec),
                                value = restSec.toFloat(),
                                valueRange = 0f..600f,
                                stepSize = 30f,
                                minLabel = stringResource(R.string.action_default),
                                maxLabel = Formatters.restSeconds(600),
                                onValueChange = { v ->
                                    val sec = kotlin.math.round(v).toInt().coerceIn(0, 600)
                                    restText = if (sec == 0) "" else sec.toString()
                                },
                            )
                        }
                        OutlinedTextField(
                            value = notes,
                            onValueChange = { notes = it },
                            label = { Text(stringResource(R.string.feat_notes)) },
                            minLines = 2,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth(),
                        )
                        error?.let {
                            Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
            item {
                Button(
                    onClick = {
                        viewModel.save(
                            sets = setsText.toIntOrNull() ?: 0,
                            reps = repsText.toIntOrNull() ?: 0,
                            repsMax = repsMaxText.toIntOrNull(),
                            weight = Formatters.parseDecimal(weightText),
                            rpe = selectedRpe,
                            rpeMax = existing?.rpeMax?.takeIf { max -> selectedRpe != null && max > selectedRpe!! },
                            restSeconds = restText.toIntOrNull()?.takeIf { it > 0 },
                            notes = notes,
                            onSaved = onBack,
                            onError = { error = it },
                        )
                    },
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                ) { Text(stringResource(R.string.feat_prog_ex_save), fontWeight = FontWeight.SemiBold) }
            }
            if (isEdit) {
                item {
                    FilledTonalButton(
                        onClick = { viewModel.delete(onBack) },
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer,
                            contentColor = MaterialTheme.colorScheme.onErrorContainer,
                        ),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                    ) { Text(stringResource(R.string.feat_prog_ex_remove)) }
                }
            }
        }
    }
}

private fun formatLocalizedPlanSummary(
    context: Context,
    sets: Int?,
    reps: Int?,
    repsMax: Int?,
    weight: Double?,
    rpe: Double?,
    rpeMax: Double?,
    restSeconds: Int?,
): String {
    val parts = mutableListOf<String>()
    if (sets != null && reps != null) {
        val repsPart = if (repsMax != null && repsMax > reps) "$reps–$repsMax" else "$reps"
        parts += "$sets×$repsPart"
    }
    if (weight != null && weight > 0) {
        parts += Formatters.weight(weight)
    }
    if (rpe != null) {
        val rpePart = if (rpeMax != null && rpeMax > rpe) {
            "RPE ${Formatters.rpe(rpe)}–${Formatters.rpe(rpeMax)}"
        } else {
            "RPE ${Formatters.rpe(rpe)}"
        }
        parts += rpePart
    }
    if (restSeconds != null && restSeconds > 0) {
        parts += context.getString(R.string.feat_plan_rest_part, Formatters.restSeconds(restSeconds))
    }
    return parts.joinToString(" • ")
}
