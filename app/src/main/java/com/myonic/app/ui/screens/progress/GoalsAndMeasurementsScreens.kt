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
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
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
                .onFailure { onError(it.message ?: "Ошибка сохранения") }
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
                .onFailure { onError(it.message ?: "Ошибка сохранения") }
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
                Icon(painterResource(R.drawable.ic_add), contentDescription = "Новая цель")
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
                MyonicTopHeader(title = "Мои цели", subtitle = RussianPlural.goals(goals.size), onBack = onBack)
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    StatTile("Активные", active.size.toString(), valueColor = MaterialTheme.colorScheme.primary, modifier = Modifier.weight(1f))
                    StatTile("Достигнуто", done.count { it.status == GoalStatus.ACHIEVED }.toString(), valueColor = semantic.success, modifier = Modifier.weight(1f))
                }
            }
            if (goals.isEmpty()) {
                item {
                    EmptyStateCard(
                        iconRes = R.drawable.ic_flag,
                        title = "Целей пока нет",
                        subtitle = "Добавьте цель по рабочему весу, весу тела, замерам или частоте тренировок",
                        actionLabel = "Создать цель",
                        onAction = onCreateGoal,
                    )
                }
            }
            if (active.isNotEmpty()) {
                item { SectionKicker("Активные цели") }
                items(active, key = { it.id }) { g ->
                    GoalCard(g, onClick = { onEditGoal(g.id) }, onDelete = { deletingId = g.id })
                }
            }
            if (done.isNotEmpty()) {
                item { SectionKicker("Достигнутые и архив") }
                items(done, key = { it.id }) { g ->
                    GoalCard(g, onClick = { onEditGoal(g.id) }, onDelete = { deletingId = g.id }, dimmed = true)
                }
            }
        }
    }

    deletingId?.let { id ->
        ConfirmActionDialog(
            title = "Удалить цель?",
            message = "Это действие нельзя отменить.",
            confirmLabel = "Удалить",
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
                    text = if (g.status == GoalStatus.ACHIEVED) "Достигнута" else g.type.label,
                    containerColor = if (g.status == GoalStatus.ACHIEVED) semantic.successContainer else MaterialTheme.colorScheme.primaryContainer,
                    contentColor = if (g.status == GoalStatus.ACHIEVED) semantic.success else MaterialTheme.colorScheme.primary,
                )
                IconButton(onClick = onDelete, modifier = Modifier.size(34.dp)) {
                    Icon(
                        painterResource(R.drawable.ic_delete),
                        contentDescription = "Удалить цель",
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
                    text = "${Formatters.numberCompact(g.currentValue)} / ${Formatters.numberCompact(g.targetValue)} ${g.unit}",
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
                    text = "Срок: ${DateTimeUtils.formatFullDate(td)}",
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
                MyonicTopHeader(title = if (isEdit) "Редактировать цель" else "Новая цель", onBack = onBack)
            }
            item {
                MyonicCard {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        var typeExpanded by remember { mutableStateOf(false) }
                        ExposedDropdownMenuBox(expanded = typeExpanded, onExpandedChange = { typeExpanded = it }) {
                            OutlinedTextField(
                                value = type.label,
                                onValueChange = {},
                                readOnly = true,
                                label = { Text("Тип цели") },
                                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(typeExpanded) },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth().menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable),
                            )
                            ExposedDropdownMenu(expanded = typeExpanded, onDismissRequest = { typeExpanded = false }) {
                                GoalType.entries.forEach { t ->
                                    DropdownMenuItem(text = { Text(t.label) }, onClick = { type = t; typeExpanded = false })
                                }
                            }
                        }

                        if (type == GoalType.EXERCISE_WEIGHT) {
                            OutlinedButton(
                                onClick = { showExPicker = true },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth().height(50.dp),
                            ) {
                                Text(selectedEx?.name ?: "Выбрать упражнение")
                            }
                        }
                        if (type == GoalType.BODY_MEASUREMENT) {
                            var bpExpanded by remember { mutableStateOf(false) }
                            ExposedDropdownMenuBox(expanded = bpExpanded, onExpandedChange = { bpExpanded = it }) {
                                OutlinedTextField(
                                    value = bodyPart.label,
                                    onValueChange = {},
                                    readOnly = true,
                                    label = { Text("Параметр") },
                                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(bpExpanded) },
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.fillMaxWidth().menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable),
                                )
                                ExposedDropdownMenu(expanded = bpExpanded, onDismissRequest = { bpExpanded = false }) {
                                    BodyPartMetric.entries.forEach { m ->
                                        DropdownMenuItem(text = { Text("${m.label} (${m.unit})") }, onClick = { bodyPart = m; bpExpanded = false })
                                    }
                                }
                            }
                        }

                        OutlinedTextField(
                            value = title,
                            onValueChange = { title = it; error = null },
                            label = { Text("Название цели") },
                            placeholder = { Text("Например, Жим лёжа 100 кг") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth(),
                        )

                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedTextField(
                                value = startText,
                                onValueChange = { startText = it },
                                label = { Text("Старт") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.weight(1f),
                            )
                            OutlinedTextField(
                                value = targetText,
                                onValueChange = { targetText = it },
                                label = { Text("Цель") },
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
                            Text("Указать дедлайн", style = MaterialTheme.typography.bodyMedium)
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
                            ) { Text("Срок: ${DateTimeUtils.formatFullDate(targetDate)}") }
                        }

                        OutlinedTextField(
                            value = notes,
                            onValueChange = { notes = it },
                            label = { Text("Заметки") },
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
                            error = "Укажите корректное целевое значение"
                            return@Button
                        }
                        if (type == GoalType.EXERCISE_WEIGHT && selectedEx == null && loaded?.exerciseId == null) {
                            error = "Выберите упражнение"
                            return@Button
                        }
                        val currentVal = loaded?.currentValue ?: start
                        val draft = GoalModel(
                            id = viewModel.goalId,
                            title = title.ifBlank {
                                when (type) {
                                    GoalType.EXERCISE_WEIGHT -> "${selectedEx?.name ?: "Упражнение"} ${Formatters.numberCompact(target)} кг"
                                    GoalType.BODY_WEIGHT -> "Вес тела ${Formatters.numberCompact(target)} кг"
                                    GoalType.BODY_MEASUREMENT -> "${bodyPart.label} ${Formatters.numberCompact(target)} ${bodyPart.unit}"
                                    GoalType.WORKOUTS_FREQUENCY -> "${Formatters.numberCompact(target)} тренировок в месяц"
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
                ) { Text("Сохранить цель", fontWeight = FontWeight.SemiBold) }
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
                    ) { Text("Удалить цель") }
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
                }) { Text("Готово") }
            },
            dismissButton = { TextButton(onClick = { showDatePicker = false }) { Text("Отмена") } },
        ) { DatePicker(state = state) }
    }

    if (showDelete) {
        ConfirmActionDialog(
            title = "Удалить цель?",
            message = "Это действие нельзя отменить.",
            confirmLabel = "Удалить",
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
    val periods = listOf(30 to "1 мес", 90 to "3 мес", 180 to "6 мес", 0 to "Всё")
    var selectedDays by remember { mutableIntStateOf(90) }
    var deletingId by remember { mutableStateOf<Long?>(null) }

    val (points, stats) = remember(list, selectedDays) {
        viewModel.measurementRepo.computeTrend(list, selectedDays)
    }

    Scaffold(
        floatingActionButton = {
            FloatingActionButton(onClick = onAdd, shape = RoundedCornerShape(18.dp)) {
                Icon(painterResource(R.drawable.ic_add), contentDescription = "Новый замер")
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
                MyonicTopHeader(title = "Замеры тела", subtitle = RussianPlural.measurements(list.size), onBack = onBack)
            }
            if (stats != null) {
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        StatTile("Текущий", Formatters.weight(stats.currentWeight), Modifier.weight(1f))
                        StatTile(
                            "Изменение",
                            Formatters.signedWeightDelta(stats.deltaKg),
                            valueColor = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
            item {
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    periods.forEachIndexed { idx, (days, label) ->
                        SegmentedButton(
                            selected = selectedDays == days,
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                selectedDays = days
                            },
                            shape = SegmentedButtonDefaults.itemShape(idx, periods.size),
                        ) { Text(label) }
                    }
                }
            }
            item {
                MyonicCard {
                    Text("Динамика веса", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(8.dp))
                    WeightTrendChart(points = points)
                }
            }

            item { SectionKicker("История замеров") }

            if (list.isEmpty()) {
                item {
                    EmptyStateCard(
                        iconRes = R.drawable.ic_scale,
                        title = "Замеров пока нет",
                        subtitle = "Вносите вес и обхваты, чтобы видеть график и прогресс к целям",
                        actionLabel = "Добавить замер",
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
                                    contentDescription = "Удалить замер",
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
            title = "Удалить замер?",
            message = "Связанные цели по весу и замерам будут пересчитаны.",
            confirmLabel = "Удалить",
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
                MyonicTopHeader(title = if (isEdit) "Редактирование замера" else "Новый замер", onBack = onBack)
            }
            item {
                MyonicCard {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        StepperField(
                            label = "Вес тела (кг)",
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
                                label = { Text("Жир, %") },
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
                        Text("Обхваты (см, опционально)", style = MaterialTheme.typography.titleSmall)
                        val decKeyboard = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedTextField(neckText, { neckText = it }, label = { Text("Шея") }, singleLine = true, keyboardOptions = decKeyboard, shape = RoundedCornerShape(12.dp), modifier = Modifier.weight(1f))
                            OutlinedTextField(chestText, { chestText = it }, label = { Text("Грудь") }, singleLine = true, keyboardOptions = decKeyboard, shape = RoundedCornerShape(12.dp), modifier = Modifier.weight(1f))
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedTextField(waistText, { waistText = it }, label = { Text("Талия") }, singleLine = true, keyboardOptions = decKeyboard, shape = RoundedCornerShape(12.dp), modifier = Modifier.weight(1f))
                            OutlinedTextField(hipsText, { hipsText = it }, label = { Text("Бёдра") }, singleLine = true, keyboardOptions = decKeyboard, shape = RoundedCornerShape(12.dp), modifier = Modifier.weight(1f))
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedTextField(bicepsText, { bicepsText = it }, label = { Text("Бицепс") }, singleLine = true, keyboardOptions = decKeyboard, shape = RoundedCornerShape(12.dp), modifier = Modifier.weight(1f))
                            OutlinedTextField(thighText, { thighText = it }, label = { Text("Бедро") }, singleLine = true, keyboardOptions = decKeyboard, shape = RoundedCornerShape(12.dp), modifier = Modifier.weight(1f))
                        }
                        OutlinedTextField(calfText, { calfText = it }, label = { Text("Икры") }, singleLine = true, keyboardOptions = decKeyboard, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(notes, { notes = it }, label = { Text("Заметки") }, minLines = 2, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth())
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
                            error = "Укажите вес от 20 до 350 кг"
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
                ) { Text("Сохранить замер", fontWeight = FontWeight.SemiBold) }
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
                    ) { Text("Удалить замер") }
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
                }) { Text("Готово") }
            },
            dismissButton = { TextButton(onClick = { showDatePicker = false }) { Text("Отмена") } },
        ) { DatePicker(state = state) }
    }

    if (showDelete) {
        ConfirmActionDialog(
            title = "Удалить замер?",
            message = "Связанные цели по весу и замерам будут пересчитаны.",
            confirmLabel = "Удалить",
            isDestructive = true,
            onConfirm = { showDelete = false; viewModel.delete(onBack) },
            onDismiss = { showDelete = false },
        )
    }
}
