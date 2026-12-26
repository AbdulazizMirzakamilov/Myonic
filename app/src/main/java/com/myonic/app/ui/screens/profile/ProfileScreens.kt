package com.myonic.app.ui.screens.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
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
import com.myonic.app.core.i18n.AppStrings
import com.myonic.app.core.i18n.ExerciseLocalization
import com.myonic.app.core.i18n.LocaleHelper
import com.myonic.app.core.time.DateTimeUtils
import com.myonic.app.data.repository.BodyMeasurementRepository
import com.myonic.app.data.repository.PersonalRecordRepository
import com.myonic.app.data.repository.ProfileRepository
import com.myonic.app.data.repository.ProgramRepository
import com.myonic.app.data.repository.WorkoutSessionRepository
import com.myonic.app.domain.calculator.OneRepMaxCalculator
import com.myonic.app.domain.calculator.OneRepMaxFormula
import com.myonic.app.domain.model.BodyMeasurementModel
import com.myonic.app.domain.model.PersonalRecordModel
import com.myonic.app.domain.model.RecordType
import com.myonic.app.domain.model.UserProfileModel
import com.myonic.app.ui.components.LabeledStepSlider
import com.myonic.app.ui.components.MyonicCard
import com.myonic.app.ui.components.MyonicTopHeader
import com.myonic.app.ui.components.SectionKicker
import com.myonic.app.ui.components.StatusBadge
import com.myonic.app.ui.components.StepperField
import com.myonic.app.ui.theme.MyonicTheme
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.temporal.TemporalAdjusters
import javax.inject.Inject

// ---------------- ViewModels ----------------

@Immutable
data class ProfileOverviewState(
    val workoutsCount: Int = 0,
    val totalVolumeKg: Double = 0.0,
    val workoutsThisWeek: Int = 0,
    val trainedDaysThisWeek: Set<DayOfWeek> = emptySet(),
    val weekStreak: Int = 0,
    val lastWorkoutMillis: Long? = null,
    val prCount: Int = 0,
    val topLifts: List<PersonalRecordModel> = emptyList(),
    val programsCount: Int = 0,
    val activeProgramName: String? = null,
    val activeCycleProgress: Pair<Int, Int>? = null,
)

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

    val overview: StateFlow<ProfileOverviewState> = combine(
        sessionRepo.observeCompletedSessionList(),
        recordRepo.observeAllWithExercises(),
        programRepo.observeProgramsFull(),
    ) { sessions, records, programs ->
        val today = LocalDate.now()
        val weekStart = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val weekEnd = weekStart.plusDays(6)

        val sessionDates = sessions.map { DateTimeUtils.instantToLocalDate(it.finishedAtEpochMillis) }
        val thisWeekDates = sessionDates.filter { !it.isBefore(weekStart) && !it.isAfter(weekEnd) }

        val activeWeekStarts = sessionDates
            .map { it.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)) }
            .toSet()
        var streak = 0
        var cursor = if (weekStart in activeWeekStarts) weekStart else weekStart.minusWeeks(1)
        while (cursor in activeWeekStarts) {
            streak++
            cursor = cursor.minusWeeks(1)
        }

        val bigThreePriority = mapOf(
            "Приседания со штангой" to 0,
            "Жим лёжа" to 1,
            "Становая тяга" to 2,
        )
        val bestByExercise = records
            .filter { it.type == RecordType.MAX_WEIGHT }
            .groupBy { it.exerciseId }
            .values
            .mapNotNull { list -> list.maxWithOrNull(compareBy({ it.weight }, { it.reps }, { it.achievedAtEpochMillis })) }
        val topLifts = bestByExercise
            .sortedWith(
                compareBy<PersonalRecordModel> { bigThreePriority[it.exerciseName] ?: 99 }
                    .thenByDescending { it.weight }
            )
            .take(3)

        val activeProgram = programs.firstOrNull { it.program.isActive }
        ProfileOverviewState(
            workoutsCount = sessions.size,
            totalVolumeKg = sessions.sumOf { it.totalVolumeKg },
            workoutsThisWeek = thisWeekDates.size,
            trainedDaysThisWeek = thisWeekDates.map { it.dayOfWeek }.toSet(),
            weekStreak = streak,
            lastWorkoutMillis = sessions.maxOfOrNull { it.finishedAtEpochMillis },
            prCount = records.size,
            topLifts = topLifts,
            programsCount = programs.size,
            activeProgramName = activeProgram?.program?.name,
            activeCycleProgress = activeProgram?.cycle?.let { it.currentWeekIndex to it.totalWeeks },
        )
    }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ProfileOverviewState())
}

