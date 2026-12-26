package com.myonic.app.ui.screens.profile

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.myonic.app.BuildConfig
import com.myonic.app.R
import com.myonic.app.core.format.Formatters
import com.myonic.app.core.i18n.AppLanguage
import com.myonic.app.core.i18n.AppStrings
import com.myonic.app.core.notification.MyonicNotificationService
import com.myonic.app.core.time.DateTimeUtils
import com.myonic.app.core.update.AppUpdateInfo
import com.myonic.app.core.update.AppUpdateManager
import com.myonic.app.core.update.UpdateCheckResult
import com.myonic.app.data.backup.BackupFileInfo
import com.myonic.app.data.backup.DataBackupManager
import com.myonic.app.data.preferences.AppPreferences
import com.myonic.app.data.preferences.ThemeMode
import com.myonic.app.data.preferences.UserSettings
import com.myonic.app.ui.components.ConfirmActionDialog
import com.myonic.app.ui.components.LabeledStepSlider
import com.myonic.app.ui.components.MyonicCard
import com.myonic.app.ui.components.MyonicTopHeader
import com.myonic.app.ui.components.SectionKicker
import com.myonic.app.ui.components.StatusBadge
import com.myonic.app.ui.components.UpdateAvailableDialog
import com.myonic.app.ui.state.ActiveWorkoutController
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val preferences: AppPreferences,
    private val notificationService: MyonicNotificationService,
    private val backupManager: DataBackupManager,
    private val activeWorkoutController: ActiveWorkoutController,
    val appUpdateManager: AppUpdateManager,
    private val appStrings: AppStrings,
) : ViewModel() {
    val settings: StateFlow<UserSettings> = preferences.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UserSettings())

    private val _busyMessage = MutableStateFlow<String?>(null)
    val busyMessage: StateFlow<String?> = _busyMessage.asStateFlow()

    private val _dbSizeBytes = MutableStateFlow(0L)
    val dbSizeBytes: StateFlow<Long> = _dbSizeBytes.asStateFlow()

    private val _backups = MutableStateFlow<List<BackupFileInfo>>(emptyList())
    val backups: StateFlow<List<BackupFileInfo>> = _backups.asStateFlow()

    private val _availableUpdate = MutableStateFlow<AppUpdateInfo?>(null)
    val availableUpdate: StateFlow<AppUpdateInfo?> = _availableUpdate.asStateFlow()

    private val _checkingUpdates = MutableStateFlow(false)
    val checkingUpdates: StateFlow<Boolean> = _checkingUpdates.asStateFlow()

    private val _messages = Channel<String>(Channel.BUFFERED)
    val messages = _messages.receiveAsFlow()

    init {
        refreshBackups()
    }

    fun refreshBackups() {
        viewModelScope.launch {
            _dbSizeBytes.value = backupManager.getDatabaseSizeBytes()
            _backups.value = backupManager.listLocalBackups()
        }
    }

    fun setThemeMode(mode: ThemeMode) { viewModelScope.launch { preferences.setThemeMode(mode) } }
    fun setAppLanguage(language: AppLanguage, onChanged: () -> Unit = {}) {
        viewModelScope.launch {
            preferences.setAppLanguage(language)
            onChanged()
        }
    }
    fun setDynamicColors(v: Boolean) { viewModelScope.launch { preferences.setDynamicColors(v) } }
    fun setAmoledDark(v: Boolean) { viewModelScope.launch { preferences.setAmoledDark(v) } }
    fun setShowPrBadges(v: Boolean) { viewModelScope.launch { preferences.setShowPrBadges(v) } }
    fun setRestTimerEnabled(v: Boolean) {
        viewModelScope.launch {
            preferences.setRestTimerEnabled(v)
            if (!v) activeWorkoutController.skipRestTimer()
        }
    }
    fun setWeightStep(step: Double) { viewModelScope.launch { preferences.setWeightStepKg(step) } }
    fun setDefaultRest(sec: Int) { viewModelScope.launch { preferences.setDefaultRestSeconds(sec) } }
    fun setAutoCheckUpdates(enabled: Boolean) { viewModelScope.launch { preferences.setAutoCheckUpdates(enabled) } }

    fun checkForUpdatesManually() {
        if (_checkingUpdates.value) return
        viewModelScope.launch {
            _checkingUpdates.value = true
            when (val res = appUpdateManager.checkForUpdate(force = true)) {
                is UpdateCheckResult.UpdateAvailable -> _availableUpdate.value = res.info
                UpdateCheckResult.UpToDate, UpdateCheckResult.Skipped ->
                    _messages.trySend(appStrings.get(R.string.feat_update_up_to_date))
                is UpdateCheckResult.Error -> _messages.trySend(res.message)
            }
            _checkingUpdates.value = false
        }
    }

    fun dismissUpdateDialog() {
        _availableUpdate.value = null
    }

    fun setUpcomingReminder(enabled: Boolean, minutes: Int? = null) {
        viewModelScope.launch {
            preferences.setUpcomingReminder(enabled, minutes)
            runCatching { notificationService.syncScheduledReminders() }
        }
    }

    fun setMissedReminder(enabled: Boolean, minutes: Int? = null) {
        viewModelScope.launch {
            preferences.setMissedReminder(enabled, minutes)
            runCatching { notificationService.syncScheduledReminders() }
        }
    }

    fun setWeightReminder(enabled: Boolean, minutes: Int? = null) {
        viewModelScope.launch {
            preferences.setWeightReminder(enabled, minutes)
            runCatching { notificationService.syncScheduledReminders() }
        }
    }

    fun canScheduleExactAlarms(): Boolean = notificationService.canScheduleExactAlarms()
    fun openExactAlarmSettings(activityContext: Context) = notificationService.openExactAlarmSettings(activityContext)

    fun createJsonBackup() = runBusy(appStrings.get(R.string.feat_settings_busy_json)) {
        val file = backupManager.createJsonBackupFile()
        refreshBackups()
        _messages.trySend(appStrings.get(R.string.feat_settings_msg_saved, file.name))
    }

    fun createSqliteSnapshot() = runBusy(appStrings.get(R.string.feat_settings_busy_sqlite)) {
        val file = backupManager.createSqliteSnapshot()
        refreshBackups()
        _messages.trySend(appStrings.get(R.string.feat_settings_msg_snapshot, file.name))
    }

    fun exportJsonToUri(uri: Uri) = runBusy(appStrings.get(R.string.feat_settings_busy_export)) {
        val count = backupManager.exportJsonToUri(uri)
        _messages.trySend(appStrings.get(R.string.feat_settings_msg_exported, count))
    }

    fun importJsonFromUri(uri: Uri) = runBusy(appStrings.get(R.string.feat_settings_busy_import)) {
        val count = backupManager.importJsonFromUri(uri)
        refreshBackups()
        runCatching { notificationService.syncScheduledReminders() }
        _messages.trySend(appStrings.get(R.string.feat_settings_msg_restored, count))
    }

    fun restoreBackupFile(file: File, onRestartApp: () -> Unit) = runBusy(appStrings.get(R.string.feat_settings_busy_restore)) {
        if (file.extension == "db3") {
            backupManager.restoreSqliteSnapshot(file)
            _messages.trySend(appStrings.get(R.string.feat_settings_msg_sqlite_restored))
            kotlinx.coroutines.delay(350L)
            onRestartApp()
        } else {
            val count = backupManager.importJsonFile(file)
            refreshBackups()
            runCatching { notificationService.syncScheduledReminders() }
            _messages.trySend(appStrings.get(R.string.feat_settings_msg_restored, count))
        }
    }

    fun deleteBackup(file: File) = viewModelScope.launch {
        backupManager.deleteBackupFile(file)
        refreshBackups()
    }

    fun wipeAllData() = runBusy(appStrings.get(R.string.feat_settings_busy_wipe)) {
        backupManager.clearAllUserData(keepDefaultExercises = true)
        notificationService.cancelScheduledReminders()
        refreshBackups()
        _messages.trySend(appStrings.get(R.string.feat_settings_msg_wiped))
    }

    private fun runBusy(label: String, block: suspend () -> Unit) {
        viewModelScope.launch {
            _busyMessage.value = label
            runCatching { block() }
                .onFailure { _messages.trySend(it.message ?: appStrings.get(R.string.feat_error_generic)) }
            _busyMessage.value = null
        }
    }
}

