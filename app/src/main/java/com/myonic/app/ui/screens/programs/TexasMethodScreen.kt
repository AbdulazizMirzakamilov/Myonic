package com.myonic.app.ui.screens.programs

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.myonic.app.core.format.Formatters
import com.myonic.app.core.time.DateTimeUtils
import com.myonic.app.data.preferences.AppPreferences
import com.myonic.app.data.repository.ProgramRepository
import com.myonic.app.domain.program.TexasDayType
import com.myonic.app.domain.program.TexasMethodEngine
import com.myonic.app.domain.program.TexasMethodOptions
import com.myonic.app.domain.program.TexasWeekPlan
import java.time.DayOfWeek
import com.myonic.app.ui.components.MyonicCard
import com.myonic.app.ui.components.MyonicTopHeader
import com.myonic.app.ui.components.SectionKicker
import com.myonic.app.ui.components.StatusBadge
import com.myonic.app.ui.components.StepperField
import com.myonic.app.ui.theme.MyonicTheme
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import javax.inject.Inject

@OptIn(FlowPreview::class)
@HiltViewModel
class TexasMethodViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val programRepo: ProgramRepository,
    private val preferences: AppPreferences,
) : ViewModel() {
    val existingProgramId: Long = savedStateHandle.get<Long>("programId") ?: 0L

    private val _options = MutableStateFlow(TexasMethodOptions())
    val options: StateFlow<TexasMethodOptions> = _options.asStateFlow()

    private val _selectedWeek = MutableStateFlow(1)
    val selectedWeek: StateFlow<Int> = _selectedWeek.asStateFlow()

    private val _previewWeek = MutableStateFlow<TexasWeekPlan?>(null)
    val previewWeek: StateFlow<TexasWeekPlan?> = _previewWeek.asStateFlow()

    private val _loadedFromDb = MutableStateFlow(existingProgramId == 0L)
    val loadedFromDb: StateFlow<Boolean> = _loadedFromDb.asStateFlow()

    init {
        if (existingProgramId > 0L) {
            viewModelScope.launch {
                programRepo.getCycleForProgram(existingProgramId)?.let { cycle ->
                    _options.value = programRepo.decodeTexasOptions(cycle.configJson)
                    _selectedWeek.value = cycle.currentWeekIndex
                }
                _loadedFromDb.value = true
            }
        }
        // Debounced off-main-thread preview (fixes MAUI's synchronous UI freeze on every keystroke!)
        viewModelScope.launch {
            kotlinx.coroutines.flow.combine(_options, _selectedWeek) { opts, wk -> opts to wk }
                .debounce(120)
                .map { (opts, wk) ->
                    TexasMethodEngine.generateWeek(opts, wk.coerceIn(1, opts.totalWeeks))
                }
                .flowOn(Dispatchers.Default)
                .collect { _previewWeek.value = it }
        }
    }

    fun updateOptions(transform: (TexasMethodOptions) -> TexasMethodOptions) {
        _options.value = transform(_options.value)
        if (_selectedWeek.value > _options.value.totalWeeks) {
            _selectedWeek.value = _options.value.totalWeeks
        }
    }

    fun selectWeek(week: Int) {
        _selectedWeek.value = week.coerceIn(1, _options.value.totalWeeks)
    }

    fun save(onDone: () -> Unit, onError: (String) -> Unit) {
        viewModelScope.launch {
            runCatching {
                val id = programRepo.saveTexasMethodProgram(
                    existingProgramId = existingProgramId,
                    options = _options.value,
                    weekIndex = _selectedWeek.value,
                )
                preferences.setProgramExpanded(id, true)
            }.onSuccess { onDone() }
                .onFailure { onError(it.message ?: "Ошибка создания программы") }
        }
    }
}

