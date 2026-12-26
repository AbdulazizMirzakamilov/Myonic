package com.myonic.app

import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.os.Bundle
import com.myonic.app.core.i18n.AppLanguage
import com.myonic.app.core.i18n.LocaleHelper
import com.myonic.app.core.notification.NotificationChannels
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.myonic.app.core.notification.MyonicNotificationService
import com.myonic.app.core.update.AppUpdateInfo
import com.myonic.app.core.update.AppUpdateManager
import com.myonic.app.core.update.UpdateCheckResult
import com.myonic.app.core.widget.MyonicWorkoutWidget
import com.myonic.app.data.preferences.AppPreferences
import com.myonic.app.data.preferences.UserSettings
import com.myonic.app.data.repository.ProfileRepository
import com.myonic.app.data.repository.WorkoutSessionRepository
import com.myonic.app.ui.components.UpdateAvailableDialog
import com.myonic.app.ui.navigation.MyonicAppShell
import com.myonic.app.ui.screens.welcome.WelcomeScreen
import com.myonic.app.ui.state.ActiveWorkoutController
import com.myonic.app.ui.theme.MyonicTheme
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject lateinit var preferences: AppPreferences
    @Inject lateinit var profileRepository: ProfileRepository
    @Inject lateinit var sessionRepository: WorkoutSessionRepository
    @Inject lateinit var activeWorkoutController: ActiveWorkoutController
    @Inject lateinit var notificationService: MyonicNotificationService
    @Inject lateinit var appUpdateManager: AppUpdateManager

    private val openSessionRequest = MutableStateFlow<Long?>(null)
    private val configVersion = mutableIntStateOf(0)

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(LocaleHelper.wrapContext(newBase))
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        configVersion.intValue += 1
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        val splashScreen = installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleLaunchIntent(intent)

        var settingsLoaded = false
        splashScreen.setKeepOnScreenCondition { !settingsLoaded }

        setContent {
            val settingsState by preferences.settings.collectAsStateWithLifecycle(initialValue = null)
            val currentSettings = settingsState
            LaunchedEffect(currentSettings) {
                if (currentSettings != null) {
                    settingsLoaded = true
                }
            }
            val effective = currentSettings ?: UserSettings()
            val scope = rememberCoroutineScope()
            val cfgVersion by configVersion
            val initialLang = remember { LocaleHelper.readSavedLanguage(this@MainActivity) }
            val activeLang = currentSettings?.appLanguage ?: initialLang
            val localizedContext = remember(activeLang, cfgVersion) {
                LocaleHelper.wrapActivityContext(this@MainActivity, activeLang)
            }
            var lastSyncedLang by remember { mutableStateOf<AppLanguage?>(null) }
            LaunchedEffect(activeLang) {
                if (lastSyncedLang != null && lastSyncedLang != activeLang) {
                    NotificationChannels.ensureAll(localizedContext)
                    runCatching { notificationService.syncScheduledReminders() }
                    MyonicWorkoutWidget.refreshAll(this@MainActivity)
                }
                lastSyncedLang = activeLang
            }

            var availableUpdate by remember { mutableStateOf<AppUpdateInfo?>(null) }
            LaunchedEffect(currentSettings?.onboardingCompleted, currentSettings?.autoCheckUpdates) {
                if (currentSettings?.onboardingCompleted == true && currentSettings.autoCheckUpdates) {
                    val res = appUpdateManager.checkForUpdate(force = false)
                    if (res is UpdateCheckResult.UpdateAvailable) {
                        availableUpdate = res.info
                        if (!appUpdateManager.wasVersionNotified(res.info.tagName)) {
                            appUpdateManager.markVersionNotified(res.info.tagName)
                            notificationService.showImmediate(
                                title = localizedContext.getString(R.string.feat_update_notif_title, res.info.versionName),
                                body = localizedContext.getString(R.string.feat_update_notif_body),
                            )
                        }
                    }
                }
            }

            CompositionLocalProvider(
                LocalContext provides localizedContext,
                LocalConfiguration provides localizedContext.resources.configuration,
                LocalResources provides localizedContext.resources,
            ) {
                MyonicTheme(
                    themeMode = effective.themeMode,
                    useDynamicColors = effective.useDynamicColors,
                    useAmoledDark = effective.useAmoledDark,
                ) {
                    Surface(
                        modifier = Modifier.fillMaxSize(),
                        color = MaterialTheme.colorScheme.background,
                    ) {
                        if (currentSettings != null) {
                            AnimatedContent(
                                targetState = currentSettings.onboardingCompleted,
                                transitionSpec = { fadeIn() togetherWith fadeOut() },
                                label = "rootOnboardingSwitch",
                            ) { completed ->
                                if (!completed) {
                                    WelcomeScreen(
                                        onSubmitProfile = { athleteName, birthDate ->
                                            scope.launch {
                                                runCatching {
                                                    profileRepository.save(
                                                        name = athleteName,
                                                        birthDate = birthDate,
                                                        heightCm = null,
                                                    )
                                                }
                                                preferences.setOnboardingCompleted(true)
                                            }
                                        },
                                    )
                                } else {
                                    MyonicAppShell(
                                        bannerStateFlow = activeWorkoutController.bannerState,
                                        openSessionRequest = openSessionRequest,
                                        onConsumeOpenSession = { openSessionRequest.value = null },
                                        onSkipRest = { activeWorkoutController.skipRestTimer() },
                                    )
                                }
                            }
                        }
                        availableUpdate?.let { info ->
                            UpdateAvailableDialog(
                                info = info,
                                updateManager = appUpdateManager,
                                onDismiss = { availableUpdate = null },
                            )
                        }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleLaunchIntent(intent)
    }

    private fun handleLaunchIntent(intent: Intent?) {
        if (intent == null) return
        val sessionId = intent.getLongExtra(MyonicNotificationService.EXTRA_OPEN_SESSION_ID, 0L)
        if (sessionId > 0L) {
            openSessionRequest.value = sessionId
            intent.removeExtra(MyonicNotificationService.EXTRA_OPEN_SESSION_ID)
            return
        }
        val quickStartWorkoutId = intent.getLongExtra(MyonicWorkoutWidget.EXTRA_QUICK_START_WORKOUT_ID, 0L)
        val quickStartScheduledId = intent.getLongExtra(MyonicWorkoutWidget.EXTRA_QUICK_START_SCHEDULED_ID, 0L)
        val quickStartFree = intent.getBooleanExtra(MyonicWorkoutWidget.EXTRA_QUICK_START_FREE, false)
        if (quickStartWorkoutId > 0L || quickStartFree) {
            intent.removeExtra(MyonicWorkoutWidget.EXTRA_QUICK_START_WORKOUT_ID)
            intent.removeExtra(MyonicWorkoutWidget.EXTRA_QUICK_START_SCHEDULED_ID)
            intent.removeExtra(MyonicWorkoutWidget.EXTRA_QUICK_START_FREE)
            lifecycleScope.launch {
                val active = runCatching { sessionRepository.getActiveSession() }.getOrNull()
                if (active != null) {
                    openSessionRequest.value = active.id
                } else {
                    val createdId = runCatching {
                        if (quickStartWorkoutId > 0L) {
                            sessionRepository.startFromProgramWorkout(
                                programWorkoutId = quickStartWorkoutId,
                                scheduledWorkoutId = quickStartScheduledId.takeIf { it > 0L },
                            )
                        } else {
                            sessionRepository.startEmptySession()
                        }
                    }.getOrNull()
                    if (createdId != null && createdId > 0L) {
                        openSessionRequest.value = createdId
                        MyonicWorkoutWidget.refreshAll(this@MainActivity)
                    }
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        activeWorkoutController.setForeground(true)
    }

    override fun onStop() {
        activeWorkoutController.setForeground(false)
        super.onStop()
    }

    override fun onResume() {
        super.onResume()
        activeWorkoutController.syncOnResume()
        MyonicWorkoutWidget.refreshAll(this)
        lifecycleScope.launch {
            runCatching { notificationService.syncScheduledReminders() }
        }
    }
}
