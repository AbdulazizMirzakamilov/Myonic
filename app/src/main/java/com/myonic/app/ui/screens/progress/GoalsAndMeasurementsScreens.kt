package com.myonic.app.ui.screens.progress

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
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
import com.myonic.app.core.notification.MyonicNotificationService
import com.myonic.app.core.time.DateTimeUtils
import com.myonic.app.data.repository.BodyMeasurementRepository
import com.myonic.app.data.repository.ExerciseRepository
import com.myonic.app.data.repository.GoalRepository
import com.myonic.app.domain.model.BodyMeasurementModel
import com.myonic.app.domain.model.BodyPartMetric
import com.myonic.app.domain.model.ExerciseModel
import com.myonic.app.domain.model.GoalModel
import com.myonic.app.domain.model.GoalStatus
import com.myonic.app.domain.model.GoalType
import com.myonic.app.ui.components.ConfirmActionDialog
import com.myonic.app.ui.components.EmptyStateCard
import com.myonic.app.ui.components.MyonicCard
import com.myonic.app.ui.components.MyonicTopHeader
import com.myonic.app.ui.components.SectionKicker
import com.myonic.app.ui.components.StatTile
import com.myonic.app.ui.components.StatusBadge
import com.myonic.app.ui.components.StepperField
import com.myonic.app.ui.components.WeightTrendChart
import com.myonic.app.ui.screens.exercises.ExercisePickerSheet
import com.myonic.app.ui.theme.MyonicTheme
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import javax.inject.Inject

// ---------------- ViewModels ----------------

@HiltViewModel
class GoalsViewModel @Inject constructor(
    private val goalRepo: GoalRepository,
) : ViewModel() {
    val goals: StateFlow<List<GoalModel>> = goalRepo.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun deleteGoal(id: Long) {
        viewModelScope.launch { goalRepo.delete(id) }
    }
}

@HiltViewModel
class GoalEditViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val goalRepo: GoalRepository,
    exerciseRepo: ExerciseRepository,
    private val appStrings: AppStrings,
) : ViewModel() {
    val goalId: Long = savedStateHandle.get<Long>("goalId") ?: 0L
    val exercises: StateFlow<List<ExerciseModel>> = exerciseRepo.observeActive()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _loaded = MutableStateFlow<GoalModel?>(null)
    val loaded: StateFlow<GoalModel?> = _loaded.asStateFlow()

    init {
        if (goalId > 0L) {
            viewModelScope.launch { _loaded.value = goalRepo.getById(goalId) }
        }
    }

    suspend fun suggestStart(type: GoalType, exId: Long?, metric: BodyPartMetric?): Double =
        goalRepo.suggestCurrentValue(type, exId, metric)

    fun save(model: GoalModel, onDone: () -> Unit, onError: (String) -> Unit) {
        viewModelScope.launch {
            runCatching { goalRepo.save(model.copy(id = goalId)) }
                .onSuccess { onDone() }
                .onFailure { onError(it.message ?: appStrings.get(R.string.feat_error_save)) }
        }
    }

    fun delete(onDone: () -> Unit) {
        viewModelScope.launch {
            if (goalId > 0L) goalRepo.delete(goalId)
            onDone()
        }
    }
}

@HiltViewModel
class BodyMeasurementsViewModel @Inject constructor(
    val measurementRepo: BodyMeasurementRepository,
    private val notificationService: MyonicNotificationService,
) : ViewModel() {
    val measurements: StateFlow<List<BodyMeasurementModel>> = measurementRepo.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun delete(id: Long) {
        viewModelScope.launch {
            measurementRepo.delete(id)
            runCatching { notificationService.syncScheduledReminders() }
        }
    }
}

