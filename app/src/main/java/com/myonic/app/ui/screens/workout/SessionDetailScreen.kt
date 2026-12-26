package com.myonic.app.ui.screens.workout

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.myonic.app.R
import com.myonic.app.core.format.Formatters
import com.myonic.app.core.i18n.ExerciseLocalization
import com.myonic.app.core.share.WorkoutShareHelper
import com.myonic.app.core.time.DateTimeUtils
import com.myonic.app.data.backup.ProgramShareManager
import com.myonic.app.data.repository.WorkoutSessionRepository
import com.myonic.app.domain.analysis.PlanFactAnalyzer
import com.myonic.app.domain.model.ComplianceTone
import com.myonic.app.domain.model.WorkoutSessionFull
import com.myonic.app.ui.components.MyonicCard
import com.myonic.app.ui.components.MyonicTopHeader
import com.myonic.app.ui.components.SectionKicker
import com.myonic.app.ui.components.StatTile
import com.myonic.app.ui.components.StatusBadge
import com.myonic.app.ui.screens.programs.ProgramQrShareDialog
import com.myonic.app.ui.theme.MyonicTheme
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SessionDetailViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    sessionRepo: WorkoutSessionRepository,
    private val programShareManager: ProgramShareManager,
) : ViewModel() {
    val sessionId: Long = savedStateHandle.get<Long>("sessionId") ?: 0L
    val session: StateFlow<WorkoutSessionFull?> = sessionRepo.observeSessionFull(sessionId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    suspend fun exportQr(session: WorkoutSessionFull): Result<ProgramShareManager.QrExportResult> =
        runCatching { programShareManager.exportSessionQrPayload(session) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SessionDetailScreen(
    onBack: () -> Unit,
    onOpenExercise: (Long) -> Unit,
    viewModel: SessionDetailViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val session by viewModel.session.collectAsStateWithLifecycle()
    val report = remember(session) { session?.let { PlanFactAnalyzer.analyze(it) } }
    val semantic = MyonicTheme.semantic
    var showShareSheet by remember { mutableStateOf(false) }
    var qrResult by remember { mutableStateOf<ProgramShareManager.QrExportResult?>(null) }

    val freeContainer = MaterialTheme.colorScheme.surfaceContainerHigh
    val freeContent = MaterialTheme.colorScheme.onSurfaceVariant

    fun toneColors(tone: ComplianceTone): Pair<Color, Color> = when (tone) {
        ComplianceTone.EXCELLENT -> semantic.successContainer to semantic.success
        ComplianceTone.GOOD -> semantic.plannedContainer to semantic.planned
        ComplianceTone.PARTIAL -> semantic.warningContainer to semantic.warning
        ComplianceTone.LOW -> semantic.missedContainer to semantic.missed
        ComplianceTone.FREE -> freeContainer to freeContent
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        containerColor = MaterialTheme.colorScheme.background,
    ) { innerPadding ->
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
                    title = stringResource(R.string.wk_summary_title),
                    subtitle = session?.title,
                    onBack = onBack,
                    trailing = {
                        if (session != null && report != null) {
                            IconButton(onClick = { showShareSheet = true }) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_share),
                                    contentDescription = stringResource(R.string.wk_share_workout),
                                )
                            }
                        }
                    },
                )
            }

            session?.let { s ->
                val finished = s.finishedAtEpochMillis ?: System.currentTimeMillis()
                val durationMin = ((finished - s.startedAtEpochMillis) / 60_000L).coerceAtLeast(0L)
                item {
                    MyonicCard {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(s.title, style = MaterialTheme.typography.headlineSmall)
                            Text(
                                text = "${DateTimeUtils.formatFullDateWeekday(DateTimeUtils.instantToLocalDate(s.startedAtEpochMillis))} • ${DateTimeUtils.instantToTimeText(s.startedAtEpochMillis)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                StatusBadge(
                                    text = Formatters.durationHuman(durationMin),
                                    containerColor = semantic.successContainer,
                                    contentColor = semantic.success,
                                    iconRes = R.drawable.ic_timer,
                                )
                                if (report != null) {
                                    val (bg, fg) = toneColors(report.tone)
                                    StatusBadge(
                                        text = if (report.hasPlan) {
                                            stringResource(R.string.wk_summary_plan_pct, report.overallPercent)
                                        } else {
                                            localizedPlanFactStatus(report.statusText)
                                        },
                                        containerColor = bg,
                                        contentColor = fg,
                                    )
                                }
                            }
                            if (s.comment.isNotBlank()) {
                                Text(
                                    text = s.comment,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }

            report?.let { r ->
                item {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        StatTile(
                            label = stringResource(R.string.wk_stat_volume),
                            value = Formatters.volume(r.totalActualVolumeKg),
                            modifier = Modifier.weight(1f),
                        )
                        StatTile(
                            label = stringResource(R.string.wk_stat_sets),
                            value = if (r.hasPlan) "${r.totalActualSets}/${r.totalPlannedSets}" else "${r.totalActualSets}",
                            modifier = Modifier.weight(1f),
                        )
                        StatTile(
                            label = stringResource(R.string.wk_reps_label),
                            value = "${r.totalActualReps}",
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                if (r.hasPlan) {
                    val (_, fg) = toneColors(r.tone)
                    item {
                        MyonicCard {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(localizedPlanFactStatus(r.statusText), style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        "${r.overallPercent}%",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = fg,
                                    )
                                }
                                LinearProgressIndicator(
                                    progress = { (r.overallPercent / 100f).coerceIn(0f, 1f) },
                                    modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)),
                                    color = fg,
                                    trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                                )
                            }
                        }
                    }
                }

                item { SectionKicker(stringResource(R.string.wk_summary_exercises, r.exercises.size)) }

                items(r.exercises, key = { it.workoutExerciseId }) { ex ->
                    val (bg, fg) = toneColors(ex.tone)
                    MyonicCard(onClick = { onOpenExercise(ex.exerciseId) }) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = ExerciseLocalization.displayName(context, ex.exerciseName),
                                    style = MaterialTheme.typography.titleMedium,
                                    modifier = Modifier.weight(1f),
                                )
                                StatusBadge(
                                    text = if (ex.hasPlan) "${ex.compliancePercent}%" else localizedPlanFactStatus(ex.statusText),
                                    containerColor = bg,
                                    contentColor = fg,
                                )
                            }
                            if (ex.hasPlan) {
                                val plannedSetsVal = ex.plannedSets ?: 0
                                val plannedRepsVal = ex.plannedRepsTotal ?: 0
                                val plannedW = ex.plannedWeight
                                Text(
                                    text = if (plannedW != null) {
                                        stringResource(
                                            R.string.wk_summary_ex_plan_weight,
                                            ex.actualSets,
                                            plannedSetsVal,
                                            ex.actualRepsTotal,
                                            plannedRepsVal,
                                            Formatters.weight(plannedW),
                                        )
                                    } else {
                                        stringResource(
                                            R.string.wk_summary_ex_plan,
                                            ex.actualSets,
                                            plannedSetsVal,
                                            ex.actualRepsTotal,
                                            plannedRepsVal,
                                        )
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            if (ex.sets.isNotEmpty()) {
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = ex.sets.joinToString("   •   ") { s ->
                                        "${Formatters.numberCompact(s.weight)}×${s.reps}" +
                                            (if (s.isPr) " ★" else "")
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showShareSheet && session != null && report != null) {
        val s = session!!
        val r = report
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showShareSheet = false },
            sheetState = sheetState,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(stringResource(R.string.wk_share_workout), style = MaterialTheme.typography.titleLarge)
                Text(
                    text = stringResource(R.string.wk_share_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Button(
                    onClick = {
                        showShareSheet = false
                        scope.launch {
                            runCatching { WorkoutShareHelper.shareImage(context, s, r) }
                                .onFailure {
                                    snackbarHostState.showSnackbar(context.getString(R.string.wk_share_err_image))
                                }
                        }
                    },
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                ) {
                    Icon(painterResource(R.drawable.ic_share), contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.wk_share_png), fontWeight = FontWeight.SemiBold)
                }
                FilledTonalButton(
                    onClick = {
                        showShareSheet = false
                        runCatching { WorkoutShareHelper.shareText(context, s, r) }
                            .onFailure {
                                scope.launch { snackbarHostState.showSnackbar(context.getString(R.string.wk_share_err_menu)) }
                            }
                    },
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                ) {
                    Text(stringResource(R.string.wk_share_text), fontWeight = FontWeight.SemiBold)
                }
                FilledTonalButton(
                    onClick = {
                        showShareSheet = false
                        scope.launch {
                            viewModel.exportQr(s)
                                .onSuccess { qrResult = it }
                                .onFailure {
                                    snackbarHostState.showSnackbar(context.getString(R.string.feat_programs_share_error))
                                }
                        }
                    },
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                ) {
                    Icon(painterResource(R.drawable.ic_qr_code), contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.feat_qr_share_btn), fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }

    qrResult?.let { res ->
        ProgramQrShareDialog(
            result = res,
            onDismiss = { qrResult = null },
        )
    }
}

@Composable
private fun localizedPlanFactStatus(statusText: String): String = when (statusText) {
    "Вне плана" -> stringResource(R.string.wk_pf_off_plan)
    "Не выполнено" -> stringResource(R.string.wk_pf_not_done)
    "Пропущено" -> stringResource(R.string.wk_pf_skipped)
    "Выполнено" -> stringResource(R.string.wk_status_completed)
    "Почти по плану" -> stringResource(R.string.wk_pf_almost)
    "Частично" -> stringResource(R.string.wk_pf_partial)
    "Ниже плана" -> stringResource(R.string.wk_pf_below)
    "Свободная тренировка" -> stringResource(R.string.wk_sched_free_workout)
    "План выполнен полностью" -> stringResource(R.string.wk_pf_full)
    "Отличное выполнение" -> stringResource(R.string.wk_pf_great)
    "Выполнено частично" -> stringResource(R.string.wk_pf_partial_done)
    "Существенно ниже плана" -> stringResource(R.string.wk_pf_well_below)
    else -> statusText
}
