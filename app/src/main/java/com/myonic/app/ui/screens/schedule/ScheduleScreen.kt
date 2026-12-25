package com.myonic.app.ui.screens.schedule

import android.content.Context
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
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
import com.myonic.app.core.i18n.ExerciseLocalization
import com.myonic.app.core.notification.MyonicNotificationService
import com.myonic.app.core.time.DateTimeUtils
import com.myonic.app.data.repository.ProgramRepository
import com.myonic.app.data.repository.ScheduleRepository
import com.myonic.app.data.repository.WorkoutSessionRepository
import com.myonic.app.domain.model.CalendarDayIndicators
import com.myonic.app.domain.model.CalendarWorkoutItem
import com.myonic.app.domain.model.CalendarWorkoutStatus
import com.myonic.app.domain.model.ProgramWithWorkouts
import com.myonic.app.ui.components.ActiveWorkoutConflictDialog
import com.myonic.app.ui.components.ConfirmActionDialog
import com.myonic.app.ui.components.EmptyStateCard
import com.myonic.app.ui.components.MyonicCard
import com.myonic.app.ui.components.MyonicTopHeader
import com.myonic.app.ui.components.StatusBadge
import com.myonic.app.ui.theme.MyonicTheme
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneOffset
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters
import java.time.temporal.WeekFields
import javax.inject.Inject

private const val CALENDAR_PAGER_COUNT = 10_001
private const val CALENDAR_INITIAL_PAGE = 5_000

sealed interface PendingStartAction {
    data object FreeWorkout : PendingStartAction
    data class FromProgram(val programWorkoutId: Long, val scheduledWorkoutId: Long? = null) : PendingStartAction
}

