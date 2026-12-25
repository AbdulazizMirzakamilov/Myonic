package com.myonic.app.ui.screens.programs

import android.content.Context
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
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
import com.myonic.app.core.time.DateTimeUtils
import com.myonic.app.data.preferences.AppPreferences
import com.myonic.app.data.repository.ProgramRepository
import com.myonic.app.domain.program.TexasCyclePhase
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
    private val appStrings: AppStrings,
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
                .onFailure { onError(it.message ?: appStrings.get(R.string.feat_texas_create_error)) }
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
    val context = LocalContext.current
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
                    title = stringResource(R.string.feat_texas_title),
                    subtitle = stringResource(
                        R.string.feat_texas_subtitle,
                        RussianPlural.weeks(options.totalWeeks),
                        Formatters.weight(2.5),
                    ),
                    onBack = onBack,
                )
            }

            item {
                MyonicCard {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(stringResource(R.string.feat_texas_current_5rm), style = MaterialTheme.typography.titleMedium)
                        StepperField(
                            label = stringResource(R.string.feat_texas_squat_5rm),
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
                            label = stringResource(R.string.feat_texas_bench_5rm),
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
                            label = stringResource(R.string.feat_texas_deadlift_5rm),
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
                                Text(stringResource(R.string.feat_texas_peaking_title), style = MaterialTheme.typography.titleSmall)
                                Text(
                                    stringResource(R.string.feat_texas_peaking_subtitle),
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
                                    text = stringResource(R.string.feat_texas_peak_override_hint, Formatters.weight(17.5)),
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
                                        label = { Text(stringResource(R.string.feat_texas_squat_short)) },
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
                                        label = { Text(stringResource(R.string.feat_texas_bench_short)) },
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
                                        label = { Text(stringResource(R.string.feat_texas_deadlift_short)) },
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
                        Text(stringResource(R.string.feat_texas_days_title), style = MaterialTheme.typography.titleMedium)
                        TexasDayType.entries.forEach { dayType ->
                            val selectedDay = options.dayOfWeekFor(dayType)
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = stringResource(texasDayTitleRes(dayType)),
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
                        Text(stringResource(R.string.feat_texas_aux_title), style = MaterialTheme.typography.titleSmall)
                        TextButton(onClick = { showAux = !showAux }) {
                            Text(stringResource(if (showAux) R.string.action_hide else R.string.action_configure))
                        }
                    }
                    AnimatedVisibility(visible = showAux) {
                        Column(
                            modifier = Modifier.padding(top = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            ChoiceDropdown(
                                label = stringResource(R.string.feat_texas_aux_pull),
                                value = options.auxPull,
                                choices = TexasMethodEngine.auxPullChoices,
                            ) { v ->
                                viewModel.updateOptions { it.copy(auxPull = v) }
                            }
                            ChoiceDropdown(
                                label = stringResource(R.string.muscle_back),
                                value = options.auxBack,
                                choices = TexasMethodEngine.auxBackChoices,
                            ) { v ->
                                viewModel.updateOptions { it.copy(auxBack = v) }
                            }
                            ChoiceDropdown(
                                label = stringResource(R.string.feat_texas_aux_vert_press),
                                value = options.auxVertPress,
                                choices = TexasMethodEngine.auxVertPressChoices,
                            ) { v ->
                                viewModel.updateOptions { it.copy(auxVertPress = v) }
                            }
                            ChoiceDropdown(
                                label = stringResource(R.string.feat_texas_aux_core),
                                value = options.auxCore,
                                choices = TexasMethodEngine.auxCoreChoices,
                            ) { v ->
                                viewModel.updateOptions { it.copy(auxCore = v) }
                            }
                            OutlinedTextField(
                                value = options.auxArms,
                                onValueChange = { v -> viewModel.updateOptions { it.copy(auxArms = v) } },
                                label = { Text(stringResource(R.string.feat_texas_aux_arms)) },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }
            }

            item {
                SectionKicker(stringResource(R.string.feat_texas_preview_kicker))
                Spacer(Modifier.height(6.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items((1..options.totalWeeks).toList()) { w ->
                        FilterChip(
                            selected = selectedWeek == w,
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                viewModel.selectWeek(w)
                            },
                            label = { Text(stringResource(R.string.feat_texas_week_chip, w)) },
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
                                Text(stringResource(R.string.feat_programs_week_n, plan.weekIndex), style = MaterialTheme.typography.titleMedium)
                                StatusBadge(
                                    text = stringResource(texasPhaseLabelRes(plan.phase)),
                                    containerColor = MyonicTheme.semantic.plannedContainer,
                                    contentColor = MyonicTheme.semantic.planned,
                                )
                            }
                            Text(
                                stringResource(texasPhaseDescRes(plan.phase)),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            plan.days.forEach { day ->
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        stringResource(texasDayTitleRes(day.dayType)),
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                    day.exercises.forEach { ex ->
                                        val detailText = when {
                                            ex.weightKg != null && ex.notes.isNotBlank() ->
                                                " • ${Formatters.weight(ex.weightKg)} • ${ex.notes}"
                                            ex.weightKg != null ->
                                                " • ${Formatters.weight(ex.weightKg)}"
                                            ex.notes.contains("Тест 1ПМ") || ex.notes.contains("1RM test", ignoreCase = true) ->
                                                " • " + stringResource(R.string.feat_texas_1rm_test_note)
                                            ex.rpe != null && ex.rpeMax != null ->
                                                " • RPE ${Formatters.rpe(ex.rpe)}–${Formatters.rpe(ex.rpeMax)}"
                                            ex.rpe != null ->
                                                " • RPE ${Formatters.rpe(ex.rpe)}"
                                            else -> ""
                                        }
                                        val repsText = if (ex.repsMax != null) "${ex.reps}–${ex.repsMax}" else "${ex.reps}"
                                        val exDisplay = texasAuxDisplayName(context, ex.exerciseName)
                                        Text(
                                            text = "• $exDisplay: ${ex.sets}×$repsText$detailText",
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
                        Text(stringResource(R.string.feat_texas_plateau_title), style = MaterialTheme.typography.titleSmall)
                        TextButton(onClick = { showPlateauRules = !showPlateauRules }) {
                            Text(stringResource(if (showPlateauRules) R.string.action_hide else R.string.feat_action_open))
                        }
                    }
                    AnimatedVisibility(visible = showPlateauRules) {
                        Column(
                            modifier = Modifier.padding(top = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            listOf(
                                R.string.feat_texas_plateau_1_title to R.string.feat_texas_plateau_1_body,
                                R.string.feat_texas_plateau_2_title to R.string.feat_texas_plateau_2_body,
                                R.string.feat_texas_plateau_3_title to R.string.feat_texas_plateau_3_body,
                            ).forEach { (titleRes, bodyRes) ->
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(stringResource(titleRes), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                                    Text(stringResource(bodyRes), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
                        stringResource(if (isEdit) R.string.feat_texas_save_recalc else R.string.feat_programs_create),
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
    val context = LocalContext.current
    var expanded by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = it }) {
        OutlinedTextField(
            value = texasAuxDisplayName(context, value),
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
                DropdownMenuItem(
                    text = { Text(texasAuxDisplayName(context, c)) },
                    onClick = { onSelect(c); expanded = false },
                )
            }
        }
    }
}

private fun texasPhaseLabelRes(phase: TexasCyclePhase): Int = when (phase) {
    TexasCyclePhase.ADAPTATION -> R.string.feat_texas_phase_adaptation
    TexasCyclePhase.BASELINE_5PM -> R.string.feat_texas_phase_baseline
    TexasCyclePhase.PR_BREAKTHROUGH -> R.string.feat_texas_phase_breakthrough
    TexasCyclePhase.PEAKING_1 -> R.string.feat_texas_phase_peaking_1
    TexasCyclePhase.PEAKING_2 -> R.string.feat_texas_phase_peaking_2
    TexasCyclePhase.PEAKING_3 -> R.string.feat_texas_phase_peaking_3
}

private fun texasPhaseDescRes(phase: TexasCyclePhase): Int = when (phase) {
    TexasCyclePhase.ADAPTATION -> R.string.feat_texas_phase_adaptation_desc
    TexasCyclePhase.BASELINE_5PM -> R.string.feat_texas_phase_baseline_desc
    TexasCyclePhase.PR_BREAKTHROUGH -> R.string.feat_texas_phase_breakthrough_desc
    TexasCyclePhase.PEAKING_1 -> R.string.feat_texas_phase_peaking_1_desc
    TexasCyclePhase.PEAKING_2 -> R.string.feat_texas_phase_peaking_2_desc
    TexasCyclePhase.PEAKING_3 -> R.string.feat_texas_phase_peaking_3_desc
}

private fun texasDayTitleRes(dayType: TexasDayType): Int = when (dayType) {
    TexasDayType.VOLUME -> R.string.feat_texas_day_volume
    TexasDayType.RECOVERY -> R.string.feat_texas_day_recovery
    TexasDayType.INTENSITY -> R.string.feat_texas_day_intensity
}

private val texasAuxLabelResMap: Map<String, Int> = mapOf(
    "Растянутый суперсет: бицепс+трицепс" to R.string.feat_texas_aux_arms_default,
    "Становая тяга с плинтов (ниже колена)" to R.string.feat_texas_aux_pull_block_deadlift,
    "Тяга трэп-грифа" to R.string.feat_texas_aux_pull_trap_bar,
    "Становая тяга рывковым хватом на прямых ногах" to R.string.feat_texas_aux_pull_snatch_sldl,
    "Обратная гиперэкстензия" to R.string.feat_texas_aux_pull_reverse_hyper,
    "Glute Ham Raise (GHR)" to R.string.feat_texas_aux_pull_ghr,
    "Тяга верхнего блока узким/широким хватом" to R.string.feat_texas_aux_back_lat_pulldown_grip,
    "Вертикальная тяга в хамере" to R.string.feat_texas_aux_back_hammer_pulldown,
    "Тяга пендли" to R.string.feat_texas_aux_back_pendlay_row,
    "Тяга в наклоне" to R.string.feat_texas_aux_back_bent_over_row,
    "Горизонтальная тяга блока узким/широким хватом" to R.string.feat_texas_aux_back_seated_row_grip,
    "Армейский жим гирь" to R.string.feat_texas_aux_vp_kb_press,
    "Отжимания в стойке на руках" to R.string.feat_texas_aux_vp_hspu,
    "Z-жим" to R.string.feat_texas_aux_vp_z_press,
    "Молитва в блоке" to R.string.feat_texas_aux_core_cable_crunch_pray,
    "Копенгагенская планка" to R.string.feat_texas_aux_core_copenhagen_plank,
    "Скручивания лежа на полу" to R.string.feat_texas_aux_core_floor_crunch,
    "Подъем ног в висе" to R.string.ex_hanging_leg_raise,
    "Скручивания на фитболе" to R.string.feat_texas_aux_core_stability_ball_crunch,
)

private fun texasAuxDisplayName(context: Context, canonicalName: String): String {
    val trimmed = canonicalName.trim()
    val resId = texasAuxLabelResMap[trimmed]
    return if (resId != null) context.getString(resId)
    else ExerciseLocalization.displayName(context, canonicalName)
}
