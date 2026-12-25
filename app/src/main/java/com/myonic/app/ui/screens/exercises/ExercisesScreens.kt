package com.myonic.app.ui.screens.exercises

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import com.myonic.app.core.time.DateTimeUtils
import com.myonic.app.data.repository.ExerciseRemovalResult
import com.myonic.app.data.repository.ExerciseRepository
import com.myonic.app.data.repository.ExerciseSessionHistoryItem
import com.myonic.app.data.repository.PersonalRecordRepository
import com.myonic.app.data.repository.WorkoutSessionRepository
import com.myonic.app.domain.calculator.OneRepMaxCalculator
import com.myonic.app.domain.model.ExerciseModel
import com.myonic.app.domain.model.ExerciseType
import com.myonic.app.domain.model.MuscleGroup
import com.myonic.app.domain.model.PersonalRecordModel
import com.myonic.app.domain.model.RecordType
import com.myonic.app.ui.components.ConfirmActionDialog
import com.myonic.app.ui.components.EmptyStateCard
import com.myonic.app.ui.components.MyonicCard
import com.myonic.app.ui.components.MyonicTopHeader
import com.myonic.app.ui.components.SectionKicker
import com.myonic.app.ui.components.SparklineChart
import com.myonic.app.ui.components.StatTile
import com.myonic.app.ui.components.StatusBadge
import com.myonic.app.ui.components.StepperField
import com.myonic.app.ui.theme.MyonicTheme
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

// ---------------- ViewModels ----------------

@HiltViewModel
class ExercisesViewModel @Inject constructor(
    exerciseRepository: ExerciseRepository,
) : ViewModel() {
    val exercises: StateFlow<List<ExerciseModel>> = exerciseRepository.observeActive()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
}

