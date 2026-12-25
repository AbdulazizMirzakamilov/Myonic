package com.myonic.app.ui.screens.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.myonic.app.R
import com.myonic.app.core.format.Formatters
import com.myonic.app.core.time.DateTimeUtils
import com.myonic.app.data.repository.BodyMeasurementRepository
import com.myonic.app.data.repository.PersonalRecordRepository
import com.myonic.app.data.repository.ProfileRepository
import com.myonic.app.data.repository.ProgramRepository
import com.myonic.app.data.repository.WorkoutSessionRepository
import com.myonic.app.domain.calculator.OneRepMaxCalculator
import com.myonic.app.domain.model.BodyMeasurementModel
import com.myonic.app.domain.model.UserProfileModel
import com.myonic.app.ui.components.LabeledStepSlider
import com.myonic.app.ui.components.MyonicCard
import com.myonic.app.ui.components.MyonicTopHeader
import com.myonic.app.ui.components.NavActionCard
import com.myonic.app.ui.components.SectionKicker
import com.myonic.app.ui.components.StatTile
import com.myonic.app.ui.components.StatusBadge
import com.myonic.app.ui.components.StepperField
import com.myonic.app.ui.theme.MyonicTheme
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import javax.inject.Inject

// ---------------- ViewModels ----------------

@HiltViewModel
class ProfileViewModel @Inject constructor(
    profileRepo: ProfileRepository,
    measurementRepo: BodyMeasurementRepository,
    sessionRepo: WorkoutSessionRepository,
    recordRepo: PersonalRecordRepository,
    programRepo: ProgramRepository,
) : ViewModel() {
    val profile: StateFlow<UserProfileModel> = profileRepo.observe()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UserProfileModel())

    val latestMeasurement: StateFlow<BodyMeasurementModel?> = measurementRepo.observeLatest()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val workoutsCount: StateFlow<Int> = sessionRepo.observeCompletedCount()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    val prCount: StateFlow<Int> = recordRepo.observeCount()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    val programsCount: StateFlow<Int> = programRepo.observeActiveProgramCount()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)
}

@HiltViewModel
class ProfileEditViewModel @Inject constructor(
    private val profileRepo: ProfileRepository,
    measurementRepo: BodyMeasurementRepository,
) : ViewModel() {
    val profile: StateFlow<UserProfileModel> = profileRepo.observe()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UserProfileModel())

    val latestMeasurement: StateFlow<BodyMeasurementModel?> = measurementRepo.observeLatest()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun save(
        name: String,
        birthDate: LocalDate?,
        heightCm: Double?,
        weightKg: Double?,
        onDone: () -> Unit,
        onError: (String) -> Unit,
    ) {
        viewModelScope.launch {
            runCatching { profileRepo.save(name, birthDate, heightCm, weightKg) }
                .onSuccess { onDone() }
                .onFailure { onError(it.message ?: "Ошибка сохранения") }
        }
    }
}

// ---------------- Screens ----------------

