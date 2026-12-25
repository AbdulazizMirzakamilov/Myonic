package com.myonic.app.ui.screens.progress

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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.myonic.app.R
import com.myonic.app.core.format.Formatters
import com.myonic.app.core.format.RussianPlural
import com.myonic.app.core.time.DateTimeUtils
import com.myonic.app.data.repository.BodyMeasurementRepository
import com.myonic.app.data.repository.ExerciseRepository
import com.myonic.app.data.repository.GoalRepository
import com.myonic.app.data.repository.PersonalRecordRepository
import com.myonic.app.data.repository.WorkoutSessionRepository
import com.myonic.app.domain.model.AnalyticsPeriod
import com.myonic.app.domain.model.AnalyticsSummary
import com.myonic.app.domain.model.BodyMeasurementModel
import com.myonic.app.domain.model.ExerciseModel
import com.myonic.app.domain.model.GoalModel
import com.myonic.app.domain.model.GoalStatus
import com.myonic.app.domain.model.PersonalRecordModel
import com.myonic.app.domain.model.RecordType
import com.myonic.app.domain.model.SessionListItem
import com.myonic.app.ui.components.EmptyStateCard
import com.myonic.app.ui.components.MyonicCard
import com.myonic.app.ui.components.MyonicTopHeader
import com.myonic.app.ui.components.NavActionCard
import com.myonic.app.ui.components.SectionKicker
import com.myonic.app.ui.components.SparklineChart
import com.myonic.app.ui.components.StatTile
import com.myonic.app.ui.components.StatusBadge
import com.myonic.app.ui.components.WeeklyFrequencyChart
import com.myonic.app.ui.components.WeeklyVolumeBarChart
import com.myonic.app.ui.screens.exercises.AddManualPrDialog
import com.myonic.app.ui.screens.exercises.ExercisePickerSheet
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
class ProgressDashboardViewModel @Inject constructor(
    sessionRepo: WorkoutSessionRepository,
    recordRepo: PersonalRecordRepository,
    goalRepo: GoalRepository,
    val measurementRepo: BodyMeasurementRepository,
) : ViewModel() {
    val workoutsCount: StateFlow<Int> = sessionRepo.observeCompletedCount()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    val prCount: StateFlow<Int> = recordRepo.observeCount()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    val goals: StateFlow<List<GoalModel>> = goalRepo.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val measurements: StateFlow<List<BodyMeasurementModel>> = measurementRepo.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
}

@HiltViewModel
class HistoryViewModel @Inject constructor(
    sessionRepo: WorkoutSessionRepository,
) : ViewModel() {
    val sessions: StateFlow<List<SessionListItem>> = sessionRepo.observeCompletedSessionList()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
}

@HiltViewModel
class AnalyticsChartsViewModel @Inject constructor(
    private val sessionRepo: WorkoutSessionRepository,
) : ViewModel() {
    private val _period = MutableStateFlow(AnalyticsPeriod.DAYS_90)
    val period: StateFlow<AnalyticsPeriod> = _period.asStateFlow()

    private val _summary = MutableStateFlow<AnalyticsSummary?>(null)
    val summary: StateFlow<AnalyticsSummary?> = _summary.asStateFlow()

    init {
        load(AnalyticsPeriod.DAYS_90)
    }

    fun selectPeriod(p: AnalyticsPeriod) {
        _period.value = p
        load(p)
    }

    private fun load(p: AnalyticsPeriod) {
        viewModelScope.launch {
            _summary.value = sessionRepo.getAnalyticsSummary(p)
        }
    }
}

@HiltViewModel
class PersonalRecordsViewModel @Inject constructor(
    private val recordRepo: PersonalRecordRepository,
    exerciseRepo: ExerciseRepository,
) : ViewModel() {
    val records: StateFlow<List<PersonalRecordModel>> = recordRepo.observeAllWithExercises()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val exercises: StateFlow<List<ExerciseModel>> = exerciseRepo.observeActive()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun addManual(exerciseId: Long, weight: Double, reps: Int, type: RecordType) {
        viewModelScope.launch {
            runCatching { recordRepo.addManualRecord(exerciseId, weight, reps, type) }
        }
    }

    fun delete(recordId: Long, exerciseId: Long) {
        viewModelScope.launch { recordRepo.deleteRecord(recordId, exerciseId) }
    }
}

// ---------------- Screens ----------------