@HiltViewModel
class BodyMeasurementEditViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val measurementRepo: BodyMeasurementRepository,
    private val notificationService: MyonicNotificationService,
    private val appStrings: AppStrings,
) : ViewModel() {
    val measurementId: Long = savedStateHandle.get<Long>("measurementId") ?: 0L
    private val _loaded = MutableStateFlow<BodyMeasurementModel?>(null)
    val loaded: StateFlow<BodyMeasurementModel?> = _loaded.asStateFlow()

    init {
        viewModelScope.launch {
            if (measurementId > 0L) {
                _loaded.value = measurementRepo.getById(measurementId)
            } else {
                val latest = measurementRepo.getLatest()
                _loaded.value = BodyMeasurementModel(
                    id = 0L,
                    date = LocalDate.now(),
                    weightKg = latest?.weightKg ?: 75.0,
                )
            }
        }
    }

    fun save(model: BodyMeasurementModel, onDone: () -> Unit, onError: (String) -> Unit) {
        viewModelScope.launch {
            runCatching {
                measurementRepo.save(model.copy(id = measurementId))
                runCatching { notificationService.syncScheduledReminders() }
            }.onSuccess { onDone() }
                .onFailure { onError(it.message ?: appStrings.get(R.string.feat_error_save)) }
        }
    }

    fun delete(onDone: () -> Unit) {
        viewModelScope.launch {
            if (measurementId > 0L) {
                measurementRepo.delete(measurementId)
                runCatching { notificationService.syncScheduledReminders() }
            }
            onDone()
        }
    }
}

// ---------------- Screens ----------------

@Composable
fun GoalsScreen(
    onBack: () -> Unit,
    onCreateGoal: () -> Unit,
    onEditGoal: (Long) -> Unit,
    viewModel: GoalsViewModel = hiltViewModel(),
) {
    val goals by viewModel.goals.collectAsStateWithLifecycle()
    val active = remember(goals) { goals.filter { it.status == GoalStatus.ACTIVE } }
    val done = remember(goals) { goals.filter { it.status != GoalStatus.ACTIVE } }
    var deletingId by remember { mutableStateOf<Long?>(null) }
    val semantic = MyonicTheme.semantic

    Scaffold(
        floatingActionButton = {
            FloatingActionButton(onClick = onCreateGoal, shape = RoundedCornerShape(18.dp)) {
                Icon(painterResource(R.drawable.ic_add), contentDescription = stringResource(R.string.feat_goal_new_title))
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
                bottom = innerPadding.calculateBottomPadding() + 92.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                MyonicTopHeader(title = stringResource(R.string.feat_goals_title), subtitle = RussianPlural.goals(goals.size), onBack = onBack)
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    StatTile(stringResource(R.string.feat_goals_active_stat), active.size.toString(), valueColor = MaterialTheme.colorScheme.primary, modifier = Modifier.weight(1f))
                    StatTile(stringResource(R.string.feat_goals_achieved_stat), done.count { it.status == GoalStatus.ACHIEVED }.toString(), valueColor = semantic.success, modifier = Modifier.weight(1f))
                }
            }
            if (goals.isEmpty()) {
                item {
                    EmptyStateCard(
                        iconRes = R.drawable.ic_flag,
                        title = stringResource(R.string.feat_goals_empty_title),
                        subtitle = stringResource(R.string.feat_goals_empty_subtitle),
                        actionLabel = stringResource(R.string.feat_goals_create),
                        onAction = onCreateGoal,
                    )
                }
            }
            if (active.isNotEmpty()) {
                item { SectionKicker(stringResource(R.string.feat_stat_active_goals)) }
                items(active, key = { it.id }) { g ->
                    GoalCard(g, onClick = { onEditGoal(g.id) }, onDelete = { deletingId = g.id })
                }
            }
            if (done.isNotEmpty()) {
                item { SectionKicker(stringResource(R.string.feat_goals_done_section)) }
                items(done, key = { it.id }) { g ->
                    GoalCard(g, onClick = { onEditGoal(g.id) }, onDelete = { deletingId = g.id }, dimmed = true)
                }
            }
        }
    }

    deletingId?.let { id ->
        ConfirmActionDialog(
            title = stringResource(R.string.feat_goal_delete_title),
            message = stringResource(R.string.feat_goal_delete_msg),
            confirmLabel = stringResource(R.string.action_delete),
            isDestructive = true,
            onConfirm = { deletingId = null; viewModel.deleteGoal(id) },
            onDismiss = { deletingId = null },
        )
    }
}

