package com.myonic.app

import android.content.Intent
import android.os.Bundle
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.myonic.app.core.notification.MyonicNotificationService
import com.myonic.app.data.preferences.AppPreferences
import com.myonic.app.data.preferences.UserSettings
import com.myonic.app.data.repository.ProfileRepository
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
    @Inject lateinit var activeWorkoutController: ActiveWorkoutController
    @Inject lateinit var notificationService: MyonicNotificationService

    private val openSessionRequest = MutableStateFlow<Long?>(null)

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
            if (currentSettings != null) {
                settingsLoaded = true
            }
            val effective = currentSettings ?: UserSettings()
            val scope = rememberCoroutineScope()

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
        val sessionId = intent?.getLongExtra(MyonicNotificationService.EXTRA_OPEN_SESSION_ID, 0L) ?: 0L
        if (sessionId > 0L) {
            openSessionRequest.value = sessionId
            intent?.removeExtra(MyonicNotificationService.EXTRA_OPEN_SESSION_ID)
        }
    }

    override fun onResume() {
        super.onResume()
        activeWorkoutController.syncOnResume()
        lifecycleScope.launch {
            runCatching { notificationService.syncScheduledReminders() }
        }
    }
}