@Composable
fun ProgressDashboardScreen(
    contentBottomPadding: Dp,
    onOpenHistory: () -> Unit,
    onOpenCharts: () -> Unit,
    onOpenPersonalRecords: () -> Unit,
    onOpenGoals: () -> Unit,
    onAddGoal: () -> Unit,
    onOpenMeasurements: () -> Unit,
    onAddMeasurement: () -> Unit,
    viewModel: ProgressDashboardViewModel = hiltViewModel(),
) {
    val workoutsCount by viewModel.workoutsCount.collectAsStateWithLifecycle()
    val prCount by viewModel.prCount.collectAsStateWithLifecycle()
    val goals by viewModel.goals.collectAsStateWithLifecycle()
    val measurements by viewModel.measurements.collectAsStateWithLifecycle()

    val activeGoals = remember(goals) { goals.filter { it.status == GoalStatus.ACTIVE } }
    val topGoal = activeGoals.firstOrNull()
    val (trendPoints, trendStats) = remember(measurements) {
        viewModel.measurementRepo.computeTrend(measurements, days = 30)
    }
    val semantic = MyonicTheme.semantic

    Scaffold(containerColor = MaterialTheme.colorScheme.background) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = innerPadding.calculateTopPadding()),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                bottom = contentBottomPadding + 28.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                MyonicTopHeader(
                    title = "Прогресс",
                    subtitle = "Статистика, форма и рекорды",
                )
            }

            item {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    StatTile(
                        label = "Тренировки",
                        value = workoutsCount.toString(),
                        onClick = onOpenHistory,
                        modifier = Modifier.weight(1f),
                    )
                    StatTile(
                        label = "Рекорды PR",
                        value = prCount.toString(),
                        valueColor = semantic.prAccent,
                        onClick = onOpenPersonalRecords,
                        modifier = Modifier.weight(1f),
                    )
                    StatTile(
                        label = "Активные цели",
                        value = activeGoals.size.toString(),
                        valueColor = MaterialTheme.colorScheme.primary,
                        onClick = onOpenGoals,
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            // Weight & mini sparkline card
            item {
                MyonicCard(onClick = onOpenMeasurements) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column {
                                Text("Вес тела", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(
                                    text = trendStats?.let { Formatters.weight(it.currentWeight) } ?: "Нет замеров",
                                    style = MaterialTheme.typography.headlineSmall,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                trendStats?.let { st ->
                                    if (st.count >= 2) {
                                        StatusBadge(
                                            text = Formatters.signedWeightDelta(st.deltaKg),
                                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                                            contentColor = MaterialTheme.colorScheme.primary,
                                        )
                                    }
                                }
                                FilledTonalButton(
                                    onClick = onAddMeasurement,
                                    shape = RoundedCornerShape(12.dp),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                ) { Text("Замер", style = MaterialTheme.typography.labelMedium) }
                            }
                        }
                        if (trendPoints.size >= 2) {
                            SparklineChart(
                                values = trendPoints.map { it.weightKg },
                                height = 56.dp,
                            )
                        }
                    }
                }
            }

            // Top Goal card
            item {
                MyonicCard(onClick = onOpenGoals) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text("Цели и нормативы", style = MaterialTheme.typography.titleMedium)
                            FilledTonalButton(
                                onClick = onAddGoal,
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            ) { Text("+ Цель", style = MaterialTheme.typography.labelMedium) }
                        }
                        if (topGoal != null) {
                            Text(topGoal.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                            LinearProgressIndicator(
                                progress = { topGoal.progressFraction },
                                modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)),
                                color = MaterialTheme.colorScheme.primary,
                                trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                            )
                            Text(
                                text = "${Formatters.numberCompact(topGoal.currentValue)} / ${Formatters.numberCompact(topGoal.targetValue)} ${topGoal.unit} (${topGoal.progressPercent}%)",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        } else {
                            Text(
                                text = "Поставьте силовую цель или цель по весу — прогресс обновляется сам",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            item { SectionKicker("Аналитика и журналы") }

            item {
                NavActionCard(
                    title = "История тренировок",
                    subtitle = "Хронологический список сессий с поиском и разбором план/факт",
                    iconRes = R.drawable.ic_history,
                    trailingText = workoutsCount.toString(),
                    onClick = onOpenHistory,
                )
            }
            item {
                NavActionCard(
                    title = "Графики и сводка",
                    subtitle = "Тоннаж по неделям, частота тренировок и баланс групп мышц",
                    iconRes = R.drawable.ic_chart,
                    iconBg = semantic.plannedContainer,
                    iconTint = semantic.planned,
                    onClick = onOpenCharts,
                )
            }
            item {
                NavActionCard(
                    title = "Зал славы (PR)",
                    subtitle = "Личные рекорды по упражнениям и ручное добавление",
                    iconRes = R.drawable.ic_trophy,
                    iconBg = semantic.warningContainer,
                    iconTint = semantic.prAccent,
                    trailingText = prCount.toString(),
                    onClick = onOpenPersonalRecords,
                )
            }
            item {
                NavActionCard(
                    title = "Замеры тела",
                    subtitle = "Тренд веса, процент жира и все обхваты",
                    iconRes = R.drawable.ic_scale,
                    onClick = onOpenMeasurements,
                )
            }
        }
    }
}