@Composable
private fun GoalCard(
    g: GoalModel,
    onClick: () -> Unit,
    onDelete: () -> Unit,
    dimmed: Boolean = false,
) {
    val semantic = MyonicTheme.semantic
    MyonicCard(modifier = Modifier.alpha(if (dimmed) 0.85f else 1f), onClick = onClick) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                StatusBadge(
                    text = if (g.status == GoalStatus.ACHIEVED) stringResource(R.string.goal_status_achieved)
                    else stringResource(g.type.labelRes),
                    containerColor = if (g.status == GoalStatus.ACHIEVED) semantic.successContainer else MaterialTheme.colorScheme.primaryContainer,
                    contentColor = if (g.status == GoalStatus.ACHIEVED) semantic.success else MaterialTheme.colorScheme.primary,
                )
                IconButton(onClick = onDelete, modifier = Modifier.size(34.dp)) {
                    Icon(
                        painterResource(R.drawable.ic_delete),
                        contentDescription = stringResource(R.string.feat_goal_delete),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
            Text(g.title, style = MaterialTheme.typography.titleMedium)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "${Formatters.numberCompact(g.currentValue)} / ${Formatters.numberCompact(g.targetValue)} ${localizedGoalUnit(g)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = "${g.progressPercent}%",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (g.status == GoalStatus.ACHIEVED) semantic.success else MaterialTheme.colorScheme.primary,
                )
            }
            LinearProgressIndicator(
                progress = { g.progressFraction },
                modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)),
                color = if (g.status == GoalStatus.ACHIEVED) semantic.success else MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            )
            g.targetDate?.let { td ->
                Text(
                    text = stringResource(R.string.feat_goal_deadline_fmt, DateTimeUtils.formatFullDate(td)),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GoalEditScreen(
    onBack: () -> Unit,
    viewModel: GoalEditViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val loaded by viewModel.loaded.collectAsStateWithLifecycle()
    val exercises by viewModel.exercises.collectAsStateWithLifecycle()
    val isEdit = viewModel.goalId > 0L
    val haptics = LocalHapticFeedback.current

    var type by remember { mutableStateOf(GoalType.EXERCISE_WEIGHT) }
    var selectedEx by remember { mutableStateOf<ExerciseModel?>(null) }
    var bodyPart by remember { mutableStateOf(BodyPartMetric.WAIST) }
    var title by remember { mutableStateOf("") }
    var startText by remember { mutableStateOf("0") }
    var targetText by remember { mutableStateOf("100") }
    var hasDeadline by remember { mutableStateOf(false) }
    var targetDate by remember { mutableStateOf(LocalDate.now().plusMonths(3)) }
    var notes by remember { mutableStateOf("") }
    var showExPicker by remember { mutableStateOf(false) }
    var showDatePicker by remember { mutableStateOf(false) }
    var showDelete by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var initializedFromDb by remember { mutableStateOf(false) }

    LaunchedEffect(loaded, exercises) {
        val g = loaded ?: return@LaunchedEffect
        if (!initializedFromDb) {
            type = g.type
            title = g.title
            startText = Formatters.numberCompact(g.startValue)
            targetText = Formatters.numberCompact(g.targetValue)
            hasDeadline = g.targetDate != null
            g.targetDate?.let { targetDate = it }
            notes = g.notes
            BodyPartMetric.fromKey(g.bodyPart)?.let { bodyPart = it }
            initializedFromDb = true
        }
        if (selectedEx == null && g.exerciseId != null) {
            selectedEx = exercises.firstOrNull { it.id == g.exerciseId }
        }
    }

    LaunchedEffect(type, selectedEx, bodyPart) {
        if (!isEdit) {
            val suggested = viewModel.suggestStart(type, selectedEx?.id, bodyPart)
            if (suggested > 0) startText = Formatters.numberCompact(suggested)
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
                bottom = innerPadding.calculateBottomPadding() + 36.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                MyonicTopHeader(
                    title = stringResource(if (isEdit) R.string.feat_goal_edit_title else R.string.feat_goal_new_title),
                    onBack = onBack,
                )
            }
            item {
                MyonicCard {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        var typeExpanded by remember { mutableStateOf(false) }
                        ExposedDropdownMenuBox(expanded = typeExpanded, onExpandedChange = { typeExpanded = it }) {
                            OutlinedTextField(
                                value = stringResource(type.labelRes),
                                onValueChange = {},
                                readOnly = true,
                                label = { Text(stringResource(R.string.feat_goal_type_label)) },
                                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(typeExpanded) },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth().menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable),
                            )
                            ExposedDropdownMenu(expanded = typeExpanded, onDismissRequest = { typeExpanded = false }) {
                                GoalType.entries.forEach { t ->
                                    DropdownMenuItem(text = { Text(stringResource(t.labelRes)) }, onClick = { type = t; typeExpanded = false })
                                }
                            }
                        }

                        if (type == GoalType.EXERCISE_WEIGHT) {
                            OutlinedButton(
                                onClick = { showExPicker = true },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth().height(50.dp),
                            ) {
                                Text(
                                    selectedEx?.let { ExerciseLocalization.displayName(context, it.name) }
                                        ?: stringResource(R.string.feat_goal_pick_exercise)
                                )
                            }
                        }
                        if (type == GoalType.BODY_MEASUREMENT) {
                            var bpExpanded by remember { mutableStateOf(false) }
                            ExposedDropdownMenuBox(expanded = bpExpanded, onExpandedChange = { bpExpanded = it }) {
                                OutlinedTextField(
                                    value = stringResource(bodyPart.labelRes),
                                    onValueChange = {},
                                    readOnly = true,
                                    label = { Text(stringResource(R.string.feat_goal_metric_label)) },
                                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(bpExpanded) },
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.fillMaxWidth().menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable),
                                )
                                ExposedDropdownMenu(expanded = bpExpanded, onDismissRequest = { bpExpanded = false }) {
                                    BodyPartMetric.entries.forEach { m ->
                                        DropdownMenuItem(
                                            text = { Text("${stringResource(m.labelRes)} (${stringResource(m.unitRes)})") },
                                            onClick = { bodyPart = m; bpExpanded = false },
                                        )
                                    }
                                }
                            }
                        }

                        OutlinedTextField(
                            value = title,
                            onValueChange = { title = it; error = null },
                            label = { Text(stringResource(R.string.feat_goal_name_label)) },
                            placeholder = { Text(stringResource(R.string.feat_goal_name_placeholder)) },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth(),
                        )

                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedTextField(
                                value = startText,
                                onValueChange = { startText = it },
                                label = { Text(stringResource(R.string.feat_goal_start_label)) },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.weight(1f),
                            )
                            OutlinedTextField(
                                value = targetText,
                                onValueChange = { targetText = it },
                                label = { Text(stringResource(R.string.feat_goal_target_label)) },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.weight(1f),
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(stringResource(R.string.feat_goal_deadline_switch), style = MaterialTheme.typography.bodyMedium)
                            Switch(
                                checked = hasDeadline,
                                onCheckedChange = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    hasDeadline = it
                                },
                            )
                        }
                        if (hasDeadline) {
                            OutlinedButton(
                                onClick = { showDatePicker = true },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) { Text(stringResource(R.string.feat_goal_deadline_fmt, DateTimeUtils.formatFullDate(targetDate))) }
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
                        val start = Formatters.parseDecimal(startText) ?: 0.0
                        val target = Formatters.parseDecimal(targetText)
                        if (target == null || target <= 0.0) {
                            error = context.getString(R.string.feat_goal_invalid_target)
                            return@Button
                        }
                        if (type == GoalType.EXERCISE_WEIGHT && selectedEx == null && loaded?.exerciseId == null) {
                            error = context.getString(R.string.feat_goal_select_ex_error)
                            return@Button
                        }
                        val currentVal = loaded?.currentValue ?: start
                        val exDisplay = selectedEx?.let { ExerciseLocalization.displayName(context, it.name) }
                            ?: loaded?.exerciseName?.let { ExerciseLocalization.displayName(context, it) }
                            ?: context.getString(R.string.feat_exercise_fallback)
                        val draft = GoalModel(
                            id = viewModel.goalId,
                            title = title.ifBlank {
                                val targetStr = Formatters.numberCompact(target)
                                when (type) {
                                    GoalType.EXERCISE_WEIGHT -> context.getString(R.string.feat_goal_auto_exercise, exDisplay, targetStr)
                                    GoalType.BODY_WEIGHT -> context.getString(R.string.feat_goal_auto_body_weight, targetStr)
                                    GoalType.BODY_MEASUREMENT -> context.getString(
                                        R.string.feat_goal_auto_measurement,
                                        context.getString(bodyPart.labelRes),
                                        targetStr,
                                        context.getString(bodyPart.unitRes),
                                    )
                                    GoalType.WORKOUTS_FREQUENCY -> context.getString(R.string.feat_goal_auto_frequency, targetStr)
                                }
                            },
                            type = type,
                            exerciseId = selectedEx?.id ?: loaded?.exerciseId,
                            exerciseName = selectedEx?.name ?: loaded?.exerciseName,
                            bodyPart = bodyPart.key,
                            startValue = start,
                            targetValue = target,
                            currentValue = currentVal,
                            targetDate = if (hasDeadline) targetDate else null,
                            status = loaded?.status ?: GoalStatus.ACTIVE,
                            notes = notes,
                            createdAtEpochMillis = loaded?.createdAtEpochMillis ?: 0L,
                            achievedAtEpochMillis = loaded?.achievedAtEpochMillis,
                        )
                        val resolvedStatus = when {
                            draft.isTargetMet -> GoalStatus.ACHIEVED
                            loaded?.status == GoalStatus.ACHIEVED -> GoalStatus.ACTIVE
                            else -> draft.status
                        }
                        viewModel.save(
                            draft.copy(
                                status = resolvedStatus,
                                achievedAtEpochMillis = if (resolvedStatus == GoalStatus.ACHIEVED) {
                                    loaded?.achievedAtEpochMillis ?: System.currentTimeMillis()
                                } else null,
                            ),
                            onDone = onBack,
                            onError = { error = it },
                        )
                    },
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                ) { Text(stringResource(R.string.feat_goal_save), fontWeight = FontWeight.SemiBold) }
            }
            if (isEdit) {
                item {
                    FilledTonalButton(
                        onClick = { showDelete = true },
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer,
                            contentColor = MaterialTheme.colorScheme.onErrorContainer,
                        ),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                    ) { Text(stringResource(R.string.feat_goal_delete)) }
                }
            }
        }
    }

    if (showExPicker) {
        ExercisePickerSheet(
            exercises = exercises,
            onSelect = { selectedEx = it; showExPicker = false },
            onDismiss = { showExPicker = false },
        )
    }

    if (showDatePicker) {
        val state = rememberDatePickerState(
            initialSelectedDateMillis = targetDate.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let {
                        targetDate = Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()
                    }
                    showDatePicker = false
                }) { Text(stringResource(R.string.action_done)) }
            },
            dismissButton = { TextButton(onClick = { showDatePicker = false }) { Text(stringResource(R.string.action_cancel)) } },
        ) { DatePicker(state = state) }
    }

    if (showDelete) {
        ConfirmActionDialog(
            title = stringResource(R.string.feat_goal_delete_title),
            message = stringResource(R.string.feat_goal_delete_msg),
            confirmLabel = stringResource(R.string.action_delete),
            isDestructive = true,
            onConfirm = { showDelete = false; viewModel.delete(onBack) },
            onDismiss = { showDelete = false },
        )
    }
}