@Composable
fun ProfileScreen(
    contentBottomPadding: Dp,
    onEditProfile: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenPersonalRecords: () -> Unit,
    onOpenPrograms: () -> Unit,
    onOpenOneRepMax: () -> Unit,
    onOpenSettings: () -> Unit,
    viewModel: ProfileViewModel = hiltViewModel(),
) {
    val profile by viewModel.profile.collectAsStateWithLifecycle()
    val latestWeight by viewModel.latestMeasurement.collectAsStateWithLifecycle()
    val workoutsCount by viewModel.workoutsCount.collectAsStateWithLifecycle()
    val prCount by viewModel.prCount.collectAsStateWithLifecycle()
    val programsCount by viewModel.programsCount.collectAsStateWithLifecycle()
    val semantic = MyonicTheme.semantic

    val meta = remember(profile, latestWeight) {
        buildList {
            profile.age()?.let { add("$it лет") }
            profile.heightCm?.let { add("${Formatters.numberCompact(it)} см") }
            latestWeight?.let { add(Formatters.weight(it.weightKg)) }
        }.joinToString(" • ").ifEmpty { "Нажмите, чтобы заполнить профиль" }
    }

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
                MyonicTopHeader(title = "Профиль", subtitle = "Атлет, инструменты и настройки")
            }

            item {
                MyonicCard(onClick = onEditProfile) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(56.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = profile.initial(),
                                style = MaterialTheme.typography.headlineSmall,
                                color = MaterialTheme.colorScheme.onPrimary,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(profile.displayName(), style = MaterialTheme.typography.titleLarge)
                            Text(
                                text = meta,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        StatusBadge(
                            text = "Изм.",
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    StatTile("Тренировки", workoutsCount.toString(), onClick = onOpenHistory, modifier = Modifier.weight(1f))
                    StatTile("Рекорды", prCount.toString(), valueColor = semantic.prAccent, onClick = onOpenPersonalRecords, modifier = Modifier.weight(1f))
                    StatTile("Программы", programsCount.toString(), onClick = onOpenPrograms, modifier = Modifier.weight(1f))
                }
            }

            item { SectionKicker("Инструменты") }

            item {
                NavActionCard(
                    title = "Калькулятор 1ПМ (жим лёжа)",
                    subtitle = "7 формул и среднее значение без лишних таблиц",
                    iconRes = R.drawable.ic_calculate,
                    iconBg = semantic.plannedContainer,
                    iconTint = semantic.planned,
                    onClick = onOpenOneRepMax,
                )
            }

            item { SectionKicker("Приложение") }

            item {
                NavActionCard(
                    title = "Настройки",
                    subtitle = "Темы Material You и AMOLED, таймер отдыха, уведомления, бэкапы",
                    iconRes = R.drawable.ic_settings,
                    onClick = onOpenSettings,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileEditScreen(
    onBack: () -> Unit,
    onOpenMeasurements: () -> Unit,
    viewModel: ProfileEditViewModel = hiltViewModel(),
) {
    val profile by viewModel.profile.collectAsStateWithLifecycle()
    val latest by viewModel.latestMeasurement.collectAsStateWithLifecycle()

    var name by remember { mutableStateOf("") }
    var heightText by remember { mutableStateOf("") }
    var weightText by remember { mutableStateOf("") }
    var birthDate by remember { mutableStateOf<LocalDate?>(null) }
    var showDatePicker by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var profileInitialized by remember { mutableStateOf(false) }
    var weightInitialized by remember { mutableStateOf(false) }

    LaunchedEffect(profile) {
        if (!profileInitialized && profile.updatedAtEpochMillis > 0) {
            name = profile.name
            heightText = profile.heightCm?.let { Formatters.numberCompact(it) }.orEmpty()
            birthDate = profile.birthDate
            profileInitialized = true
        }
    }
    LaunchedEffect(latest) {
        if (!weightInitialized && latest != null) {
            weightText = Formatters.numberCompact(latest!!.weightKg)
            weightInitialized = true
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
                bottom = innerPadding.calculateBottomPadding() + 36.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item { MyonicTopHeader(title = "Редактировать профиль", onBack = onBack) }
            item {
                MyonicCard {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        OutlinedTextField(
                            value = name,
                            onValueChange = { if (it.length <= 100) name = it; error = null },
                            label = { Text("Имя") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth(),
                        )
                        OutlinedTextField(
                            value = heightText,
                            onValueChange = { heightText = it; error = null },
                            label = { Text("Рост (см)") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Text(
                            text = "Дата рождения",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        OutlinedButton(
                            onClick = { showDatePicker = true },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth().height(50.dp),
                        ) {
                            Text(
                                birthDate?.let { DateTimeUtils.formatFullDate(it) }
                                    ?: "Указать дату рождения"
                            )
                        }
                    }
                }
            }
            item {
                MyonicCard {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("Текущий вес", style = MaterialTheme.typography.titleSmall)
                            TextButton(onClick = onOpenMeasurements) { Text("История замеров") }
                        }
                        OutlinedTextField(
                            value = weightText,
                            onValueChange = { weightText = it; error = null },
                            label = { Text("Вес (кг)") },
                            supportingText = { Text("При изменении сохранится замер на сегодня") },
                            singleLine = true,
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
                        val h = Formatters.parseDecimal(heightText)
                        val w = Formatters.parseDecimal(weightText)?.takeIf {
                            latest == null || kotlin.math.abs(it - latest!!.weightKg) > 0.01
                        }
                        viewModel.save(
                            name = name,
                            birthDate = birthDate,
                            heightCm = h,
                            weightKg = w,
                            onDone = onBack,
                            onError = { error = it },
                        )
                    },
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                ) { Text("Сохранить профиль", fontWeight = FontWeight.SemiBold) }
            }
        }
    }

    if (showDatePicker) {
        val initial = birthDate ?: LocalDate.of(2000, 1, 1)
        val state = rememberDatePickerState(
            initialSelectedDateMillis = initial.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let {
                        birthDate = Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()
                    }
                    showDatePicker = false
                }) { Text("Готово") }
            },
            dismissButton = { TextButton(onClick = { showDatePicker = false }) { Text("Отмена") } },
        ) { DatePicker(state = state) }
    }
}

@Composable
fun OneRepMaxScreen(
    onBack: () -> Unit,
) {
    var weightText by remember { mutableStateOf("90") }
    var reps by remember { mutableIntStateOf(5) }

    val weight = Formatters.parseDecimal(weightText) ?: 0.0
    val estimate = remember(weight, reps) { OneRepMaxCalculator.estimateAll(weight, reps) }
    val semantic = MyonicTheme.semantic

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
                MyonicTopHeader(
                    title = "Калькулятор 1ПМ",
                    subtitle = "Только для жима лёжа со штангой",
                    onBack = onBack,
                )
            }
            item {
                MyonicCard {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        StepperField(
                            label = "Вес в жиме лёжа (кг)",
                            valueText = weightText,
                            onValueChange = { weightText = it },
                            onDecrement = {
                                val next = ((Formatters.parseDecimal(weightText) ?: 0.0) - 2.5).coerceAtLeast(2.5)
                                weightText = Formatters.numberCompact(next)
                            },
                            onIncrement = {
                                val next = (Formatters.parseDecimal(weightText) ?: 0.0) + 2.5
                                weightText = Formatters.numberCompact(next)
                            },
                        )
                        LabeledStepSlider(
                            label = "Количество повторений",
                            valueText = "$reps повт.",
                            value = reps.toFloat(),
                            valueRange = 1f..OneRepMaxCalculator.MAX_REPS.toFloat(),
                            stepSize = 1f,
                            minLabel = "1",
                            maxLabel = "${OneRepMaxCalculator.MAX_REPS}",
                            onValueChange = { reps = kotlin.math.round(it).toInt().coerceIn(1, OneRepMaxCalculator.MAX_REPS) },
                        )
                        Text(
                            text = "Формулы рассчитаны под жим лёжа и не применяются к приседу и становой тяге.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            estimate?.let { est ->
                val roundedWholeKg = kotlin.math.floor(est.averageKg + 0.5).toInt()
                item {
                    MyonicCard(containerColor = MaterialTheme.colorScheme.primaryContainer) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = "СРЕДНЕЕ ПО ВСЕМ ФОРМУЛАМ",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Text(
                                text = "$roundedWholeKg кг",
                                style = MaterialTheme.typography.displaySmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Text(
                                text = "Точное среднее: ${Formatters.weight(est.averageKg)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f),
                            )
                            if (est.isLowAccuracy) {
                                Spacer(Modifier.height(4.dp))
                                StatusBadge(
                                    text = "Свыше 10 повторов точность ниже",
                                    containerColor = semantic.warningContainer,
                                    contentColor = semantic.warning,
                                    iconRes = R.drawable.ic_warning,
                                )
                            }
                        }
                    }
                }

                item {
                    MyonicCard {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("Результат по каждой формуле", style = MaterialTheme.typography.titleMedium)
                            est.results.forEach { f ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = f.formula.label,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Text(
                                        text = Formatters.weight(f.valueKg),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold,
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