@Composable
fun HistoryScreen(
    onBack: () -> Unit,
    onOpenSession: (Long) -> Unit,
    viewModel: HistoryViewModel = hiltViewModel(),
) {
    val sessions by viewModel.sessions.collectAsStateWithLifecycle()
    var query by remember { mutableStateOf("") }

    val filtered = remember(sessions, query) {
        val q = query.trim().lowercase().replace('ё', 'е')
        if (q.isEmpty()) sessions else sessions.filter {
            it.title.lowercase().replace('ё', 'е').contains(q) ||
                it.comment.lowercase().replace('ё', 'е').contains(q)
        }
    }

    Scaffold(containerColor = MaterialTheme.colorScheme.background) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = innerPadding.calculateTopPadding()),
        ) {
            MyonicTopHeader(
                title = "История тренировок",
                subtitle = RussianPlural.workouts(filtered.size),
                onBack = onBack,
            )
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Поиск по названию или заметке...") },
                leadingIcon = { Icon(painterResource(R.drawable.ic_search), contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
            )
            Spacer(Modifier.height(10.dp))
            LazyColumn(
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    bottom = innerPadding.calculateBottomPadding() + 28.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (filtered.isEmpty()) {
                    item {
                        EmptyStateCard(
                            iconRes = R.drawable.ic_history,
                            title = "История пока пуста",
                            subtitle = "Завершённые тренировки появятся здесь",
                        )
                    }
                } else {
                    items(filtered, key = { it.sessionId }) { s ->
                        MyonicCard(onClick = { onOpenSession(s.sessionId) }) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(s.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(
                                        text = "${DateTimeUtils.formatFullDate(DateTimeUtils.instantToLocalDate(s.finishedAtEpochMillis))} • ${Formatters.durationHuman(s.durationMinutes)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                StatusBadge(
                                    text = Formatters.volume(s.totalVolumeKg),
                                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                                    contentColor = MaterialTheme.colorScheme.primary,
                                )
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = "${RussianPlural.exercises(s.exercisesCount)} • ${RussianPlural.sets(s.setsCount)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            if (s.comment.isNotBlank()) {
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = s.comment,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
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
fun AnalyticsChartsScreen(
    onBack: () -> Unit,
    viewModel: AnalyticsChartsViewModel = hiltViewModel(),
) {
    val period by viewModel.period.collectAsStateWithLifecycle()
    val summary by viewModel.summary.collectAsStateWithLifecycle()
    val semantic = MyonicTheme.semantic
    val haptics = LocalHapticFeedback.current

    LaunchedEffect(Unit) { viewModel.selectPeriod(period) }

    Scaffold(containerColor = MaterialTheme.colorScheme.background) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = innerPadding.calculateTopPadding()),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                bottom = innerPadding.calculateBottomPadding() + 36.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                MyonicTopHeader(title = "Графики и сводка", onBack = onBack)
            }
            item {
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    AnalyticsPeriod.entries.forEachIndexed { idx, p ->
                        SegmentedButton(
                            selected = period == p,
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                viewModel.selectPeriod(p)
                            },
                            shape = SegmentedButtonDefaults.itemShape(idx, AnalyticsPeriod.entries.size),
                        ) {
                            Text(p.label.replace(" дней", " д").replace("Всё время", "Всё"), maxLines = 1)
                        }
                    }
                }
            }

            val s = summary
            if (s == null || s.totalWorkouts == 0) {
                item {
                    EmptyStateCard(
                        iconRes = R.drawable.ic_chart,
                        title = "За этот период тренировок нет",
                        subtitle = "Завершите тренировку или выберите больший диапазон дат",
                    )
                }
            } else {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            StatTile("Тоннаж", Formatters.volume(s.totalVolumeKg), Modifier.weight(1f))
                            StatTile("Тренировки", s.totalWorkouts.toString(), Modifier.weight(1f))
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            StatTile("Подходы / повт.", "${s.totalSets} / ${s.totalReps}", Modifier.weight(1f))
                            StatTile("Ср. длит.", Formatters.durationHuman(s.avgDurationMinutes.toLong()), Modifier.weight(1f))
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            StatTile("Частота", "${Formatters.numberCompact(s.workoutsPerWeek)}/нед", Modifier.weight(1f))
                            StatTile("Рекорды PR", s.prCount.toString(), valueColor = semantic.prAccent, modifier = Modifier.weight(1f))
                        }
                    }
                }
                item {
                    MyonicCard {
                        Text("Объём по неделям", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(8.dp))
                        WeeklyVolumeBarChart(points = s.weeklyPoints)
                    }
                }
                item {
                    MyonicCard {
                        Text("Частота тренировок", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(8.dp))
                        WeeklyFrequencyChart(points = s.weeklyPoints, avgPerWeek = s.workoutsPerWeek)
                    }
                }
                item {
                    MyonicCard {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("Структура нагрузки", style = MaterialTheme.typography.titleMedium)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                StatusBadge(
                                    text = "Базовые: ${s.compoundSets} подх.",
                                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                                    contentColor = MaterialTheme.colorScheme.primary,
                                )
                                StatusBadge(
                                    text = "Изоляция: ${s.isolationSets} подх.",
                                    containerColor = semantic.plannedContainer,
                                    contentColor = semantic.planned,
                                )
                            }
                            s.muscleDistribution.forEach { m ->
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Text(m.muscleGroup.label, style = MaterialTheme.typography.bodySmall)
                                        Text(
                                            "${m.percentage}% • ${Formatters.volume(m.volumeKg)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    LinearProgressIndicator(
                                        progress = { (m.percentage / 100f).coerceIn(0f, 1f) },
                                        modifier = Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(4.dp)),
                                        color = semantic.chartPrimary,
                                        trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun PersonalRecordsScreen(
    onBack: () -> Unit,
    onOpenExercise: (Long) -> Unit,
    viewModel: PersonalRecordsViewModel = hiltViewModel(),
) {
    val records by viewModel.records.collectAsStateWithLifecycle()
    val exercises by viewModel.exercises.collectAsStateWithLifecycle()
    val grouped = remember(records) { records.groupBy { it.exerciseId } }
    val semantic = MyonicTheme.semantic

    var showExercisePicker by remember { mutableStateOf(false) }
    var pickedExercise by remember { mutableStateOf<ExerciseModel?>(null) }

    Scaffold(
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showExercisePicker = true },
                shape = RoundedCornerShape(18.dp),
            ) {
                Icon(painterResource(R.drawable.ic_add), contentDescription = "Добавить рекорд")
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
                    title = "Зал славы (PR)",
                    subtitle = RussianPlural.records(records.size),
                    onBack = onBack,
                )
            }

            if (grouped.isEmpty()) {
                item {
                    EmptyStateCard(
                        iconRes = R.drawable.ic_trophy,
                        title = "Рекордов пока нет",
                        subtitle = "Они фиксируются автоматически во время тренировок или добавляются вручную",
                        actionLabel = "Добавить рекорд",
                        onAction = { showExercisePicker = true },
                    )
                }
            } else {
                items(grouped.entries.toList(), key = { it.key }) { (exId, list) ->
                    MyonicCard(onClick = { onOpenExercise(exId) }) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = list.first().exerciseName,
                                    style = MaterialTheme.typography.titleMedium,
                                    modifier = Modifier.weight(1f),
                                )
                                Icon(
                                    painterResource(R.drawable.ic_chevron_right),
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            list.sortedByDescending { it.weight }.forEach { rec ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    StatusBadge(
                                        text = rec.type.shortLabel,
                                        containerColor = semantic.warningContainer,
                                        contentColor = semantic.prAccent,
                                        iconRes = R.drawable.ic_trophy,
                                    )
                                    Text(
                                        text = "${Formatters.weight(rec.weight)} × ${rec.reps}",
                                        style = MaterialTheme.typography.titleSmall,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Text(
                                        text = DateTimeUtils.formatShortDate(DateTimeUtils.instantToLocalDate(rec.achievedAtEpochMillis)),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    IconButton(
                                        onClick = { viewModel.delete(rec.id, exId) },
                                        modifier = Modifier.size(34.dp),
                                    ) {
                                        Icon(
                                            painterResource(R.drawable.ic_delete),
                                            contentDescription = "Удалить",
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
        }
    }

    if (showExercisePicker) {
        ExercisePickerSheet(
            exercises = exercises,
            title = "Выберите упражнение для PR",
            onSelect = { ex ->
                showExercisePicker = false
                pickedExercise = ex
            },
            onDismiss = { showExercisePicker = false },
        )
    }

    pickedExercise?.let { ex ->
        AddManualPrDialog(
            exerciseName = ex.name,
            onSave = { w, r, type ->
                viewModel.addManual(ex.id, w, r, type)
                pickedExercise = null
            },
            onDismiss = { pickedExercise = null },
        )
    }
}
