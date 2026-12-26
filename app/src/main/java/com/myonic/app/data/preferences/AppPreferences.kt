package com.myonic.app.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.myonic.app.R
import com.myonic.app.core.i18n.AppLanguage
import com.myonic.app.core.i18n.LocaleHelper
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

private val Context.myonicDataStore: DataStore<Preferences> by preferencesDataStore(name = "myonic_settings")

enum class ThemeMode(val storageValue: Int, val label: String, val labelRes: Int) {
    SYSTEM(0, "Системная", R.string.theme_system),
    LIGHT(1, "Светлая", R.string.theme_light),
    DARK(2, "Тёмная", R.string.theme_dark);

    companion object {
        fun fromStorage(value: Int?): ThemeMode =
            entries.firstOrNull { it.storageValue == value } ?: SYSTEM
    }
}

data class UserSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val appLanguage: AppLanguage = AppLanguage.SYSTEM,
    val useDynamicColors: Boolean = true,
    val useAmoledDark: Boolean = false,
    val onboardingCompleted: Boolean = false,
    val showPrBadges: Boolean = true,
    val restTimerEnabled: Boolean = true,
    val defaultRestSeconds: Int = 120,
    val weightStepKg: Double = 2.5,
    val selectedProgramId: Long = 0L,
    val enableUpcomingReminders: Boolean = false,
    val upcomingReminderMinutes: Int = 9 * 60,
    val enableMissedReminders: Boolean = false,
    val missedReminderMinutes: Int = 20 * 60 + 30,
    val enableWeightReminders: Boolean = false,
    val weightReminderMinutes: Int = 8 * 60,
    val expandedProgramIds: Set<Long> = emptySet(),
    val autoCheckUpdates: Boolean = true,
)