@HiltViewModel
class ScheduleViewModel @Inject constructor(
    private val scheduleRepo: ScheduleRepository,
    private val sessionRepo: WorkoutSessionRepository,
    private val programRepo: ProgramRepository,
    private val notificationService: MyonicNotificationService,
) : ViewModel() {
    private val _selectedDate = MutableStateFlow(LocalDate.now())
    val selectedDate: StateFlow<LocalDate> = _selectedDate.asStateFlow()

    private val _today = MutableStateFlow(LocalDate.now())
    val today: StateFlow<LocalDate> = _today.asStateFlow()

    private val _isMonthView = MutableStateFlow(false)
    val isMonthView: StateFlow<Boolean> = _isMonthView.asStateFlow()

    private val _visibleMonth = MutableStateFlow(YearMonth.now())
    val visibleMonth: StateFlow<YearMonth> = _visibleMonth.asStateFlow()

    private val _indicators = MutableStateFlow<Map<LocalDate, CalendarDayIndicators>>(emptyMap())
    val indicators: StateFlow<Map<LocalDate, CalendarDayIndicators>> = _indicators.asStateFlow()

    private val _dayWorkouts = MutableStateFlow<List<CalendarWorkoutItem>>(emptyList())
    val dayWorkouts: StateFlow<List<CalendarWorkoutItem>> = _dayWorkouts.asStateFlow()

    val programs: StateFlow<List<ProgramWithWorkouts>> = programRepo.observeProgramsFull()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _conflict = MutableStateFlow<Pair<PendingStartAction, Pair<Long, String>>?>(null)
    val conflict: StateFlow<Pair<PendingStartAction, Pair<Long, String>>?> = _conflict.asStateFlow()

    private var reloadJob: Job? = null

    init {
        viewModelScope.launch {
            // Keep schedule fresh whenever programs or completed workouts (incl. set edits) change
            programRepo.observeProgramsFull().collect { reload() }
        }
        viewModelScope.launch {
            sessionRepo.observeCompletedSessionList().collect { reload() }
        }
    }

    fun reload() {
        reloadJob?.cancel()
        reloadJob = viewModelScope.launch {
            val todayNow = LocalDate.now()
            _today.value = todayNow
            val date = _selectedDate.value
            val (start, end) = if (_isMonthView.value) {
                val ym = _visibleMonth.value
                val first = ym.minusMonths(1).atDay(1).with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
                val last = ym.plusMonths(1).atEndOfMonth().with(TemporalAdjusters.nextOrSame(DayOfWeek.SUNDAY))
                first to last
            } else {
                val startW = date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
                startW.minusWeeks(2) to startW.plusWeeks(2).plusDays(6)
            }
            _indicators.value = scheduleRepo.getIndicatorsForRange(start, end, todayNow)
            _dayWorkouts.value = scheduleRepo.getWorkoutsForDate(date, todayNow)
        }
    }

    fun selectDate(date: LocalDate) {
        _selectedDate.value = date
        _visibleMonth.value = YearMonth.from(date)
        reload()
    }

    fun selectWeek(weekStart: LocalDate) {
        val current = _selectedDate.value
        val currentWeekStart = current.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        if (weekStart == currentWeekStart) return
        val newDate = weekStart.plusDays((current.dayOfWeek.value - 1).toLong())
        _selectedDate.value = newDate
        _visibleMonth.value = YearMonth.from(newDate)
        reload()
    }

    fun selectMonth(month: YearMonth) {
        if (month == _visibleMonth.value) return
        _visibleMonth.value = month
        reload()
    }

    fun toggleMonthView() {
        _isMonthView.value = !_isMonthView.value
        _visibleMonth.value = YearMonth.from(_selectedDate.value)
        reload()
    }

    fun goToday() {
        val todayNow = LocalDate.now()
        _today.value = todayNow
        _selectedDate.value = todayNow
        _visibleMonth.value = YearMonth.from(todayNow)
        reload()
    }

    fun reschedule(scheduledWorkoutId: Long, targetDate: LocalDate) {
        viewModelScope.launch {
            scheduleRepo.reschedule(scheduledWorkoutId, targetDate)
            reload()
            runCatching { notificationService.syncScheduledReminders() }
        }
    }

    fun cancelScheduled(scheduledWorkoutId: Long) {
        viewModelScope.launch {
            scheduleRepo.cancelScheduled(scheduledWorkoutId)
            reload()
            runCatching { notificationService.syncScheduledReminders() }
        }
    }

    fun requestStart(action: PendingStartAction, onStarted: (Long) -> Unit) {
        viewModelScope.launch {
            val active = sessionRepo.getActiveSession()
            if (active != null) {
                _conflict.value = action to (active.id to active.title)
            } else {
                val id = performStart(action)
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
            val id = performStart(c.first)
            onStarted(id)
        }
    }

    fun dismissConflict() {
        _conflict.value = null
    }

    private suspend fun performStart(action: PendingStartAction): Long = when (action) {
        PendingStartAction.FreeWorkout -> sessionRepo.startEmptySession()
        is PendingStartAction.FromProgram -> sessionRepo.startFromProgramWorkout(
            programWorkoutId = action.programWorkoutId,
            scheduledWorkoutId = action.scheduledWorkoutId,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScheduleScreen(
    contentBottomPadding: Dp,
    onOpenActiveWorkout: (Long) -> Unit,
    onOpenSessionDetail: (Long) -> Unit,
    viewModel: ScheduleViewModel = hiltViewModel(),
) {
    val selectedDate by viewModel.selectedDate.collectAsStateWithLifecycle()
    val today by viewModel.today.collectAsStateWithLifecycle()
    val isMonthView by viewModel.isMonthView.collectAsStateWithLifecycle()
    val visibleMonth by viewModel.visibleMonth.collectAsStateWithLifecycle()
    val indicators by viewModel.indicators.collectAsStateWithLifecycle()
    val dayWorkouts by viewModel.dayWorkouts.collectAsStateWithLifecycle()
    val programs by viewModel.programs.collectAsStateWithLifecycle()
    val conflict by viewModel.conflict.collectAsStateWithLifecycle()

    val scope = rememberCoroutineScope()
    val anchorWeekStart = remember {
        LocalDate.now().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    }
    val anchorMonth = remember { YearMonth.now() }

    fun weekPageFor(date: LocalDate): Int {
        val targetStart = date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val delta = ChronoUnit.WEEKS.between(anchorWeekStart, targetStart).toInt()
        return (CALENDAR_INITIAL_PAGE + delta).coerceIn(0, CALENDAR_PAGER_COUNT - 1)
    }

    fun monthPageFor(ym: YearMonth): Int {
        val delta = ChronoUnit.MONTHS.between(anchorMonth, ym).toInt()
        return (CALENDAR_INITIAL_PAGE + delta).coerceIn(0, CALENDAR_PAGER_COUNT - 1)
    }

    val weekPagerState = rememberPagerState(
        initialPage = weekPageFor(selectedDate),
        pageCount = { CALENDAR_PAGER_COUNT },
    )
    val monthPagerState = rememberPagerState(
        initialPage = monthPageFor(visibleMonth),
        pageCount = { CALENDAR_PAGER_COUNT },
    )

    var showStartSheet by remember { mutableStateOf(false) }
    var reschedulingId by remember { mutableStateOf<Long?>(null) }
    var cancellingId by remember { mutableStateOf<Long?>(null) }

    LaunchedEffect(Unit) { viewModel.reload() }

    LaunchedEffect(weekPagerState, isMonthView) {
        if (!isMonthView) {
            snapshotFlow { weekPagerState.settledPage }
                .distinctUntilChanged()
                .collect { page ->
                    val weekStart = anchorWeekStart.plusWeeks((page - CALENDAR_INITIAL_PAGE).toLong())
                    viewModel.selectWeek(weekStart)
                }
        }
    }

    LaunchedEffect(monthPagerState, isMonthView) {
        if (isMonthView) {
            snapshotFlow { monthPagerState.settledPage }
                .distinctUntilChanged()
                .collect { page ->
                    val ym = anchorMonth.plusMonths((page - CALENDAR_INITIAL_PAGE).toLong())
                    viewModel.selectMonth(ym)
                }
        }
    }

    val headerMonthDate by remember(isMonthView, anchorMonth, anchorWeekStart) {
        derivedStateOf {
            if (isMonthView) {
                anchorMonth.plusMonths((monthPagerState.currentPage - CALENDAR_INITIAL_PAGE).toLong()).atDay(1)
            } else {
                val weekStart = anchorWeekStart.plusWeeks((weekPagerState.currentPage - CALENDAR_INITIAL_PAGE).toLong())
                if (selectedDate.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)) == weekStart) {
                    selectedDate
                } else {
                    weekStart.plusDays(3)
                }
            }
        }
    }

    val weekNumber = remember(selectedDate) {
        selectedDate.get(WeekFields.ISO.weekOfWeekBasedYear())
    }

    Scaffold(
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showStartSheet = true },
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.padding(bottom = contentBottomPadding),
            ) {
                Icon(painterResource(R.drawable.ic_add), contentDescription = stringResource(R.string.wk_sched_start_workout))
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
                bottom = contentBottomPadding + 96.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                MyonicTopHeader(
                    title = DateTimeUtils.formatMonthYear(headerMonthDate),
                    subtitle = stringResource(
                        R.string.wk_sched_week_subtitle,
                        weekNumber,
                        DateTimeUtils.formatFullDateWeekday(selectedDate),
                    ),
                    trailing = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            TextButton(onClick = {
                                val todayNow = LocalDate.now()
                                viewModel.goToday()
                                scope.launch {
                                    if (isMonthView) {
                                        monthPagerState.animateScrollToPage(monthPageFor(YearMonth.from(todayNow)))
                                    } else {
                                        weekPagerState.animateScrollToPage(weekPageFor(todayNow))
                                    }
                                }
                            }) { Text(stringResource(R.string.wk_sched_today)) }
                            IconButton(onClick = {
                                if (!isMonthView) {
                                    monthPagerState.requestScrollToPage(monthPageFor(YearMonth.from(selectedDate)))
                                } else {
                                    weekPagerState.requestScrollToPage(weekPageFor(selectedDate))
                                }
                                viewModel.toggleMonthView()
                            }) {
                                Icon(
                                    painter = painterResource(
                                        if (isMonthView) R.drawable.ic_expand_more else R.drawable.ic_calendar_today
                                    ),
                                    contentDescription = stringResource(
                                        if (isMonthView) R.string.wk_sched_show_week else R.string.wk_sched_show_month
                                    ),
                                )
                            }
                        }
                    },
                )
            }

            item {
                MyonicCard(contentPadding = PaddingValues(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(
                            onClick = {
                                scope.launch {
                                    val pager = if (isMonthView) monthPagerState else weekPagerState
                                    pager.animateScrollToPage((pager.currentPage - 1).coerceAtLeast(0))
                                }
                            },
                            modifier = Modifier.size(40.dp),
                        ) {
                            Icon(painterResource(R.drawable.ic_chevron_left), contentDescription = stringResource(R.string.action_back))
                        }
                        Row(modifier = Modifier.weight(1f), horizontalArrangement = Arrangement.SpaceAround) {
                            DayOfWeek.entries.forEach { d ->
                                Text(
                                    text = DateTimeUtils.dayOfWeekShort(d),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }
                        IconButton(
                            onClick = {
                                scope.launch {
                                    val pager = if (isMonthView) monthPagerState else weekPagerState
                                    pager.animateScrollToPage((pager.currentPage + 1).coerceAtMost(CALENDAR_PAGER_COUNT - 1))
                                }
                            },
                            modifier = Modifier.size(40.dp),
                        ) {
                            Icon(painterResource(R.drawable.ic_chevron_right), contentDescription = stringResource(R.string.wk_sched_next))
                        }
                    }

                    Spacer(Modifier.height(6.dp))

                    AnimatedContent(
                        targetState = isMonthView,
                        transitionSpec = { fadeIn() togetherWith fadeOut() },
                        label = "calendarMode",
                    ) { monthMode ->
                        if (!monthMode) {
                            HorizontalPager(
                                state = weekPagerState,
                                beyondViewportPageCount = 1,
                                modifier = Modifier.fillMaxWidth(),
                            ) { page ->
                                val pageWeekStart = remember(page, anchorWeekStart) {
                                    anchorWeekStart.plusWeeks((page - CALENDAR_INITIAL_PAGE).toLong())
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceEvenly,
                                ) {
                                    (0..6).forEach { offset ->
                                        val d = pageWeekStart.plusDays(offset.toLong())
                                        CalendarCell(
                                            date = d,
                                            isSelected = d == selectedDate,
                                            isToday = d == today,
                                            isCurrentMonth = true,
                                            indicators = indicators[d],
                                            onClick = { viewModel.selectDate(d) },
                                            modifier = Modifier.weight(1f),
                                        )
                                    }
                                }
                            }
                        } else {
                            HorizontalPager(
                                state = monthPagerState,
                                beyondViewportPageCount = 1,
                                verticalAlignment = Alignment.Top,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .animateContentSize(),
                            ) { page ->
                                val pageMonth = remember(page, anchorMonth) {
                                    anchorMonth.plusMonths((page - CALENDAR_INITIAL_PAGE).toLong())
                                }
                                val days = remember(pageMonth) {
                                    val first = pageMonth.atDay(1).with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
                                    val last = pageMonth.atEndOfMonth().with(TemporalAdjusters.nextOrSame(DayOfWeek.SUNDAY))
                                    buildList {
                                        var cur = first
                                        while (!cur.isAfter(last)) {
                                            add(cur)
                                            cur = cur.plusDays(1)
                                        }
                                    }
                                }
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    days.chunked(7).forEach { week ->
                                        Row(modifier = Modifier.fillMaxWidth()) {
                                            week.forEach { d ->
                                                CalendarCell(
                                                    date = d,
                                                    isSelected = d == selectedDate,
                                                    isToday = d == today,
                                                    isCurrentMonth = YearMonth.from(d) == pageMonth,
                                                    indicators = indicators[d],
                                                    onClick = {
                                                        val targetYm = YearMonth.from(d)
                                                        viewModel.selectDate(d)
                                                        if (targetYm != pageMonth) {
                                                            scope.launch {
                                                                monthPagerState.animateScrollToPage(monthPageFor(targetYm))
                                                            }
                                                        }
                                                    },
                                                    modifier = Modifier.weight(1f),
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

            if (dayWorkouts.isEmpty()) {
                item {
                    EmptyStateCard(
                        iconRes = R.drawable.ic_dumbbell,
                        title = stringResource(R.string.wk_sched_empty_title),
                        subtitle = stringResource(R.string.wk_sched_empty_subtitle),
                        actionLabel = stringResource(R.string.wk_sched_start_workout),
                        onAction = { showStartSheet = true },
                    )
                }
            } else {
                items(dayWorkouts, key = { it.key }) { item ->
                    CalendarWorkoutCard(
                        item = item,
                        onOpenDetail = { item.sessionId?.let(onOpenSessionDetail) },
                        onStart = {
                            item.programWorkoutId?.let { pwId ->
                                viewModel.requestStart(
                                    PendingStartAction.FromProgram(pwId, item.scheduledWorkoutId),
                                    onOpenActiveWorkout,
                                )
                            }
                        },
                        onReschedule = { reschedulingId = item.scheduledWorkoutId },
                        onCancel = { cancellingId = item.scheduledWorkoutId },
                    )
                }
            }
        }
    }

    if (showStartSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showStartSheet = false },
            sheetState = sheetState,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(stringResource(R.string.wk_sched_start_workout), style = MaterialTheme.typography.titleLarge)
                Button(
                    onClick = {
                        showStartSheet = false
                        viewModel.requestStart(PendingStartAction.FreeWorkout, onOpenActiveWorkout)
                    },
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                ) {
                    Icon(painterResource(R.drawable.ic_bolt), contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.wk_sched_free_workout), fontWeight = FontWeight.SemiBold)
                }
                val workoutOptions = programs.flatMap { p -> p.workouts.map { p.program.name to it.workout } }
                if (workoutOptions.isNotEmpty()) {
                    Text(
                        stringResource(R.string.wk_sched_from_programs),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                    workoutOptions.forEach { (progName, w) ->
                        MyonicCard(
                            containerColor = MaterialTheme.colorScheme.surfaceContainer,
                            contentPadding = PaddingValues(14.dp),
                            onClick = {
                                showStartSheet = false
                                viewModel.requestStart(
                                    PendingStartAction.FromProgram(w.id, null),
                                    onOpenActiveWorkout,
                                )
                            },
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(w.name, style = MaterialTheme.typography.titleSmall)
                                    Text(progName, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Icon(painterResource(R.drawable.ic_play), contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                }
            }
        }
    }

    reschedulingId?.let { swId ->
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = selectedDate.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
        )
        DatePickerDialog(
            onDismissRequest = { reschedulingId = null },
            confirmButton = {
                TextButton(onClick = {
                    datePickerState.selectedDateMillis?.let { millis ->
                        val target = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()
                        viewModel.reschedule(swId, target)
                    }
                    reschedulingId = null
                }) { Text(stringResource(R.string.wk_sched_reschedule)) }
            },
            dismissButton = { TextButton(onClick = { reschedulingId = null }) { Text(stringResource(R.string.action_cancel)) } },
        ) {
            DatePicker(state = datePickerState)
        }
    }

    cancellingId?.let { swId ->
        ConfirmActionDialog(
            title = stringResource(R.string.wk_sched_cancel_title),
            message = stringResource(R.string.wk_sched_cancel_msg),
            confirmLabel = stringResource(R.string.wk_sched_cancel_confirm),
            isDestructive = true,
            onConfirm = { cancellingId = null; viewModel.cancelScheduled(swId) },
            onDismiss = { cancellingId = null },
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

@Composable
private fun CalendarCell(
    date: LocalDate,
    isSelected: Boolean,
    isToday: Boolean,
    isCurrentMonth: Boolean,
    indicators: CalendarDayIndicators?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val semantic = MyonicTheme.semantic
    val haptics = LocalHapticFeedback.current
    val bg = when {
        isSelected -> MaterialTheme.colorScheme.primary
        isToday -> MaterialTheme.colorScheme.primaryContainer
        else -> Color.Transparent
    }
    val fg = when {
        isSelected -> MaterialTheme.colorScheme.onPrimary
        isToday -> MaterialTheme.colorScheme.primary
        isCurrentMonth -> MaterialTheme.colorScheme.onSurface
        else -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
    }

    Column(
        modifier = modifier
            .aspectRatio(0.95f)
            .padding(2.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(bg)
            .clickable {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = date.dayOfMonth.toString(),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = if (isSelected || isToday) FontWeight.Bold else FontWeight.Medium,
            color = fg,
        )
        Spacer(Modifier.height(4.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.CenterVertically) {
            if (indicators?.hasCompleted == true) {
                Box(Modifier.size(5.dp).clip(CircleShape).background(if (isSelected) MaterialTheme.colorScheme.onPrimary else semantic.success))
            }
            if (indicators?.hasPlanned == true) {
                Box(Modifier.size(5.dp).clip(CircleShape).background(if (isSelected) MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.8f) else semantic.planned))
            }
            if (indicators?.hasMissed == true) {
                Box(Modifier.size(5.dp).clip(CircleShape).background(if (isSelected) MaterialTheme.colorScheme.onPrimary else semantic.missed))
            }
            if (indicators == null) {
                Spacer(Modifier.size(5.dp))
            }
        }
    }
}

@Composable
private fun CalendarWorkoutCard(
    item: CalendarWorkoutItem,
    onOpenDetail: () -> Unit,
    onStart: () -> Unit,
    onReschedule: () -> Unit,
    onCancel: () -> Unit,
) {
    val context = LocalContext.current
    val semantic = MyonicTheme.semantic
    val (badgeLabel, badgeBg, badgeFg) = when (item.status) {
        CalendarWorkoutStatus.COMPLETED -> Triple(stringResource(R.string.wk_status_completed), semantic.successContainer, semantic.success)
        CalendarWorkoutStatus.PLANNED -> Triple(stringResource(R.string.wk_status_planned), semantic.plannedContainer, semantic.planned)
        CalendarWorkoutStatus.MISSED -> Triple(stringResource(R.string.wk_status_missed), semantic.missedContainer, semantic.missed)
    }
    val displaySubtitle = remember(item.subtitle, context) {
        if (item.subtitle.startsWith("Программа • ")) {
            context.getString(R.string.wk_program_fallback) + item.subtitle.removePrefix("Программа")
        } else {
            item.subtitle
        }
    }

    MyonicCard {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                StatusBadge(badgeLabel, badgeBg, badgeFg)
                if (item.status == CalendarWorkoutStatus.COMPLETED && item.totalVolumeKg > 0) {
                    Text(
                        text = "${RussianPlural.sets(item.totalSets)} • ${Formatters.volume(item.totalVolumeKg)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(item.title, style = MaterialTheme.typography.titleLarge)
                Text(
                    displaySubtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            if (item.previewLines.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    item.previewLines.forEach { line ->
                        Text(
                            text = "• ${localizeSchedulePreviewLine(context, line)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            if (item.status == CalendarWorkoutStatus.COMPLETED) {
                FilledTonalButton(
                    onClick = onOpenDetail,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(stringResource(R.string.wk_sched_view_details)) }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Button(
                        onClick = onStart,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f),
                    ) { Text(stringResource(R.string.action_start)) }
                    OutlinedButton(
                        onClick = onReschedule,
                        shape = RoundedCornerShape(14.dp),
                    ) { Text(stringResource(R.string.wk_sched_reschedule)) }
                    IconButton(onClick = onCancel) {
                        Icon(
                            painterResource(R.drawable.ic_close),
                            contentDescription = stringResource(R.string.wk_sched_cancel_btn),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

private fun localizeSchedulePreviewLine(context: Context, line: String): String {
    val bulletIdx = line.indexOf(" • ")
    if (bulletIdx > 0) {
        val head = line.substring(0, bulletIdx)
        if (head == "Упражнение") {
            return context.getString(R.string.wk_exercise_fallback) + line.substring(bulletIdx)
        }
        if (ExerciseLocalization.resIdOrNull(head) != null) {
            return ExerciseLocalization.displayName(context, head) + line.substring(bulletIdx)
        }
    }
    val parenIdx = line.indexOf(" (")
    if (parenIdx > 0) {
        val head = line.substring(0, parenIdx)
        if (head == "Упражнение") {
            return context.getString(R.string.wk_exercise_fallback) + line.substring(parenIdx)
        }
        if (ExerciseLocalization.resIdOrNull(head) != null) {
            return ExerciseLocalization.displayName(context, head) + line.substring(parenIdx)
        }
    }
    return line
}