@Composable
fun BodyMeasurementsScreen(
    onBack: () -> Unit,
    onAdd: () -> Unit,
    onEdit: (Long) -> Unit,
    viewModel: BodyMeasurementsViewModel = hiltViewModel(),
) {
    val list by viewModel.measurements.collectAsStateWithLifecycle()
    val haptics = LocalHapticFeedback.current
    val periods = listOf(
        30 to R.string.period_1m,
        90 to R.string.period_3m,
        180 to R.string.period_6m,
        0 to R.string.period_all_short,
    )
    var selectedDays by remember { mutableIntStateOf(90) }
    var deletingId by remember { mutableStateOf<Long?>(null) }

    val (points, stats) = remember(list, selectedDays) {
        viewModel.measurementRepo.computeTrend(list, selectedDays)
    }

    Scaffold(
        floatingActionButton = {
            FloatingActionButton(onClick = onAdd, shape = RoundedCornerShape(18.dp)) {
                Icon(painterResource(R.drawable.ic_add), contentDescription = stringResource(R.string.feat_meas_new_title))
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
                bottom = innerPadding.calculateBottomPadding() + 92.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                MyonicTopHeader(
                    title = stringResource(R.string.feat_measurements_title),
                    subtitle = RussianPlural.measurements(list.size),
                    onBack = onBack,
                )
            }
            if (stats != null) {
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        StatTile(stringResource(R.string.feat_meas_current), Formatters.weight(stats.currentWeight), Modifier.weight(1f))
                        StatTile(
                            stringResource(R.string.feat_meas_change),
                            Formatters.signedWeightDelta(stats.deltaKg),
                            valueColor = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
            item {
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    periods.forEachIndexed { idx, (days, labelRes) ->
                        SegmentedButton(
                            selected = selectedDays == days,
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                selectedDays = days
                            },
                            shape = SegmentedButtonDefaults.itemShape(idx, periods.size),
                        ) { Text(stringResource(labelRes)) }
                    }
                }
            }
            item {
                MyonicCard {
                    Text(stringResource(R.string.feat_meas_weight_trend), style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(8.dp))
                    WeightTrendChart(points = points)
                }
            }

            item { SectionKicker(stringResource(R.string.feat_meas_history_kicker)) }

            if (list.isEmpty()) {
                item {
                    EmptyStateCard(
                        iconRes = R.drawable.ic_scale,
                        title = stringResource(R.string.feat_meas_empty_title),
                        subtitle = stringResource(R.string.feat_meas_empty_subtitle),
                        actionLabel = stringResource(R.string.feat_meas_add),
                        onAction = onAdd,
                    )
                }
            } else {
                items(list, key = { it.id }) { m ->
                    MyonicCard(
                        onClick = { onEdit(m.id) },
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(Formatters.weight(m.weightKg), style = MaterialTheme.typography.titleMedium)
                                Text(
                                    DateTimeUtils.formatFullDate(m.date),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            m.bodyFatPercentage?.let { bf ->
                                StatusBadge(
                                    text = "${Formatters.numberCompact(bf)}%",
                                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                                    contentColor = MaterialTheme.colorScheme.primary,
                                )
                            }
                            IconButton(onClick = { deletingId = m.id }, modifier = Modifier.size(36.dp)) {
                                Icon(
                                    painterResource(R.drawable.ic_delete),
                                    contentDescription = stringResource(R.string.feat_meas_delete),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    deletingId?.let { id ->
        ConfirmActionDialog(
            title = stringResource(R.string.feat_meas_delete_title),
            message = stringResource(R.string.feat_meas_delete_msg),
            confirmLabel = stringResource(R.string.action_delete),
            isDestructive = true,
            onConfirm = { deletingId = null; viewModel.delete(id) },
            onDismiss = { deletingId = null },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BodyMeasurementEditScreen(
    onBack: () -> Unit,
    viewModel: BodyMeasurementEditViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val loaded by viewModel.loaded.collectAsStateWithLifecycle()
    val isEdit = viewModel.measurementId > 0L

    var date by remember { mutableStateOf(LocalDate.now()) }
    var weightText by remember { mutableStateOf("75") }
    var bodyFatText by remember { mutableStateOf("") }
    var neckText by remember { mutableStateOf("") }
    var chestText by remember { mutableStateOf("") }
    var waistText by remember { mutableStateOf("") }
    var hipsText by remember { mutableStateOf("") }
    var bicepsText by remember { mutableStateOf("") }
    var thighText by remember { mutableStateOf("") }
    var calfText by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var showDatePicker by remember { mutableStateOf(false) }
    var showDelete by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(loaded) {
        loaded?.let { m ->
            date = m.date
            weightText = Formatters.numberCompact(m.weightKg)
            bodyFatText = m.bodyFatPercentage?.let { Formatters.numberCompact(it) }.orEmpty()
            neckText = m.neckCm?.let { Formatters.numberCompact(it) }.orEmpty()
            chestText = m.chestCm?.let { Formatters.numberCompact(it) }.orEmpty()
            waistText = m.waistCm?.let { Formatters.numberCompact(it) }.orEmpty()
            hipsText = m.hipsCm?.let { Formatters.numberCompact(it) }.orEmpty()
            bicepsText = m.bicepsCm?.let { Formatters.numberCompact(it) }.orEmpty()
            thighText = m.thighCm?.let { Formatters.numberCompact(it) }.orEmpty()
            calfText = m.calfCm?.let { Formatters.numberCompact(it) }.orEmpty()
            notes = m.notes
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
                bottom = innerPadding.calculateBottomPadding() + 36.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                MyonicTopHeader(
                    title = stringResource(if (isEdit) R.string.feat_meas_edit_title else R.string.feat_meas_new_title),
                    onBack = onBack,
                )
            }
            item {
                MyonicCard {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        StepperField(
                            label = stringResource(R.string.feat_body_weight_kg_label),
                            valueText = weightText,
                            onValueChange = { weightText = it; error = null },
                            onDecrement = {
                                val next = ((Formatters.parseDecimal(weightText) ?: 75.0) - 0.5).coerceAtLeast(20.0)
                                weightText = Formatters.numberCompact(next)
                            },
                            onIncrement = {
                                val next = ((Formatters.parseDecimal(weightText) ?: 75.0) + 0.5).coerceAtMost(350.0)
                                weightText = Formatters.numberCompact(next)
                            },
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                            OutlinedButton(
                                onClick = { showDatePicker = true },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.weight(1f),
                            ) { Text(DateTimeUtils.formatFullDate(date)) }
                            OutlinedTextField(
                                value = bodyFatText,
                                onValueChange = { bodyFatText = it },
                                label = { Text(stringResource(R.string.feat_meas_body_fat_label)) },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.weight(0.75f),
                            )
                        }
                    }
                }
            }
            item {
                MyonicCard {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(stringResource(R.string.feat_meas_girths_title), style = MaterialTheme.typography.titleSmall)
                        val decKeyboard = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedTextField(neckText, { neckText = it }, label = { Text(stringResource(R.string.body_part_neck)) }, singleLine = true, keyboardOptions = decKeyboard, shape = RoundedCornerShape(12.dp), modifier = Modifier.weight(1f))
                            OutlinedTextField(chestText, { chestText = it }, label = { Text(stringResource(R.string.body_part_chest)) }, singleLine = true, keyboardOptions = decKeyboard, shape = RoundedCornerShape(12.dp), modifier = Modifier.weight(1f))
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedTextField(waistText, { waistText = it }, label = { Text(stringResource(R.string.body_part_waist)) }, singleLine = true, keyboardOptions = decKeyboard, shape = RoundedCornerShape(12.dp), modifier = Modifier.weight(1f))
                            OutlinedTextField(hipsText, { hipsText = it }, label = { Text(stringResource(R.string.body_part_hips)) }, singleLine = true, keyboardOptions = decKeyboard, shape = RoundedCornerShape(12.dp), modifier = Modifier.weight(1f))
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedTextField(bicepsText, { bicepsText = it }, label = { Text(stringResource(R.string.body_part_biceps)) }, singleLine = true, keyboardOptions = decKeyboard, shape = RoundedCornerShape(12.dp), modifier = Modifier.weight(1f))
                            OutlinedTextField(thighText, { thighText = it }, label = { Text(stringResource(R.string.body_part_thigh)) }, singleLine = true, keyboardOptions = decKeyboard, shape = RoundedCornerShape(12.dp), modifier = Modifier.weight(1f))
                        }
                        OutlinedTextField(calfText, { calfText = it }, label = { Text(stringResource(R.string.body_part_calf)) }, singleLine = true, keyboardOptions = decKeyboard, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(notes, { notes = it }, label = { Text(stringResource(R.string.feat_notes)) }, minLines = 2, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth())
                        error?.let {
                            Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
            item {
                Button(
                    onClick = {
                        val w = Formatters.parseDecimal(weightText)
                        if (w == null || w !in 20.0..350.0) {
                            error = context.getString(R.string.feat_meas_invalid_weight)
                            return@Button
                        }
                        viewModel.save(
                            BodyMeasurementModel(
                                id = viewModel.measurementId,
                                date = date,
                                weightKg = w,
                                bodyFatPercentage = Formatters.parseDecimal(bodyFatText),
                                neckCm = Formatters.parseDecimal(neckText),
                                chestCm = Formatters.parseDecimal(chestText),
                                waistCm = Formatters.parseDecimal(waistText),
                                hipsCm = Formatters.parseDecimal(hipsText),
                                bicepsCm = Formatters.parseDecimal(bicepsText),
                                thighCm = Formatters.parseDecimal(thighText),
                                calfCm = Formatters.parseDecimal(calfText),
                                notes = notes,
                                createdAtEpochMillis = loaded?.createdAtEpochMillis ?: 0L,
                            ),
                            onDone = onBack,
                            onError = { error = it },
                        )
                    },
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                ) { Text(stringResource(R.string.feat_meas_save), fontWeight = FontWeight.SemiBold) }
            }
            if (isEdit) {
                item {
                    FilledTonalButton(
                        onClick = { showDelete = true },
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer,
                            contentColor = MaterialTheme.colorScheme.onErrorContainer,
                        ),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                    ) { Text(stringResource(R.string.feat_meas_delete)) }
                }
            }
        }
    }

    if (showDatePicker) {
        val state = rememberDatePickerState(
            initialSelectedDateMillis = date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { date = Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate() }
                    showDatePicker = false
                }) { Text(stringResource(R.string.action_done)) }
            },
            dismissButton = { TextButton(onClick = { showDatePicker = false }) { Text(stringResource(R.string.action_cancel)) } },
        ) { DatePicker(state = state) }
    }

    if (showDelete) {
        ConfirmActionDialog(
            title = stringResource(R.string.feat_meas_delete_title),
            message = stringResource(R.string.feat_meas_delete_msg),
            confirmLabel = stringResource(R.string.action_delete),
            isDestructive = true,
            onConfirm = { showDelete = false; viewModel.delete(onBack) },
            onDismiss = { showDelete = false },
        )
    }
}