private enum class TimePickTarget { UPCOMING, MISSED, WEIGHT }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val busyMsg by viewModel.busyMessage.collectAsStateWithLifecycle()
    val dbSize by viewModel.dbSizeBytes.collectAsStateWithLifecycle()
    val backups by viewModel.backups.collectAsStateWithLifecycle()
    val availableUpdate by viewModel.availableUpdate.collectAsStateWithLifecycle()
    val checkingUpdates by viewModel.checkingUpdates.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    var timePickTarget by remember { mutableStateOf<TimePickTarget?>(null) }
    var restoreCandidate by remember { mutableStateOf<BackupFileInfo?>(null) }
    var wipeStep by remember { mutableStateOf(0) }
    var exactAlarmAllowed by remember { mutableStateOf(viewModel.canScheduleExactAlarms()) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        exactAlarmAllowed = viewModel.canScheduleExactAlarms()
    }

    val notifPermHint = stringResource(R.string.feat_settings_notif_perm_hint)
    val shareBackupTitle = stringResource(R.string.feat_settings_share_backup)
    val openLinkError = stringResource(R.string.feat_settings_open_link_error)

    val notifPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (!granted) {
            scope.launch { snackbarHostState.showSnackbar(notifPermHint) }
        }
    }

    val exportJsonLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri -> uri?.let(viewModel::exportJsonToUri) }

    val importJsonLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri -> uri?.let(viewModel::importJsonFromUri) }

    LaunchedEffect(Unit) {
        viewModel.messages.collect { snackbarHostState.showSnackbar(it) }
    }

    fun requestNotifPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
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
            item { MyonicTopHeader(title = stringResource(R.string.feat_settings_title), onBack = onBack) }

            // 1. Appearance
            item { SectionKicker(stringResource(R.string.feat_settings_appearance)) }
            item {
                MyonicCard {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                            ThemeMode.entries.forEachIndexed { idx, mode ->
                                SegmentedButton(
                                    selected = settings.themeMode == mode,
                                    onClick = {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        viewModel.setThemeMode(mode)
                                    },
                                    shape = SegmentedButtonDefaults.itemShape(idx, ThemeMode.entries.size),
                                ) { Text(stringResource(mode.labelRes), maxLines = 1) }
                            }
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = stringResource(R.string.feat_settings_language),
                                style = MaterialTheme.typography.titleSmall,
                            )
                            val languages = listOf(
                                AppLanguage.SYSTEM to R.string.lang_system,
                                AppLanguage.RU to R.string.lang_ru,
                                AppLanguage.EN to R.string.lang_en,
                            )
                            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                                languages.forEachIndexed { idx, (lang, labelRes) ->
                                    SegmentedButton(
                                        selected = settings.appLanguage == lang,
                                        onClick = {
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            if (settings.appLanguage != lang) {
                                                viewModel.setAppLanguage(lang)
                                            }
                                        },
                                        shape = SegmentedButtonDefaults.itemShape(idx, languages.size),
                                    ) { Text(stringResource(labelRes), maxLines = 1) }
                                }
                            }
                        }
                        SettingSwitchRow(
                            title = stringResource(R.string.feat_settings_dynamic_colors),
                            subtitle = stringResource(R.string.feat_settings_dynamic_colors_sub),
                            checked = settings.useDynamicColors,
                            onCheckedChange = viewModel::setDynamicColors,
                        )
                        SettingSwitchRow(
                            title = stringResource(R.string.feat_settings_amoled),
                            subtitle = stringResource(R.string.feat_settings_amoled_sub),
                            checked = settings.useAmoledDark,
                            onCheckedChange = viewModel::setAmoledDark,
                        )
                    }
                }
            }

            // 2. Workout preferences
            item { SectionKicker(stringResource(R.string.feat_settings_workout)) }
            item {
                MyonicCard {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        SettingSwitchRow(
                            title = stringResource(R.string.feat_settings_pr_badges),
                            subtitle = stringResource(R.string.feat_settings_pr_badges_sub),
                            checked = settings.showPrBadges,
                            onCheckedChange = viewModel::setShowPrBadges,
                        )
                        run {
                            var sliderWeightStep by remember(settings.weightStepKg) {
                                mutableStateOf(settings.weightStepKg.toFloat().coerceIn(0.5f, 5.0f))
                            }
                            LabeledStepSlider(
                                label = stringResource(R.string.feat_settings_weight_step),
                                valueText = Formatters.weight(sliderWeightStep.toDouble()),
                                value = sliderWeightStep,
                                valueRange = 0.5f..5.0f,
                                stepSize = 0.5f,
                                minLabel = Formatters.weight(0.5),
                                maxLabel = Formatters.weight(5.0),
                                onValueChange = { sliderWeightStep = it },
                                onValueChangeFinished = {
                                    viewModel.setWeightStep(sliderWeightStep.toDouble())
                                },
                            )
                        }
                        SettingSwitchRow(
                            title = stringResource(R.string.feat_settings_rest_timer),
                            subtitle = stringResource(R.string.feat_settings_rest_timer_sub),
                            checked = settings.restTimerEnabled,
                            onCheckedChange = viewModel::setRestTimerEnabled,
                        )
                        AnimatedVisibility(visible = settings.restTimerEnabled) {
                            var sliderSec by remember(settings.defaultRestSeconds) {
                                mutableStateOf(settings.defaultRestSeconds.toFloat().coerceIn(30f, 600f))
                            }
                            LabeledStepSlider(
                                label = stringResource(R.string.feat_settings_default_rest),
                                valueText = Formatters.restSeconds(sliderSec.toInt()),
                                value = sliderSec,
                                valueRange = 30f..600f,
                                stepSize = 30f,
                                minLabel = Formatters.restSeconds(30),
                                maxLabel = Formatters.restSeconds(600),
                                onValueChange = { sliderSec = it },
                                onValueChangeFinished = {
                                    viewModel.setDefaultRest(sliderSec.toInt())
                                },
                            )
                        }
                    }
                }
            }

            // 3. Notifications
            item { SectionKicker(stringResource(R.string.feat_settings_notifications)) }
            item {
                MyonicCard {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        ReminderRow(
                            title = stringResource(R.string.feat_settings_reminder_upcoming),
                            minutes = settings.upcomingReminderMinutes,
                            checked = settings.enableUpcomingReminders,
                            onToggle = { on ->
                                if (on) requestNotifPermissionIfNeeded()
                                viewModel.setUpcomingReminder(on)
                            },
                            onPickTime = { timePickTarget = TimePickTarget.UPCOMING },
                        )
                        ReminderRow(
                            title = stringResource(R.string.feat_settings_reminder_missed),
                            minutes = settings.missedReminderMinutes,
                            checked = settings.enableMissedReminders,
                            onToggle = { on ->
                                if (on) requestNotifPermissionIfNeeded()
                                viewModel.setMissedReminder(on)
                            },
                            onPickTime = { timePickTarget = TimePickTarget.MISSED },
                        )
                        ReminderRow(
                            title = stringResource(R.string.feat_settings_reminder_weight),
                            minutes = settings.weightReminderMinutes,
                            checked = settings.enableWeightReminders,
                            onToggle = { on ->
                                if (on) requestNotifPermissionIfNeeded()
                                viewModel.setWeightReminder(on)
                            },
                            onPickTime = { timePickTarget = TimePickTarget.WEIGHT },
                        )
                        val anyReminderEnabled = settings.enableUpcomingReminders ||
                            settings.enableMissedReminders ||
                            settings.enableWeightReminders
                        if (anyReminderEnabled && !exactAlarmAllowed) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Text(
                                    text = stringResource(R.string.feat_settings_exact_alarm_hint),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.weight(1f),
                                )
                                TextButton(
                                    onClick = { viewModel.openExactAlarmSettings(context) },
                                ) {
                                    Text(stringResource(R.string.feat_settings_exact_alarm_btn))
                                }
                            }
                        }
                    }
                }
            }

            // 4. Backup & Restore
            item { SectionKicker(stringResource(R.string.feat_settings_backups)) }
            item {
                MyonicCard {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = stringResource(R.string.feat_settings_db_size, Formatters.numberCompact(dbSize / 1024.0)),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { exportJsonLauncher.launch("myonic_backup.json") },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f),
                            ) { Text(stringResource(R.string.feat_settings_export_json)) }
                            FilledTonalButton(
                                onClick = { importJsonLauncher.launch(arrayOf("application/json", "*/*")) },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f),
                            ) { Text(stringResource(R.string.feat_settings_import_json)) }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = viewModel::createJsonBackup,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f),
                            ) { Text(stringResource(R.string.feat_settings_local_json)) }
                            OutlinedButton(
                                onClick = viewModel::createSqliteSnapshot,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f),
                            ) { Text(stringResource(R.string.feat_settings_sqlite_snap)) }
                        }
                        Text(
                            text = stringResource(R.string.feat_settings_backup_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            if (backups.isNotEmpty()) {
                items(backups, key = { it.file.absolutePath }) { info ->
                    MyonicCard(contentPadding = PaddingValues(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(info.name, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    "${DateTimeUtils.formatShortDate(DateTimeUtils.instantToLocalDate(info.lastModifiedMillis))} • ${stringResource(R.string.feat_unit_kb, Formatters.numberCompact(info.sizeBytes / 1024.0))}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            TextButton(onClick = { restoreCandidate = info }) { Text(stringResource(R.string.feat_settings_restore_short)) }
                            IconButton(
                                onClick = {
                                    runCatching {
                                        val uri = FileProvider.getUriForFile(
                                            context,
                                            "${context.packageName}.fileprovider",
                                            info.file,
                                        )
                                        val send = Intent(Intent.ACTION_SEND).apply {
                                            type = if (info.file.extension == "json") "application/json" else "application/octet-stream"
                                            putExtra(Intent.EXTRA_STREAM, uri)
                                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                        }
                                        context.startActivity(Intent.createChooser(send, shareBackupTitle))
                                    }
                                },
                                modifier = Modifier.size(36.dp),
                            ) { Icon(painterResource(R.drawable.ic_share), contentDescription = stringResource(R.string.action_share), modifier = Modifier.size(18.dp)) }
                            IconButton(
                                onClick = { viewModel.deleteBackup(info.file) },
                                modifier = Modifier.size(36.dp),
                            ) { Icon(painterResource(R.drawable.ic_delete), contentDescription = stringResource(R.string.action_delete), modifier = Modifier.size(18.dp)) }
                        }
                    }
                }
            }

            // 5. Danger zone
            item { SectionKicker(stringResource(R.string.feat_settings_danger_zone)) }
            item {
                MyonicCard {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            stringResource(R.string.feat_settings_wipe_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        FilledTonalButton(
                            onClick = { wipeStep = 1 },
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = MaterialTheme.colorScheme.errorContainer,
                                contentColor = MaterialTheme.colorScheme.onErrorContainer,
                            ),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) { Text(stringResource(R.string.feat_settings_wipe_btn)) }
                    }
                }
            }

            // 6. About (PixelPlayer-inspired card)
            item { SectionKicker(stringResource(R.string.feat_settings_about)) }
            item {
                val repoUrl = "https://github.com/AbdulazizMirzakamilov/Myonic"
                val licenseUrl = "$repoUrl/blob/main/LICENSE"
                val telegramAppUrl = "tg://resolve?domain=amirzakamilov"
                val telegramWebUrl = "https://t.me/amirzakamilov"

                fun openExternalLink(primaryUrl: String, fallbackUrl: String? = null) {
                    val opened = runCatching {
                        context.startActivity(
                            Intent(Intent.ACTION_VIEW, Uri.parse(primaryUrl))
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        )
                    }.isSuccess
                    if (!opened && fallbackUrl != null) {
                        val fallbackOpened = runCatching {
                            context.startActivity(
                                Intent(Intent.ACTION_VIEW, Uri.parse(fallbackUrl))
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            )
                        }.isSuccess
                        if (!fallbackOpened) {
                            scope.launch { snackbarHostState.showSnackbar(openLinkError) }
                        }
                    } else if (!opened) {
                        scope.launch { snackbarHostState.showSnackbar(openLinkError) }
                    }
                }

                MyonicCard(contentPadding = PaddingValues(16.dp)) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(68.dp)
                                .clip(RoundedCornerShape(18.dp)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Image(
                                painter = painterResource(R.drawable.ic_launcher_background),
                                contentDescription = null,
                                modifier = Modifier.fillMaxSize(),
                            )
                            Image(
                                painter = painterResource(R.drawable.ic_launcher_foreground),
                                contentDescription = "Myonic",
                                modifier = Modifier
                                    .fillMaxSize()
                                    .scale(1.2f),
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = "Myonic",
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold,
                            )
                            StatusBadge(
                                text = "v${BuildConfig.VERSION_NAME}",
                                containerColor = MaterialTheme.colorScheme.primaryContainer,
                                contentColor = MaterialTheme.colorScheme.primary,
                            )
                        }
                        Text(
                            text = stringResource(R.string.feat_settings_about_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            StatusBadge(
                                text = stringResource(R.string.feat_settings_badge_offline),
                                containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                                contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            StatusBadge(
                                text = "GPL-3.0",
                                containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                                contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            StatusBadge(
                                text = "Android 12+",
                                containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                                contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }

                        HorizontalDivider(
                            modifier = Modifier.padding(top = 6.dp, bottom = 2.dp),
                            color = MaterialTheme.colorScheme.outlineVariant,
                        )

                        SettingSwitchRow(
                            title = stringResource(R.string.feat_update_auto_check),
                            subtitle = stringResource(R.string.feat_update_auto_check_sub),
                            checked = settings.autoCheckUpdates,
                            onCheckedChange = viewModel::setAutoCheckUpdates,
                        )

                        FilledTonalButton(
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                viewModel.checkForUpdatesManually()
                            },
                            enabled = !checkingUpdates,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            if (checkingUpdates) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                )
                                Spacer(Modifier.size(8.dp))
                                Text(stringResource(R.string.feat_update_checking))
                            } else {
                                Text(stringResource(R.string.feat_update_check_btn))
                            }
                        }

                        HorizontalDivider(
                            modifier = Modifier.padding(top = 2.dp, bottom = 2.dp),
                            color = MaterialTheme.colorScheme.outlineVariant,
                        )

                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            AboutLinkRow(
                                iconRes = R.drawable.ic_github,
                                title = "GitHub",
                                subtitle = "AbdulazizMirzakamilov/Myonic",
                                onClick = { openExternalLink(repoUrl) },
                            )
                            AboutLinkRow(
                                iconRes = R.drawable.ic_telegram,
                                title = "Telegram",
                                subtitle = stringResource(R.string.feat_settings_telegram_sub),
                                onClick = { openExternalLink(telegramAppUrl, telegramWebUrl) },
                            )
                            AboutLinkRow(
                                iconRes = R.drawable.ic_info,
                                title = stringResource(R.string.feat_settings_license_title),
                                subtitle = stringResource(R.string.feat_settings_license_sub),
                                onClick = { openExternalLink(licenseUrl) },
                            )
                        }

                        Text(
                            text = stringResource(R.string.feat_settings_about_footer),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f),
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
        }
    }

    busyMsg?.let { msg ->
        AlertDialog(
            onDismissRequest = {},
            confirmButton = {},
            title = { Text(stringResource(R.string.feat_settings_wait)) },
            text = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(28.dp))
                    Text(msg)
                }
            },
            shape = RoundedCornerShape(24.dp),
        )
    }

    timePickTarget?.let { target ->
        val currentMin = when (target) {
            TimePickTarget.UPCOMING -> settings.upcomingReminderMinutes
            TimePickTarget.MISSED -> settings.missedReminderMinutes
            TimePickTarget.WEIGHT -> settings.weightReminderMinutes
        }
        val state = rememberTimePickerState(
            initialHour = currentMin / 60,
            initialMinute = currentMin % 60,
            is24Hour = true,
        )
        AlertDialog(
            onDismissRequest = { timePickTarget = null },
            title = { Text(stringResource(R.string.feat_settings_pick_time)) },
            text = { TimePicker(state = state) },
            confirmButton = {
                Button(onClick = {
                    val mins = state.hour * 60 + state.minute
                    when (target) {
                        TimePickTarget.UPCOMING -> viewModel.setUpcomingReminder(settings.enableUpcomingReminders, mins)
                        TimePickTarget.MISSED -> viewModel.setMissedReminder(settings.enableMissedReminders, mins)
                        TimePickTarget.WEIGHT -> viewModel.setWeightReminder(settings.enableWeightReminders, mins)
                    }
                    timePickTarget = null
                }) { Text(stringResource(R.string.action_save)) }
            },
            dismissButton = { TextButton(onClick = { timePickTarget = null }) { Text(stringResource(R.string.action_cancel)) } },
            shape = RoundedCornerShape(24.dp),
        )
    }

    restoreCandidate?.let { info ->
        val isDb3 = info.file.extension == "db3"
        ConfirmActionDialog(
            title = stringResource(R.string.feat_settings_restore_title),
            message = stringResource(
                if (isDb3) R.string.feat_settings_restore_db3_msg else R.string.feat_settings_restore_json_msg,
                info.name,
            ),
            confirmLabel = stringResource(R.string.feat_settings_restore_confirm),
            isDestructive = true,
            onConfirm = {
                restoreCandidate = null
                viewModel.restoreBackupFile(info.file) {
                    val launch = context.packageManager.getLaunchIntentForPackage(context.packageName)
                        ?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                    if (launch != null) {
                        context.startActivity(launch)
                    }
                    Runtime.getRuntime().exit(0)
                }
            },
            onDismiss = { restoreCandidate = null },
        )
    }

    if (wipeStep == 1) {
        ConfirmActionDialog(
            title = stringResource(R.string.feat_settings_wipe_step1_title),
            message = stringResource(R.string.feat_settings_wipe_step1_msg),
            confirmLabel = stringResource(R.string.feat_settings_wipe_step1_btn),
            isDestructive = true,
            onConfirm = { wipeStep = 2 },
            onDismiss = { wipeStep = 0 },
        )
    } else if (wipeStep == 2) {
        ConfirmActionDialog(
            title = stringResource(R.string.feat_settings_wipe_step2_title),
            message = stringResource(R.string.feat_settings_wipe_step2_msg),
            confirmLabel = stringResource(R.string.feat_settings_wipe_step2_btn),
            isDestructive = true,
            onConfirm = { wipeStep = 0; viewModel.wipeAllData() },
            onDismiss = { wipeStep = 0 },
        )
    }

    availableUpdate?.let { info ->
        UpdateAvailableDialog(
            info = info,
            updateManager = viewModel.appUpdateManager,
            onDismiss = viewModel::dismissUpdateDialog,
        )
    }
}

@Composable
private fun SettingSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(
            checked = checked,
            onCheckedChange = {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onCheckedChange(it)
            },
        )
    }
}

@Composable
private fun ReminderRow(
    title: String,
    minutes: Int,
    checked: Boolean,
    onToggle: (Boolean) -> Unit,
    onPickTime: () -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            TextButton(
                onClick = onPickTime,
                contentPadding = PaddingValues(0.dp),
                modifier = Modifier.height(28.dp),
            ) {
                Text(stringResource(R.string.feat_settings_reminder_time, Formatters.timeOfDay(minutes)), style = MaterialTheme.typography.bodySmall)
            }
        }
        Switch(
            checked = checked,
            onCheckedChange = {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onToggle(it)
            },
        )
    }
}

@Composable
private fun AboutLinkRow(
    iconRes: Int,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp),
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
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
        Icon(
            painter = painterResource(R.drawable.ic_open_in_new),
            contentDescription = stringResource(R.string.feat_action_open_link),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp),
        )
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