@Composable
fun TexasMethodScreen(
    onBack: () -> Unit,
    viewModel: TexasMethodViewModel = hiltViewModel(),
) {
    val options by viewModel.options.collectAsStateWithLifecycle()
    val selectedWeek by viewModel.selectedWeek.collectAsStateWithLifecycle()
    val preview by viewModel.previewWeek.collectAsStateWithLifecycle()
    val loadedFromDb by viewModel.loadedFromDb.collectAsStateWithLifecycle()
    val isEdit = viewModel.existingProgramId > 0L

    var squatText by remember { mutableStateOf(Formatters.numberCompact(options.squat5Pm)) }
    var benchText by remember { mutableStateOf(Formatters.numberCompact(options.bench5Pm)) }
    var deadliftText by remember { mutableStateOf(Formatters.numberCompact(options.deadlift5Pm)) }
    var peakSquatText by remember { mutableStateOf("") }
    var peakBenchText by remember { mutableStateOf("") }
    var peakDeadliftText by remember { mutableStateOf("") }
    var showAux by remember { mutableStateOf(false) }
    var showPlateauRules by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var initialized by remember { mutableStateOf(false) }
    val haptics = LocalHapticFeedback.current

    LaunchedEffect(loadedFromDb) {
        if (!initialized && loadedFromDb) {
            squatText = Formatters.numberCompact(options.squat5Pm)
            benchText = Formatters.numberCompact(options.bench5Pm)
            deadliftText = Formatters.numberCompact(options.deadlift5Pm)
            peakSquatText = options.peakSquat5PmOverride?.let { Formatters.numberCompact(it) }.orEmpty()
            peakBenchText = options.peakBench5PmOverride?.let { Formatters.numberCompact(it) }.orEmpty()
            peakDeadliftText = options.peakDeadlift5PmOverride?.let { Formatters.numberCompact(it) }.orEmpty()
            initialized = true
        }
    }

    fun syncWeight(raw: String, setter: (TexasMethodOptions, Double) -> TexasMethodOptions) {
        val parsed = Formatters.parseDecimal(raw)
        if (parsed != null && parsed in 20.0..500.0) {
            viewModel.updateOptions { setter(it, parsed) }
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
                    title = "Техасский метод",
                    subtitle = "${options.totalWeeks} недель • шаг весов 2,5 кг",
                    onBack = onBack,
                )
            }

            item {
                MyonicCard {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("Текущие рабочие 5ПМ", style = MaterialTheme.typography.titleMedium)
                        StepperField(
                            label = "Приседания 5ПМ (кг)",
                            valueText = squatText,
                            onValueChange = { squatText = it; syncWeight(it) { o, v -> o.copy(squat5Pm = v) } },
                            onDecrement = {
                                val next = ((Formatters.parseDecimal(squatText) ?: options.squat5Pm) - 2.5).coerceAtLeast(20.0)
                                squatText = Formatters.numberCompact(next)
                                viewModel.updateOptions { it.copy(squat5Pm = next) }
                            },
                            onIncrement = {
                                val next = ((Formatters.parseDecimal(squatText) ?: options.squat5Pm) + 2.5).coerceAtMost(500.0)
                                squatText = Formatters.numberCompact(next)
                                viewModel.updateOptions { it.copy(squat5Pm = next) }
                            },
                        )
                        StepperField(
                            label = "Жим лёжа 5ПМ (кг)",
                            valueText = benchText,
                            onValueChange = { benchText = it; syncWeight(it) { o, v -> o.copy(bench5Pm = v) } },
                            onDecrement = {
                                val next = ((Formatters.parseDecimal(benchText) ?: options.bench5Pm) - 2.5).coerceAtLeast(20.0)
                                benchText = Formatters.numberCompact(next)
                                viewModel.updateOptions { it.copy(bench5Pm = next) }
                            },
                            onIncrement = {
                                val next = ((Formatters.parseDecimal(benchText) ?: options.bench5Pm) + 2.5).coerceAtMost(500.0)
                                benchText = Formatters.numberCompact(next)
                                viewModel.updateOptions { it.copy(bench5Pm = next) }
                            },
                        )
                        StepperField(
                            label = "Становая тяга 5ПМ (кг)",
                            valueText = deadliftText,
                            onValueChange = { deadliftText = it; syncWeight(it) { o, v -> o.copy(deadlift5Pm = v) } },
                            onDecrement = {
                                val next = ((Formatters.parseDecimal(deadliftText) ?: options.deadlift5Pm) - 2.5).coerceAtLeast(20.0)
                                deadliftText = Formatters.numberCompact(next)
                                viewModel.updateOptions { it.copy(deadlift5Pm = next) }
                            },
                            onIncrement = {
                                val next = ((Formatters.parseDecimal(deadliftText) ?: options.deadlift5Pm) + 2.5).coerceAtMost(500.0)
                                deadliftText = Formatters.numberCompact(next)
                                viewModel.updateOptions { it.copy(deadlift5Pm = next) }
                            },
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Блок пикирования (+3 нед.)", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "Тройки, двойки и тест 1ПМ на 15-й неделе",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Switch(
                                checked = options.includePeakingBlock,
                                onCheckedChange = { checked ->
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    viewModel.updateOptions { it.copy(includePeakingBlock = checked) }
                                },
                            )
                        }
                        AnimatedVisibility(visible = options.includePeakingBlock) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    text = "Свой 5ПМ для пикирования (необязательно; по умолчанию = старт + 17,5 кг)",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    val decKb = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                                    OutlinedTextField(
                                        value = peakSquatText,
                                        onValueChange = { raw ->
                                            peakSquatText = raw
                                            val v = if (raw.isBlank()) null else Formatters.parseDecimal(raw)
                                            if (raw.isBlank() || (v != null && v in 20.0..500.0)) {
                                                viewModel.updateOptions { it.copy(peakSquat5PmOverride = v) }
                                            }
                                        },
                                        label = { Text("Присед") },
                                        singleLine = true,
                                        keyboardOptions = decKb,
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.weight(1f),
                                    )
                                    OutlinedTextField(
                                        value = peakBenchText,
                                        onValueChange = { raw ->
                                            peakBenchText = raw
                                            val v = if (raw.isBlank()) null else Formatters.parseDecimal(raw)
                                            if (raw.isBlank() || (v != null && v in 20.0..500.0)) {
                                                viewModel.updateOptions { it.copy(peakBench5PmOverride = v) }
                                            }
                                        },
                                        label = { Text("Жим") },
                                        singleLine = true,
                                        keyboardOptions = decKb,
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.weight(1f),
                                    )
                                    OutlinedTextField(
                                        value = peakDeadliftText,
                                        onValueChange = { raw ->
                                            peakDeadliftText = raw
                                            val v = if (raw.isBlank()) null else Formatters.parseDecimal(raw)
                                            if (raw.isBlank() || (v != null && v in 20.0..500.0)) {
                                                viewModel.updateOptions { it.copy(peakDeadlift5PmOverride = v) }
                                            }
                                        },
                                        label = { Text("Тяга") },
                                        singleLine = true,
                                        keyboardOptions = decKb,
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item {
                MyonicCard {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Дни тренировок", style = MaterialTheme.typography.titleMedium)
                        TexasDayType.entries.forEach { dayType ->
                            val selectedDay = options.dayOfWeekFor(dayType)
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = dayType.title,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    items(DayOfWeek.entries, key = { "${dayType.order}_${it.value}" }) { d ->
                                        FilterChip(
                                            selected = selectedDay == d,
                                            onClick = {
                                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                viewModel.updateOptions { it.withDayOfWeek(dayType, d) }
                                            },
                                            label = { Text(DateTimeUtils.dayOfWeekShort(d)) },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item {
                MyonicCard(onClick = { showAux = !showAux }) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text("Подсобные упражнения", style = MaterialTheme.typography.titleSmall)
                        TextButton(onClick = { showAux = !showAux }) {
                            Text(if (showAux) "Скрыть" else "Настроить")
                        }
                    }
                    AnimatedVisibility(visible = showAux) {
                        Column(
                            modifier = Modifier.padding(top = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            ChoiceDropdown("Тяговая подсобка", options.auxPull, TexasMethodEngine.auxPullChoices) { v ->
                                viewModel.updateOptions { it.copy(auxPull = v) }
                            }
                            ChoiceDropdown("Спина", options.auxBack, TexasMethodEngine.auxBackChoices) { v ->
                                viewModel.updateOptions { it.copy(auxBack = v) }
                            }
                            ChoiceDropdown("Вертикальный жим / плечи", options.auxVertPress, TexasMethodEngine.auxVertPressChoices) { v ->
                                viewModel.updateOptions { it.copy(auxVertPress = v) }
                            }
                            ChoiceDropdown("Пресс / кор", options.auxCore, TexasMethodEngine.auxCoreChoices) { v ->
                                viewModel.updateOptions { it.copy(auxCore = v) }
                            }
                            OutlinedTextField(
                                value = options.auxArms,
                                onValueChange = { v -> viewModel.updateOptions { it.copy(auxArms = v) } },
                                label = { Text("Руки / суперсет") },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }
            }

            item {
                SectionKicker("Предпросмотр цикла")
                Spacer(Modifier.height(6.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items((1..options.totalWeeks).toList()) { w ->
                        FilterChip(
                            selected = selectedWeek == w,
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                viewModel.selectWeek(w)
                            },
                            label = { Text("Н$w") },
                        )
                    }
                }
            }

            preview?.let { plan ->
                item {
                    MyonicCard {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text("Неделя ${plan.weekIndex}", style = MaterialTheme.typography.titleMedium)
                                StatusBadge(
                                    text = plan.phase.label,
                                    containerColor = MyonicTheme.semantic.plannedContainer,
                                    contentColor = MyonicTheme.semantic.planned,
                                )
                            }
                            Text(
                                plan.phase.description,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            plan.days.forEach { day ->
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(day.dayType.title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                                    day.exercises.forEach { ex ->
                                        val detailText = when {
                                            ex.weightKg != null && ex.notes.isNotBlank() ->
                                                " • ${Formatters.weight(ex.weightKg)} • ${ex.notes}"
                                            ex.weightKg != null ->
                                                " • ${Formatters.weight(ex.weightKg)}"
                                            ex.notes.contains("Тест 1ПМ") ->
                                                " • тест 1ПМ (1–3 попытки)"
                                            ex.rpe != null && ex.rpeMax != null ->
                                                " • RPE ${Formatters.rpe(ex.rpe)}–${Formatters.rpe(ex.rpeMax)}"
                                            ex.rpe != null ->
                                                " • RPE ${Formatters.rpe(ex.rpe)}"
                                            else -> ""
                                        }
                                        val repsText = if (ex.repsMax != null) "${ex.reps}–${ex.repsMax}" else "${ex.reps}"
                                        Text(
                                            text = "• ${ex.exerciseName}: ${ex.sets}×$repsText$detailText",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item {
                MyonicCard(onClick = { showPlateauRules = !showPlateauRules }) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text("Правила при застое (плато)", style = MaterialTheme.typography.titleSmall)
                        TextButton(onClick = { showPlateauRules = !showPlateauRules }) {
                            Text(if (showPlateauRules) "Скрыть" else "Открыть")
                        }
                    }
                    AnimatedVisibility(visible = showPlateauRules) {
                        Column(
                            modifier = Modifier.padding(top = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            TexasMethodEngine.plateauRules.forEach { (title, body) ->
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(title, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                                    Text(body, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            }

            error?.let { msg ->
                item {
                    Text(msg, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }

            item {
                Button(
                    onClick = { viewModel.save({ onBack() }, { error = it }) },
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth().height(54.dp),
                ) {
                    Text(
                        if (isEdit) "Сохранить и пересчитать неделю" else "Создать программу",
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ChoiceDropdown(
    label: String,
    value: String,
    choices: List<String>,
    onSelect: (String) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = it }) {
        OutlinedTextField(
            value = value,
            onValueChange = {},
            readOnly = true,
            label = { Text(label) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded) },
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable),
        )
        ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            choices.forEach { c ->
                DropdownMenuItem(text = { Text(c) }, onClick = { onSelect(c); expanded = false })
            }
        }
    }
}