@HiltViewModel
class ExerciseDetailViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val exerciseRepo: ExerciseRepository,
    private val recordRepo: PersonalRecordRepository,
    private val sessionRepo: WorkoutSessionRepository,
) : ViewModel() {
    val exerciseId: Long = savedStateHandle.get<Long>("exerciseId") ?: 0L

    val exercise: StateFlow<ExerciseModel?> = exerciseRepo.observeById(exerciseId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val records: StateFlow<List<PersonalRecordModel>> = recordRepo.observeForExercise(exerciseId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _history = MutableStateFlow<List<ExerciseSessionHistoryItem>>(emptyList())
    val history: StateFlow<List<ExerciseSessionHistoryItem>> = _history.asStateFlow()

    init {
        refreshHistory()
    }

    fun refreshHistory() {
        viewModelScope.launch {
            _history.value = sessionRepo.getExerciseHistory(exerciseId)
        }
    }

    fun addManualRecord(weight: Double, reps: Int, type: RecordType, onError: (String) -> Unit) {
        viewModelScope.launch {
            runCatching { recordRepo.addManualRecord(exerciseId, weight, reps, type) }
                .onFailure { onError(it.message ?: "Ошибка сохранения рекорда") }
        }
    }

    fun deleteRecord(recordId: Long) {
        viewModelScope.launch { recordRepo.deleteRecord(recordId, exerciseId) }
    }
}

@HiltViewModel
class ExerciseEditViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val exerciseRepo: ExerciseRepository,
) : ViewModel() {
    val exerciseId: Long = savedStateHandle.get<Long>("exerciseId") ?: 0L

    private val _loaded = MutableStateFlow<ExerciseModel?>(null)
    val loaded: StateFlow<ExerciseModel?> = _loaded.asStateFlow()

    init {
        if (exerciseId > 0L) {
            viewModelScope.launch { _loaded.value = exerciseRepo.getById(exerciseId) }
        }
    }

    fun save(
        name: String,
        description: String,
        type: ExerciseType,
        muscleGroup: MuscleGroup,
        secondary: MuscleGroup?,
        notes: String,
        onSaved: (Long) -> Unit,
        onError: (String) -> Unit,
    ) {
        viewModelScope.launch {
            runCatching {
                exerciseRepo.save(exerciseId, name, description, type, muscleGroup, secondary, notes)
            }.onSuccess(onSaved)
                .onFailure { onError(it.message ?: "Не удалось сохранить") }
        }
    }

    fun deleteOrArchive(onDone: (ExerciseRemovalResult) -> Unit) {
        viewModelScope.launch {
            val result = exerciseRepo.deleteOrArchive(exerciseId)
            onDone(result)
        }
    }
}

// ---------------- Screens ----------------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExercisesScreen(
    onBack: () -> Unit,
    onOpenExercise: (Long) -> Unit,
    onCreateExercise: () -> Unit,
    viewModel: ExercisesViewModel = hiltViewModel(),
) {
    val all by viewModel.exercises.collectAsStateWithLifecycle()
    var query by remember { mutableStateOf("") }
    var typeFilter by remember { mutableStateOf<ExerciseType?>(null) }
    var muscleFilter by remember { mutableStateOf<MuscleGroup?>(null) }

    val filtered = remember(all, query, typeFilter, muscleFilter) {
        val q = query.trim().lowercase().replace('ё', 'е')
        all.filter { ex ->
            (typeFilter == null || ex.type == typeFilter) &&
                (muscleFilter == null || ex.muscleGroup == muscleFilter) &&
                (q.isEmpty() || ex.name.lowercase().replace('ё', 'е').contains(q))
        }
    }

    Scaffold(
        floatingActionButton = {
            FloatingActionButton(
                onClick = onCreateExercise,
                shape = RoundedCornerShape(18.dp),
            ) {
                Icon(painterResource(R.drawable.ic_add), contentDescription = "Добавить упражнение")
            }
        },
        containerColor = MaterialTheme.colorScheme.background,
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = innerPadding.calculateTopPadding()),
        ) {
            MyonicTopHeader(
                title = "База упражнений",
                subtitle = RussianPlural.exercises(filtered.size),
                onBack = onBack,
            )

            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Поиск по названию...") },
                leadingIcon = { Icon(painterResource(R.drawable.ic_search), contentDescription = null) },
                trailingIcon = if (query.isNotEmpty()) {
                    {
                        IconButton(onClick = { query = "" }) {
                            Icon(painterResource(R.drawable.ic_close), contentDescription = "Очистить")
                        }
                    }
                } else null,
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
            )

            Spacer(Modifier.height(10.dp))

            val typeOptions = listOf(null to "Все", ExerciseType.COMPOUND to "Базовые", ExerciseType.ISOLATION to "Изоляция")
            SingleChoiceSegmentedButtonRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
            ) {
                typeOptions.forEachIndexed { idx, (typeVal, label) ->
                    SegmentedButton(
                        selected = typeFilter == typeVal,
                        onClick = { typeFilter = typeVal },
                        shape = SegmentedButtonDefaults.itemShape(index = idx, count = typeOptions.size),
                    ) {
                        Text(label, maxLines = 1)
                    }
                }
            }

            Spacer(Modifier.height(8.dp))

            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                item {
                    FilterChip(
                        selected = muscleFilter == null,
                        onClick = { muscleFilter = null },
                        label = { Text("Все мышцы") },
                    )
                }
                items(MuscleGroup.selectable) { g ->
                    FilterChip(
                        selected = muscleFilter == g,
                        onClick = { muscleFilter = if (muscleFilter == g) null else g },
                        label = { Text(g.label) },
                    )
                }
            }

            LazyColumn(
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = 8.dp,
                    bottom = innerPadding.calculateBottomPadding() + 96.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (filtered.isEmpty()) {
                    item {
                        EmptyStateCard(
                            iconRes = R.drawable.ic_search,
                            title = "Ничего не найдено",
                            subtitle = "Попробуйте изменить фильтры или создайте своё упражнение",
                            actionLabel = "Создать упражнение",
                            onAction = onCreateExercise,
                        )
                    }
                } else {
                    items(filtered, key = { it.id }) { ex ->
                        MyonicCard(
                            onClick = { onOpenExercise(ex.id) },
                            contentPadding = PaddingValues(14.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Text(
                                        text = ex.name,
                                        style = MaterialTheme.typography.titleMedium,
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        if (ex.muscleGroup != MuscleGroup.NONE) {
                                            StatusBadge(
                                                text = ex.muscleGroup.label,
                                                containerColor = MaterialTheme.colorScheme.primaryContainer,
                                                contentColor = MaterialTheme.colorScheme.primary,
                                            )
                                        }
                                        StatusBadge(
                                            text = ex.type.label,
                                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                        if (ex.isCustom) {
                                            StatusBadge(
                                                text = "Своё",
                                                containerColor = MyonicTheme.semantic.plannedContainer,
                                                contentColor = MyonicTheme.semantic.planned,
                                            )
                                        }
                                    }
                                }
                                Icon(
                                    painter = painterResource(R.drawable.ic_chevron_right),
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ExerciseDetailScreen(
    onBack: () -> Unit,
    onEdit: (Long) -> Unit,
    onOpenSession: (Long) -> Unit,
    viewModel: ExerciseDetailViewModel = hiltViewModel(),
) {
    val ex by viewModel.exercise.collectAsStateWithLifecycle()
    val records by viewModel.records.collectAsStateWithLifecycle()
    val history by viewModel.history.collectAsStateWithLifecycle()
    var showAddPrDialog by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) { viewModel.refreshHistory() }

    val bestWeight = remember(records, history) {
        records.filter { it.type == RecordType.MAX_WEIGHT }.maxOfOrNull { it.weight }
            ?: history.maxOfOrNull { it.maxWeightKg }
    }
    val showBench1Rm = remember(ex, records) {
        (ex?.let { OneRepMaxCalculator.isBenchPress(it.name) } == true) ||
            records.any { it.type == RecordType.ONE_REP_MAX }
    }
    val best1Rm = remember(showBench1Rm, records, history) {
        if (!showBench1Rm) {
            null
        } else {
            records.filter { it.type == RecordType.ONE_REP_MAX }.maxOfOrNull { it.weight }
                ?: history.flatMap { it.sets }
                    .maxOfOrNull { OneRepMaxCalculator.calculateBenchAverage1Rm(it.weight, it.reps) }
                    ?.takeIf { it > 0.0 }
        }
    }

    val trendValues = remember(history) {
        history.sortedBy { it.finishedAtMillis }.map { it.maxWeightKg }
    }

    Scaffold(containerColor = MaterialTheme.colorScheme.background) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = innerPadding.calculateTopPadding()),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                bottom = innerPadding.calculateBottomPadding() + 32.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                MyonicTopHeader(
                    title = ex?.name ?: "Упражнение",
                    subtitle = ex?.let { listOfNotNull(it.muscleGroup.takeIf { m -> m != MuscleGroup.NONE }?.label, it.type.label).joinToString(" • ") },
                    onBack = onBack,
                    trailing = {
                        IconButton(onClick = { onEdit(viewModel.exerciseId) }) {
                            Icon(painterResource(R.drawable.ic_edit), contentDescription = "Изменить")
                        }
                    },
                )
            }

            ex?.let { model ->
                if (model.description.isNotBlank() || model.notes.isNotBlank() || model.secondaryMuscleGroup != null) {
                    item {
                        MyonicCard(verticalArrangementSafe = true) {
                            model.secondaryMuscleGroup?.let { sec ->
                                Text(
                                    text = "Вторичные мышцы: ${sec.label}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            if (model.description.isNotBlank()) {
                                Text(model.description, style = MaterialTheme.typography.bodyMedium)
                            }
                            if (model.notes.isNotBlank()) {
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = "Заметки: ${model.notes}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    StatTile(
                        label = "Макс. вес",
                        value = bestWeight?.let { Formatters.weight(it) } ?: "—",
                        modifier = Modifier.weight(1f),
                    )
                    if (showBench1Rm) {
                        StatTile(
                            label = "Расч. 1ПМ",
                            value = best1Rm?.let { Formatters.weight(it) } ?: "—",
                            valueColor = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.weight(1f),
                        )
                    } else {
                        StatTile(
                            label = "Тренировки",
                            value = history.size.toString(),
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }

            if (trendValues.size >= 2) {
                item {
                    MyonicCard {
                        Text("Динамика рабочего веса", style = MaterialTheme.typography.titleSmall)
                        Spacer(Modifier.height(8.dp))
                        SparklineChart(values = trendValues, height = 72.dp)
                    }
                }
            }

            item {
                SectionKicker(
                    text = "Личные рекорды (${records.size})",
                    trailing = {
                        TextButton(onClick = { showAddPrDialog = true }) {
                            Text("Добавить")
                        }
                    },
                )
            }

            if (records.isEmpty()) {
                item {
                    MyonicCard {
                        Text(
                            text = "Рекорды появятся автоматически при записи подходов",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            } else {
                items(records, key = { "pr_${it.id}" }) { rec ->
                    MyonicCard(contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            StatusBadge(
                                text = rec.type.shortLabel,
                                containerColor = MyonicTheme.semantic.warningContainer,
                                contentColor = MyonicTheme.semantic.prAccent,
                                iconRes = R.drawable.ic_trophy,
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${Formatters.weight(rec.weight)} × ${rec.reps}",
                                    style = MaterialTheme.typography.titleSmall,
                                )
                                Text(
                                    text = DateTimeUtils.formatFullDate(DateTimeUtils.instantToLocalDate(rec.achievedAtEpochMillis)),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            IconButton(onClick = { viewModel.deleteRecord(rec.id) }) {
                                Icon(
                                    painterResource(R.drawable.ic_delete),
                                    contentDescription = "Удалить рекорд",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                    }
                }
            }

            item {
                SectionKicker("История выполнения (${history.size})")
            }

            if (history.isEmpty()) {
                item {
                    MyonicCard {
                        Text(
                            text = "Пока нет завершённых тренировок с этим упражнением",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            } else {
                items(history, key = { "hist_${it.sessionId}" }) { item ->
                    MyonicCard(onClick = { onOpenSession(item.sessionId) }) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(item.title, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    DateTimeUtils.formatFullDate(DateTimeUtils.instantToLocalDate(item.finishedAtMillis)),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Text(
                                text = Formatters.volume(item.totalVolumeKg),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        val setsLine = item.sets.joinToString("  •  ") {
                            "${Formatters.numberCompact(it.weight)}×${it.reps}" +
                                (it.rpe?.let { r -> " @${Formatters.rpe(r)}" }.orEmpty())
                        }
                        Text(
                            text = setsLine,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }

    if (showAddPrDialog) {
        AddManualPrDialog(
            exerciseName = ex?.name ?: "Упражнение",
            onSave = { w, r, type ->
                viewModel.addManualRecord(w, r, type) {}
                showAddPrDialog = false
            },
            onDismiss = { showAddPrDialog = false },
        )
    }
}

@Composable
private fun MyonicCard(
    verticalArrangementSafe: Boolean,
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit,
) {
    MyonicCard {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp), content = content)
    }
}

@Composable
fun AddManualPrDialog(
    exerciseName: String,
    onSave: (Double, Int, RecordType) -> Unit,
    onDismiss: () -> Unit,
) {
    var weightText by remember { mutableStateOf("80") }
    var repsText by remember { mutableStateOf("1") }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Новый рекорд") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(exerciseName, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                StepperField(
                    label = "Вес (кг)",
                    valueText = weightText,
                    onValueChange = { weightText = it },
                    onDecrement = {
                        val v = ((Formatters.parseDecimal(weightText) ?: 0.0) - 2.5).coerceAtLeast(2.5)
                        weightText = Formatters.numberCompact(v)
                    },
                    onIncrement = {
                        val v = (Formatters.parseDecimal(weightText) ?: 0.0) + 2.5
                        weightText = Formatters.numberCompact(v)
                    },
                )
                StepperField(
                    label = "Повторы",
                    valueText = repsText,
                    onValueChange = { repsText = it.filter(Char::isDigit) },
                    onDecrement = {
                        val r = ((repsText.toIntOrNull() ?: 1) - 1).coerceAtLeast(1)
                        repsText = r.toString()
                    },
                    onIncrement = {
                        val r = ((repsText.toIntOrNull() ?: 1) + 1).coerceAtMost(50)
                        repsText = r.toString()
                    },
                    keyboardType = KeyboardType.Number,
                )
                error?.let {
                    Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val w = Formatters.parseDecimal(weightText)
                    val r = repsText.toIntOrNull()
                    if (w == null || w <= 0.0 || r == null || r <= 0) {
                        error = "Укажите корректные вес и повторы"
                        return@Button
                    }
                    onSave(w, r, if (r == 1) RecordType.MAX_WEIGHT else RecordType.MAX_WEIGHT)
                },
                shape = RoundedCornerShape(12.dp),
            ) { Text("Сохранить") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } },
        shape = RoundedCornerShape(24.dp),
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExerciseEditScreen(
    onBack: () -> Unit,
    onDeleted: () -> Unit,
    viewModel: ExerciseEditViewModel = hiltViewModel(),
) {
    val loaded by viewModel.loaded.collectAsStateWithLifecycle()
    val isEdit = viewModel.exerciseId > 0L

    var name by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var type by remember { mutableStateOf(ExerciseType.COMPOUND) }
    var muscle by remember { mutableStateOf(MuscleGroup.CHEST) }
    var secondary by remember { mutableStateOf<MuscleGroup?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var showDelete by remember { mutableStateOf(false) }

    LaunchedEffect(loaded) {
        loaded?.let { ex ->
            name = ex.name
            description = ex.description
            notes = ex.notes
            type = ex.type
            muscle = if (ex.muscleGroup == MuscleGroup.NONE) MuscleGroup.CHEST else ex.muscleGroup
            secondary = ex.secondaryMuscleGroup
        }
    }

    Scaffold(containerColor = MaterialTheme.colorScheme.background) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = innerPadding.calculateTopPadding()),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                bottom = innerPadding.calculateBottomPadding() + 32.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                MyonicTopHeader(
                    title = if (isEdit) "Редактировать упражнение" else "Новое упражнение",
                    onBack = onBack,
                )
            }
            item {
                MyonicCard {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        OutlinedTextField(
                            value = name,
                            onValueChange = { name = it; error = null },
                            label = { Text("Название") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth(),
                        )

                        Text("Тип", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                            ExerciseType.entries.forEachIndexed { idx, t ->
                                SegmentedButton(
                                    selected = type == t,
                                    onClick = { type = t },
                                    shape = SegmentedButtonDefaults.itemShape(idx, ExerciseType.entries.size),
                                ) { Text(t.label) }
                            }
                        }

                        MuscleDropdownField(
                            label = "Основная группа мышц",
                            selected = muscle,
                            allowNone = false,
                            onSelect = { it?.let { m -> muscle = m } },
                        )
                        MuscleDropdownField(
                            label = "Вторичная группа (опционально)",
                            selected = secondary,
                            allowNone = true,
                            onSelect = { secondary = it },
                        )

                        OutlinedTextField(
                            value = description,
                            onValueChange = { description = it },
                            label = { Text("Описание / техника") },
                            minLines = 2,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth(),
                        )
                        OutlinedTextField(
                            value = notes,
                            onValueChange = { notes = it },
                            label = { Text("Личные заметки") },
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
                            name = name,
                            description = description,
                            type = type,
                            muscleGroup = muscle,
                            secondary = secondary,
                            notes = notes,
                            onSaved = { onBack() },
                            onError = { error = it },
                        )
                    },
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                ) {
                    Text(if (isEdit) "Сохранить изменения" else "Создать упражнение", fontWeight = FontWeight.SemiBold)
                }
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
                    ) { Text("Удалить упражнение") }
                }
            }
        }
    }

    if (showDelete) {
        ConfirmActionDialog(
            title = "Удалить упражнение?",
            message = "Если упражнение использовалось в истории или программах, оно будет скрыто в архив.",
            confirmLabel = "Удалить",
            isDestructive = true,
            onConfirm = {
                showDelete = false
                viewModel.deleteOrArchive { onDeleted() }
            },
            onDismiss = { showDelete = false },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MuscleDropdownField(
    label: String,
    selected: MuscleGroup?,
    allowNone: Boolean,
    onSelect: (MuscleGroup?) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = it }) {
        OutlinedTextField(
            value = selected?.label ?: "Не выбрано",
            onValueChange = {},
            readOnly = true,
            label = { Text(label) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded) },
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable),
        )
        ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            if (allowNone) {
                DropdownMenuItem(
                    text = { Text("Не выбрано") },
                    onClick = { onSelect(null); expanded = false },
                )
            }
            MuscleGroup.selectable.forEach { g ->
                DropdownMenuItem(
                    text = { Text(g.label) },
                    onClick = { onSelect(g); expanded = false },
                )
            }
        }
    }
}