@Singleton
class AppPreferences @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private object Keys {
        val THEME_MODE = intPreferencesKey("theme_mode")
        val APP_LANGUAGE = stringPreferencesKey("app_language")
        val DYNAMIC_COLORS = booleanPreferencesKey("use_dynamic_colors")
        val AMOLED_DARK = booleanPreferencesKey("use_amoled_dark")
        val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        val SHOW_PR_BADGES = booleanPreferencesKey("show_pr_badges")
        val REST_TIMER_ENABLED = booleanPreferencesKey("rest_timer_enabled")
        val DEFAULT_REST_SECONDS = intPreferencesKey("default_rest_seconds")
        val WEIGHT_STEP_KG = doublePreferencesKey("weight_step_kg")
        val SELECTED_PROGRAM_ID = longPreferencesKey("selected_program_id")
        val NOTIF_UPCOMING_ENABLED = booleanPreferencesKey("notif_upcoming_enabled")
        val NOTIF_UPCOMING_MINUTES = intPreferencesKey("notif_upcoming_minutes")
        val NOTIF_MISSED_ENABLED = booleanPreferencesKey("notif_missed_enabled")
        val NOTIF_MISSED_MINUTES = intPreferencesKey("notif_missed_minutes")
        val NOTIF_WEIGHT_ENABLED = booleanPreferencesKey("notif_weight_enabled")
        val NOTIF_WEIGHT_MINUTES = intPreferencesKey("notif_weight_minutes")
        val EXPANDED_PROGRAMS = stringPreferencesKey("expanded_program_ids")
        val AUTO_CHECK_UPDATES = booleanPreferencesKey("auto_check_updates")
    }

    val settings: Flow<UserSettings> = context.myonicDataStore.data
        .catch { err ->
            if (err is IOException) emit(emptyPreferences()) else throw err
        }
        .map { prefs ->
        val expandedRaw = prefs[Keys.EXPANDED_PROGRAMS].orEmpty()
        val expandedIds = if (expandedRaw.isBlank()) {
            emptySet()
        } else {
            expandedRaw.split(',').mapNotNull { it.toLongOrNull() }.toSet()
        }
        UserSettings(
            themeMode = ThemeMode.fromStorage(prefs[Keys.THEME_MODE]),
            appLanguage = AppLanguage.fromTag(prefs[Keys.APP_LANGUAGE] ?: LocaleHelper.readSavedLanguage(context).tag),
            useDynamicColors = prefs[Keys.DYNAMIC_COLORS] ?: true,
            useAmoledDark = prefs[Keys.AMOLED_DARK] ?: false,
            onboardingCompleted = prefs[Keys.ONBOARDING_COMPLETED] ?: false,
            showPrBadges = prefs[Keys.SHOW_PR_BADGES] ?: true,
            restTimerEnabled = prefs[Keys.REST_TIMER_ENABLED] ?: true,
            defaultRestSeconds = (prefs[Keys.DEFAULT_REST_SECONDS] ?: 120).coerceIn(30, 600),
            weightStepKg = (prefs[Keys.WEIGHT_STEP_KG] ?: 2.5).coerceIn(0.5, 10.0),
            selectedProgramId = prefs[Keys.SELECTED_PROGRAM_ID] ?: 0L,
            enableUpcomingReminders = prefs[Keys.NOTIF_UPCOMING_ENABLED] ?: false,
            upcomingReminderMinutes = prefs[Keys.NOTIF_UPCOMING_MINUTES] ?: (9 * 60),
            enableMissedReminders = prefs[Keys.NOTIF_MISSED_ENABLED] ?: false,
            missedReminderMinutes = prefs[Keys.NOTIF_MISSED_MINUTES] ?: (20 * 60 + 30),
            enableWeightReminders = prefs[Keys.NOTIF_WEIGHT_ENABLED] ?: false,
            weightReminderMinutes = prefs[Keys.NOTIF_WEIGHT_MINUTES] ?: (8 * 60),
            expandedProgramIds = expandedIds,
            autoCheckUpdates = prefs[Keys.AUTO_CHECK_UPDATES] ?: true,
        )
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.myonicDataStore.edit { it[Keys.THEME_MODE] = mode.storageValue }
    }

    suspend fun setAppLanguage(language: AppLanguage) {
        LocaleHelper.syncOsLocale(context, language)
        context.myonicDataStore.edit { it[Keys.APP_LANGUAGE] = language.tag }
    }

    suspend fun setDynamicColors(enabled: Boolean) {
        context.myonicDataStore.edit { it[Keys.DYNAMIC_COLORS] = enabled }
    }

    suspend fun setAmoledDark(enabled: Boolean) {
        context.myonicDataStore.edit { it[Keys.AMOLED_DARK] = enabled }
    }

    suspend fun setOnboardingCompleted(completed: Boolean) {
        context.myonicDataStore.edit { it[Keys.ONBOARDING_COMPLETED] = completed }
    }

    suspend fun setShowPrBadges(enabled: Boolean) {
        context.myonicDataStore.edit { it[Keys.SHOW_PR_BADGES] = enabled }
    }

    suspend fun setRestTimerEnabled(enabled: Boolean) {
        context.myonicDataStore.edit { it[Keys.REST_TIMER_ENABLED] = enabled }
    }

    suspend fun setDefaultRestSeconds(seconds: Int) {
        context.myonicDataStore.edit { it[Keys.DEFAULT_REST_SECONDS] = seconds.coerceIn(30, 600) }
    }

    suspend fun setWeightStepKg(step: Double) {
        context.myonicDataStore.edit { it[Keys.WEIGHT_STEP_KG] = step.coerceIn(0.5, 10.0) }
    }

    suspend fun setAutoCheckUpdates(enabled: Boolean) {
        context.myonicDataStore.edit { it[Keys.AUTO_CHECK_UPDATES] = enabled }
    }

    suspend fun setSelectedProgramId(programId: Long) {
        context.myonicDataStore.edit { it[Keys.SELECTED_PROGRAM_ID] = programId }
    }

    suspend fun setUpcomingReminder(enabled: Boolean, minutesOfDay: Int? = null) {
        context.myonicDataStore.edit {
            it[Keys.NOTIF_UPCOMING_ENABLED] = enabled
            if (minutesOfDay != null) {
                it[Keys.NOTIF_UPCOMING_MINUTES] = minutesOfDay.coerceIn(0, 23 * 60 + 59)
            }
        }
    }

    suspend fun setMissedReminder(enabled: Boolean, minutesOfDay: Int? = null) {
        context.myonicDataStore.edit {
            it[Keys.NOTIF_MISSED_ENABLED] = enabled
            if (minutesOfDay != null) {
                it[Keys.NOTIF_MISSED_MINUTES] = minutesOfDay.coerceIn(0, 23 * 60 + 59)
            }
        }
    }

    suspend fun setWeightReminder(enabled: Boolean, minutesOfDay: Int? = null) {
        context.myonicDataStore.edit {
            it[Keys.NOTIF_WEIGHT_ENABLED] = enabled
            if (minutesOfDay != null) {
                it[Keys.NOTIF_WEIGHT_MINUTES] = minutesOfDay.coerceIn(0, 23 * 60 + 59)
            }
        }
    }

    suspend fun toggleProgramExpanded(programId: Long) {
        context.myonicDataStore.edit { prefs ->
            val current = prefs[Keys.EXPANDED_PROGRAMS]
                .orEmpty()
                .split(',')
                .mapNotNull { it.toLongOrNull() }
                .toMutableSet()
            if (!current.add(programId)) {
                current.remove(programId)
            }
            prefs[Keys.EXPANDED_PROGRAMS] = current.sorted().joinToString(",")
        }
    }

    suspend fun setProgramExpanded(programId: Long, expanded: Boolean) {
        context.myonicDataStore.edit { prefs ->
            val current = prefs[Keys.EXPANDED_PROGRAMS]
                .orEmpty()
                .split(',')
                .mapNotNull { it.toLongOrNull() }
                .toMutableSet()
            if (expanded) current.add(programId) else current.remove(programId)
            prefs[Keys.EXPANDED_PROGRAMS] = current.sorted().joinToString(",")
        }
    }

    suspend fun resetUserStateKeepTheme() {
        context.myonicDataStore.edit { prefs ->
            prefs.remove(Keys.SELECTED_PROGRAM_ID)
            prefs.remove(Keys.EXPANDED_PROGRAMS)
        }
    }
}