@HiltViewModel
class ProfileEditViewModel @Inject constructor(
    private val profileRepo: ProfileRepository,
    measurementRepo: BodyMeasurementRepository,
    private val appStrings: AppStrings,
) : ViewModel() {
    val initialProfile: UserProfileModel? = profileRepo.cached
    val initialLatest: BodyMeasurementModel? = measurementRepo.cachedLatest

    val profile: StateFlow<UserProfileModel> = profileRepo.observe()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), initialProfile ?: UserProfileModel())

    val latestMeasurement: StateFlow<BodyMeasurementModel?> = measurementRepo.observeLatest()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), initialLatest)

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
                .onFailure { onError(it.message ?: appStrings.get(R.string.feat_error_save)) }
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
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val profile by viewModel.profile.collectAsStateWithLifecycle()
    val latestWeight by viewModel.latestMeasurement.collectAsStateWithLifecycle()
    val overview by viewModel.overview.collectAsStateWithLifecycle()
    val semantic = MyonicTheme.semantic
    val cs = MaterialTheme.colorScheme

    val cmUnit = stringResource(R.string.unit_cm)
    val bioPills = remember(profile, latestWeight, context, cmUnit) {
        buildList {
            profile.age()?.let { age ->
                val ageText = if (LocaleHelper.isRussian(LocaleHelper.currentLocale(context))) {
                    RussianPlural.format(age, "год", "года", "лет")
                } else {
                    context.getString(R.string.feat_profile_age_en, age)
                }
                add(ageText)
            }
            profile.heightCm?.let { add("${Formatters.numberCompact(it)} $cmUnit") }
            latestWeight?.let { add(Formatters.weight(it.weightKg)) }
        }
    }

    val heroGradient = remember(cs.primaryContainer, cs.surfaceContainerLow) {
        Brush.verticalGradient(
            colors = listOf(
                cs.primaryContainer.copy(alpha = 0.55f),
                cs.surfaceContainerLow,
            )
        )
    }

    val today = remember { LocalDate.now() }
    val weekStart = remember(today) { today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)) }

    Scaffold(containerColor = cs.background) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = innerPadding.calculateTopPadding()),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                bottom = contentBottomPadding + 28.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Top bar with direct Edit & Settings actions
            item(key = "header") {
                MyonicTopHeader(
                    title = stringResource(R.string.nav_profile),
                    subtitle = stringResource(R.string.feat_profile_subtitle),
                    trailing = {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilledTonalIconButton(
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onEditProfile()
                                },
                                modifier = Modifier.size(48.dp),
                                shape = RoundedCornerShape(14.dp),
                                colors = IconButtonDefaults.filledTonalIconButtonColors(
                                    containerColor = cs.surfaceContainerHigh,
                                    contentColor = cs.onSurface,
                                ),
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_edit),
                                    contentDescription = stringResource(R.string.feat_action_edit_short),
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                            FilledTonalIconButton(
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onOpenSettings()
                                },
                                modifier = Modifier.size(48.dp),
                                shape = RoundedCornerShape(14.dp),
                                colors = IconButtonDefaults.filledTonalIconButtonColors(
                                    containerColor = cs.surfaceContainerHigh,
                                    contentColor = cs.onSurface,
                                ),
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_settings),
                                    contentDescription = stringResource(R.string.feat_settings_title),
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                    },
                )
            }

            // Editorial Athlete Hero Card with integrated metrics strip
            item(key = "hero") {
                val heroShape = RoundedCornerShape(28.dp)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(heroShape)
                        .background(heroGradient)
                        .border(
                            width = 1.dp,
                            color = cs.outlineVariant.copy(alpha = 0.45f),
                            shape = heroShape,
                        )
                        .clickable {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onEditProfile()
                        }
                        .padding(horizontal = 18.dp, vertical = 22.dp),
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(84.dp)
                                .clip(CircleShape)
                                .background(cs.primary.copy(alpha = 0.14f))
                                .border(1.5.dp, cs.primary.copy(alpha = 0.45f), CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(68.dp)
                                    .clip(CircleShape)
                                    .background(cs.primary),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = profile.initial(),
                                    style = MaterialTheme.typography.headlineMedium,
                                    color = cs.onPrimary,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }

                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = profile.name.trim().ifEmpty { stringResource(R.string.feat_profile_default_name) },
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (bioPills.isNotEmpty()) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    bioPills.forEach { label ->
                                        Surface(
                                            shape = RoundedCornerShape(10.dp),
                                            color = cs.surface.copy(alpha = 0.65f),
                                        ) {
                                            Text(
                                                text = label,
                                                style = MaterialTheme.typography.labelMedium,
                                                color = cs.onSurfaceVariant,
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                                maxLines = 1,
                                            )
                                        }
                                    }
                                }
                            } else {
                                Text(
                                    text = stringResource(R.string.feat_profile_empty_meta),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = cs.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }

                        // Integrated 3-metric bar
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(20.dp),
                            color = cs.surfaceContainer.copy(alpha = 0.85f),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 12.dp, horizontal = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                HeroMetricColumn(
                                    value = overview.workoutsCount.toString(),
                                    label = stringResource(R.string.feat_stat_workouts),
                                    onClick = onOpenHistory,
                                    modifier = Modifier.weight(1f),
                                )
                                Box(
                                    modifier = Modifier
                                        .width(1.dp)
                                        .height(34.dp)
                                        .background(cs.outlineVariant.copy(alpha = 0.5f)),
                                )
                                HeroMetricColumn(
                                    value = overview.prCount.toString(),
                                    label = stringResource(R.string.feat_stat_records_short),
                                    valueColor = semantic.prAccent,
                                    onClick = onOpenPersonalRecords,
                                    modifier = Modifier.weight(1f),
                                )
                                Box(
                                    modifier = Modifier
                                        .width(1.dp)
                                        .height(34.dp)
                                        .background(cs.outlineVariant.copy(alpha = 0.5f)),
                                )
                                HeroMetricColumn(
                                    value = Formatters.volume(overview.totalVolumeKg),
                                    label = stringResource(R.string.feat_prof_volume_label),
                                    onClick = onOpenHistory,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                }
            }

            // Weekly Consistency Strip
            item(key = "weekly_rhythm") {
                MyonicCard(
                    onClick = onOpenHistory,
                    contentPadding = PaddingValues(16.dp),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = stringResource(R.string.feat_prof_this_week),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Text(
                                    text = RussianPlural.workouts(overview.workoutsThisWeek),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = cs.onSurfaceVariant,
                                )
                            }
                            if (overview.weekStreak > 0) {
                                StatusBadge(
                                    text = stringResource(R.string.feat_prof_streak_weeks, overview.weekStreak),
                                    containerColor = semantic.successContainer,
                                    contentColor = semantic.success,
                                    iconRes = R.drawable.ic_bolt,
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            DayOfWeek.entries.forEachIndexed { idx, dow ->
                                val date = weekStart.plusDays(idx.toLong())
                                val done = dow in overview.trainedDaysThisWeek
                                val isToday = date == today
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Text(
                                        text = DateTimeUtils.dayOfWeekShort(dow),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (isToday) cs.primary else cs.onSurfaceVariant,
                                        fontWeight = if (isToday) FontWeight.Bold else FontWeight.Normal,
                                    )
                                    Box(
                                        modifier = Modifier
                                            .size(34.dp)
                                            .clip(CircleShape)
                                            .background(
                                                when {
                                                    done -> cs.primary
                                                    isToday -> cs.primaryContainer
                                                    else -> cs.surfaceContainerHigh
                                                }
                                            )
                                            .then(
                                                if (isToday && !done) {
                                                    Modifier.border(1.5.dp, cs.primary, CircleShape)
                                                } else {
                                                    Modifier
                                                }
                                            ),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        if (done) {
                                            Icon(
                                                painter = painterResource(R.drawable.ic_check),
                                                contentDescription = null,
                                                tint = cs.onPrimary,
                                                modifier = Modifier.size(16.dp),
                                            )
                                        } else {
                                            Text(
                                                text = date.dayOfMonth.toString(),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (isToday) cs.primary else cs.onSurfaceVariant,
                                                fontWeight = if (isToday) FontWeight.Bold else FontWeight.Medium,
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        Text(
                            text = overview.lastWorkoutMillis?.let { millis ->
                                stringResource(
                                    R.string.feat_prof_last_workout,
                                    DateTimeUtils.formatShortDate(DateTimeUtils.instantToLocalDate(millis)),
                                )
                            } ?: stringResource(R.string.feat_prof_no_workouts_yet),
                            style = MaterialTheme.typography.labelSmall,
                            color = cs.onSurfaceVariant,
                        )
                    }
                }
            }

            // Top Lifts / PR Showcase
            item(key = "top_lifts") {
                MyonicCard(
                    onClick = onOpenPersonalRecords,
                    contentPadding = PaddingValues(16.dp),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_trophy),
                                    contentDescription = null,
                                    tint = semantic.prAccent,
                                    modifier = Modifier.size(18.dp),
                                )
                                Text(
                                    text = stringResource(R.string.feat_prof_top_lifts),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                            Text(
                                text = stringResource(R.string.feat_prof_see_all),
                                style = MaterialTheme.typography.labelMedium,
                                color = cs.primary,
                            )
                        }

                        if (overview.topLifts.isEmpty()) {
                            Text(
                                text = stringResource(R.string.feat_prof_top_lifts_empty),
                                style = MaterialTheme.typography.bodySmall,
                                color = cs.onSurfaceVariant,
                            )
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                overview.topLifts.forEach { pr ->
                                    Surface(
                                        modifier = Modifier.weight(1f),
                                        shape = RoundedCornerShape(16.dp),
                                        color = cs.surfaceContainer,
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 12.dp),
                                            verticalArrangement = Arrangement.spacedBy(4.dp),
                                        ) {
                                            Text(
                                                text = ExerciseLocalization.displayName(context, pr.exerciseName),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = cs.onSurfaceVariant,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis,
                                                minLines = 2,
                                            )
                                            Text(
                                                text = Formatters.weight(pr.weight),
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = semantic.prAccent,
                                                maxLines = 1,
                                            )
                                            Text(
                                                text = "×${pr.reps}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = cs.onSurfaceVariant,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Balanced 2×2 Quick Hub Grid
            item(key = "quick_kicker") { SectionKicker(stringResource(R.string.feat_prof_quick_access)) }

            item(key = "quick_grid") {
                val programSub = when {
                    overview.activeProgramName != null && overview.activeCycleProgress != null -> {
                        val (cur, total) = overview.activeCycleProgress!!
                        "${overview.activeProgramName} • $cur/$total"
                    }
                    overview.activeProgramName != null -> overview.activeProgramName!!
                    else -> stringResource(R.string.feat_prof_no_active_program)
                }
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        ProfileHubTile(
                            title = stringResource(R.string.feat_prof_active_program),
                            subtitle = programSub,
                            iconRes = R.drawable.ic_dumbbell,
                            iconBg = cs.primaryContainer,
                            iconTint = cs.primary,
                            onClick = onOpenPrograms,
                            modifier = Modifier.weight(1f),
                        )
                        ProfileHubTile(
                            title = stringResource(R.string.feat_profile_1rm_title),
                            subtitle = stringResource(R.string.feat_prof_1rm_short_sub),
                            iconRes = R.drawable.ic_calculate,
                            iconBg = semantic.plannedContainer,
                            iconTint = semantic.planned,
                            onClick = onOpenOneRepMax,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        ProfileHubTile(
                            title = stringResource(R.string.feat_prof_history_title),
                            subtitle = RussianPlural.workouts(overview.workoutsCount),
                            iconRes = R.drawable.ic_history,
                            iconBg = semantic.successContainer,
                            iconTint = semantic.success,
                            onClick = onOpenHistory,
                            modifier = Modifier.weight(1f),
                        )
                        ProfileHubTile(
                            title = stringResource(R.string.feat_settings_title),
                            subtitle = stringResource(R.string.feat_prof_settings_short_sub),
                            iconRes = R.drawable.ic_settings,
                            iconBg = cs.surfaceContainerHigh,
                            iconTint = cs.onSurfaceVariant,
                            onClick = onOpenSettings,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HeroMetricColumn(
    value: String,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    valueColor: Color = MaterialTheme.colorScheme.onSurface,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = valueColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun ProfileHubTile(
    title: String,
    subtitle: String,
    iconRes: Int,
    iconBg: Color,
    iconTint: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    MyonicCard(
        modifier = modifier,
        onClick = onClick,
        contentPadding = PaddingValues(14.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(iconBg),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(iconRes),
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(20.dp),
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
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
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val cs = MaterialTheme.colorScheme
    val profile by viewModel.profile.collectAsStateWithLifecycle()
    val latest by viewModel.latestMeasurement.collectAsStateWithLifecycle()

    val seedProfile = remember { viewModel.initialProfile }
    val seedLatest = remember { viewModel.initialLatest }
    val hasSeedProfile = seedProfile != null && seedProfile.updatedAtEpochMillis > 0

    var name by rememberSaveable { mutableStateOf(if (hasSeedProfile) seedProfile.name else "") }
    var heightText by rememberSaveable { mutableStateOf(if (hasSeedProfile) seedProfile.heightCm?.let { Formatters.numberCompact(it) }.orEmpty() else "") }
    var weightText by rememberSaveable { mutableStateOf(seedLatest?.let { Formatters.numberCompact(it.weightKg) }.orEmpty()) }
    var birthDateEpochDay by rememberSaveable { mutableStateOf<Long?>(if (hasSeedProfile) seedProfile.birthDate?.toEpochDay() else null) }
    val birthDate = remember(birthDateEpochDay) { birthDateEpochDay?.let { LocalDate.ofEpochDay(it) } }
    var showDatePicker by rememberSaveable { mutableStateOf(false) }
    var error by rememberSaveable { mutableStateOf<String?>(null) }
    var profileInitialized by rememberSaveable { mutableStateOf(hasSeedProfile) }
    var weightInitialized by rememberSaveable { mutableStateOf(seedLatest != null) }

    LaunchedEffect(profile) {
        if (!profileInitialized && profile.updatedAtEpochMillis > 0) {
            name = profile.name
            heightText = profile.heightCm?.let { Formatters.numberCompact(it) }.orEmpty()
            birthDateEpochDay = profile.birthDate?.toEpochDay()
            profileInitialized = true
        }
    }
    LaunchedEffect(latest) {
        if (!weightInitialized && latest != null) {
            weightText = Formatters.numberCompact(latest!!.weightKg)
            weightInitialized = true
        }
    }

    val draftName = name.trim().ifEmpty { stringResource(R.string.feat_profile_default_name) }
    val draftInitial = draftName.firstOrNull()?.uppercase() ?: "M"
    val parsedHeight = remember(heightText) { Formatters.parseDecimal(heightText) }
    val parsedWeight = remember(weightText) { Formatters.parseDecimal(weightText) }
    val draftAge = remember(birthDate) { UserProfileModel(birthDate = birthDate).age() }
    val ageLabel = remember(draftAge, context) {
        draftAge?.let { age ->
            if (LocaleHelper.isRussian(LocaleHelper.currentLocale(context))) {
                RussianPlural.format(age, "год", "года", "лет")
            } else {
                context.getString(R.string.feat_profile_age_en, age)
            }
        }
    }
    val bmiValue = remember(parsedHeight, parsedWeight) {
        if (parsedHeight != null && parsedWeight != null && parsedHeight in 80.0..260.0 && parsedWeight in 20.0..400.0) {
            val hMeters = parsedHeight / 100.0
            parsedWeight / (hMeters * hMeters)
        } else null
    }
    val heroGradient = remember(cs.primaryContainer, cs.surfaceContainerLow) {
        Brush.verticalGradient(
            colors = listOf(
                cs.primaryContainer.copy(alpha = 0.5f),
                cs.surfaceContainerLow,
            )
        )
    }
    val cmUnit = stringResource(R.string.unit_cm)
    val previewPills = buildList {
        ageLabel?.let { add(it) }
        parsedHeight?.takeIf { it > 0.0 }?.let { add("${Formatters.numberCompact(it)} $cmUnit") }
        parsedWeight?.takeIf { it > 0.0 }?.let { add(Formatters.weight(it)) }
        bmiValue?.let { add(stringResource(R.string.feat_prof_bmi, Formatters.numberCompact(it))) }
    }

    Scaffold(
        containerColor = cs.background,
        bottomBar = {
            Surface(
                color = cs.background,
                tonalElevation = 0.dp,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .imePadding()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    error?.let {
                        Text(
                            text = it,
                            color = cs.error,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(horizontal = 4.dp),
                        )
                    }
                    Button(
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            val w = parsedWeight?.takeIf {
                                latest == null || kotlin.math.abs(it - latest!!.weightKg) > 0.01
                            }
                            viewModel.save(
                                name = name,
                                birthDate = birthDate,
                                heightCm = parsedHeight,
                                weightKg = w,
                                onDone = onBack,
                                onError = { error = it },
                            )
                        },
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_check),
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.feat_profile_save), fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = innerPadding.calculateTopPadding()),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                bottom = innerPadding.calculateBottomPadding() + 24.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item(key = "header") {
                MyonicTopHeader(title = stringResource(R.string.feat_profile_edit_title), onBack = onBack)
            }

            // Live Avatar & Biometrics Preview Card
            item(key = "preview") {
                val cardShape = RoundedCornerShape(26.dp)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(cardShape)
                        .background(heroGradient)
                        .border(1.dp, cs.outlineVariant.copy(alpha = 0.45f), cardShape)
                        .padding(horizontal = 18.dp, vertical = 20.dp),
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(76.dp)
                                .clip(CircleShape)
                                .background(cs.primary.copy(alpha = 0.14f))
                                .border(1.5.dp, cs.primary.copy(alpha = 0.45f), CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(62.dp)
                                    .clip(CircleShape)
                                    .background(cs.primary),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = draftInitial,
                                    style = MaterialTheme.typography.headlineMedium,
                                    color = cs.onPrimary,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                        Text(
                            text = draftName,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (previewPills.isNotEmpty()) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                previewPills.forEach { pill ->
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = cs.surface.copy(alpha = 0.7f),
                                    ) {
                                        Text(
                                            text = pill,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = cs.onSurfaceVariant,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                            maxLines = 1,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Identity section
            item(key = "identity_kicker") {
                SectionKicker(stringResource(R.string.feat_prof_edit_identity))
            }
            item(key = "identity_card") {
                MyonicCard(contentPadding = PaddingValues(16.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        OutlinedTextField(
                            value = name,
                            onValueChange = { if (it.length <= 100) name = it; error = null },
                            label = { Text(stringResource(R.string.feat_profile_name_label)) },
                            leadingIcon = {
                                Icon(
                                    painter = painterResource(R.drawable.ic_nav_profile_outlined),
                                    contentDescription = null,
                                    modifier = Modifier.size(20.dp),
                                )
                            },
                            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                            singleLine = true,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.fillMaxWidth(),
                        )

                        // Sleek date-of-birth selector row matching input aesthetics
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .border(1.dp, cs.outlineVariant, RoundedCornerShape(16.dp))
                                .clickable {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    showDatePicker = true
                                },
                            shape = RoundedCornerShape(16.dp),
                            color = cs.surfaceContainer,
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(cs.primaryContainer),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_calendar_today),
                                        contentDescription = null,
                                        tint = cs.primary,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                    Text(
                                        text = stringResource(R.string.feat_profile_dob_label),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = cs.onSurfaceVariant,
                                    )
                                    Text(
                                        text = birthDate?.let { DateTimeUtils.formatFullDate(it) }
                                            ?: stringResource(R.string.feat_profile_dob_placeholder),
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = if (birthDate != null) FontWeight.Medium else FontWeight.Normal,
                                        color = if (birthDate != null) cs.onSurface else cs.onSurfaceVariant,
                                    )
                                }
                                if (ageLabel != null) {
                                    StatusBadge(
                                        text = ageLabel,
                                        containerColor = cs.surfaceContainerHigh,
                                        contentColor = cs.onSurfaceVariant,
                                    )
                                }
                                Icon(
                                    painter = painterResource(R.drawable.ic_chevron_right),
                                    contentDescription = null,
                                    tint = cs.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                }
            }

            // Body metrics section
            item(key = "metrics_kicker") {
                SectionKicker(stringResource(R.string.feat_prof_edit_metrics))
            }
            item(key = "metrics_card") {
                MyonicCard(contentPadding = PaddingValues(16.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            OutlinedTextField(
                                value = heightText,
                                onValueChange = { heightText = it; error = null },
                                label = { Text(stringResource(R.string.feat_profile_height_label)) },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier.weight(1f),
                            )
                            OutlinedTextField(
                                value = weightText,
                                onValueChange = { weightText = it; error = null },
                                label = { Text(stringResource(R.string.feat_weight_kg_label)) },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier.weight(1f),
                            )
                        }

                        Text(
                            text = stringResource(R.string.feat_profile_weight_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = cs.onSurfaceVariant,
                        )

                        // Measurements history shortcut row
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .clickable {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onOpenMeasurements()
                                },
                            shape = RoundedCornerShape(14.dp),
                            color = cs.surfaceContainer,
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(MyonicTheme.semantic.successContainer),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_scale),
                                        contentDescription = null,
                                        tint = MyonicTheme.semantic.success,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                                Text(
                                    text = stringResource(R.string.feat_meas_history_kicker),
                                    style = MaterialTheme.typography.titleSmall,
                                    modifier = Modifier.weight(1f),
                                )
                                Icon(
                                    painter = painterResource(R.drawable.ic_chevron_right),
                                    contentDescription = null,
                                    tint = cs.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showDatePicker) {
        val today = remember { LocalDate.now() }
        val minDob = remember(today) { UserProfileModel.minBirthDate(today) }
        val maxDob = remember(today) { UserProfileModel.maxBirthDate(today) }
        val minMillis = remember(minDob) { minDob.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli() }
        val maxMillis = remember(maxDob) { maxDob.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli() }
        val initial = (birthDate ?: LocalDate.of(2000, 1, 1)).let {
            when {
                it.isBefore(minDob) -> minDob
                it.isAfter(maxDob) -> maxDob
                else -> it
            }
        }
        val state = rememberDatePickerState(
            initialSelectedDateMillis = initial.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
            yearRange = minDob.year..maxDob.year,
            selectableDates = object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long): Boolean =
                    utcTimeMillis in minMillis..maxMillis

                override fun isSelectableYear(year: Int): Boolean =
                    year in minDob.year..maxDob.year
            },
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let {
                        val picked = Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()
                        if (UserProfileModel.isValidBirthDate(picked, today)) {
                            birthDateEpochDay = picked.toEpochDay()
                        }
                    }
                    showDatePicker = false
                }) { Text(stringResource(R.string.action_done)) }
            },
            dismissButton = { TextButton(onClick = { showDatePicker = false }) { Text(stringResource(R.string.action_cancel)) } },
        ) { DatePicker(state = state) }
    }
}

@Composable
fun OneRepMaxScreen(
    onBack: () -> Unit,
) {
    var weightText by rememberSaveable { mutableStateOf("90") }
    var reps by rememberSaveable { mutableIntStateOf(5) }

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
                    title = stringResource(R.string.feat_1rm_title),
                    subtitle = stringResource(R.string.feat_1rm_subtitle),
                    onBack = onBack,
                )
            }
            item {
                MyonicCard {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        StepperField(
                            label = stringResource(R.string.feat_1rm_weight_label),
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
                            label = stringResource(R.string.feat_1rm_reps_label),
                            valueText = stringResource(R.string.feat_1rm_reps_value, reps),
                            value = reps.toFloat(),
                            valueRange = 1f..OneRepMaxCalculator.MAX_REPS.toFloat(),
                            stepSize = 1f,
                            minLabel = "1",
                            maxLabel = "${OneRepMaxCalculator.MAX_REPS}",
                            onValueChange = { reps = kotlin.math.round(it).toInt().coerceIn(1, OneRepMaxCalculator.MAX_REPS) },
                        )
                        Text(
                            text = stringResource(R.string.feat_1rm_disclaimer),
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
                                text = stringResource(R.string.feat_1rm_avg_header),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Text(
                                text = Formatters.weight(roundedWholeKg.toDouble()),
                                style = MaterialTheme.typography.displaySmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Text(
                                text = stringResource(R.string.feat_1rm_exact_avg, Formatters.weight(est.averageKg)),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f),
                            )
                            if (est.isLowAccuracy) {
                                Spacer(Modifier.height(4.dp))
                                StatusBadge(
                                    text = stringResource(R.string.feat_1rm_low_accuracy),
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
                            Text(stringResource(R.string.feat_1rm_per_formula), style = MaterialTheme.typography.titleMedium)
                            est.results.forEach { f ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = stringResource(oneRepMaxFormulaLabelRes(f.formula)),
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

private fun oneRepMaxFormulaLabelRes(formula: OneRepMaxFormula): Int = when (formula) {
    OneRepMaxFormula.EPLEY -> R.string.feat_1rm_formula_epley
    OneRepMaxFormula.BRZYCKI -> R.string.feat_1rm_formula_brzycki
    OneRepMaxFormula.LANDER -> R.string.feat_1rm_formula_lander
    OneRepMaxFormula.LOMBARDI -> R.string.feat_1rm_formula_lombardi
    OneRepMaxFormula.MAYHEW -> R.string.feat_1rm_formula_mayhew
    OneRepMaxFormula.OCONNER -> R.string.feat_1rm_formula_oconner
    OneRepMaxFormula.WATHAN -> R.string.feat_1rm_formula_wathan
}
