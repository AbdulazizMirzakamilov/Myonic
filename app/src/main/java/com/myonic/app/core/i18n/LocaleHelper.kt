package com.myonic.app.core.i18n

import android.app.LocaleManager
import android.content.Context
import android.content.ContextWrapper
import android.content.res.AssetManager
import android.content.res.Configuration
import android.content.res.Resources
import android.os.Build
import android.os.LocaleList
import java.util.Locale

enum class AppLanguage(val tag: String) {
    SYSTEM(""),
    RU("ru"),
    EN("en");

    companion object {
        fun fromTag(tag: String?): AppLanguage = when (tag?.trim()?.lowercase()) {
            "ru" -> RU
            "en" -> EN
            else -> SYSTEM
        }
    }
}

object LocaleHelper {
    private const val PREF_FILE = "myonic_locale"
    private const val KEY_LANG_TAG = "app_language_tag"

    fun readSavedLanguage(context: Context): AppLanguage {
        val prefs = context.getSharedPreferences(PREF_FILE, Context.MODE_PRIVATE)
        return AppLanguage.fromTag(prefs.getString(KEY_LANG_TAG, ""))
    }

    fun saveLanguage(context: Context, language: AppLanguage) {
        context.getSharedPreferences(PREF_FILE, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_LANG_TAG, language.tag)
            .commit()
    }

    fun resolveLocale(language: AppLanguage): Locale = when (language) {
        AppLanguage.RU -> Locale.forLanguageTag("ru-RU")
        AppLanguage.EN -> Locale.ENGLISH
        AppLanguage.SYSTEM -> {
            val sysLocale = runCatching {
                Resources.getSystem().configuration.locales.get(0)
            }.getOrNull() ?: Locale.getDefault()
            if (sysLocale.language.equals("ru", ignoreCase = true)) {
                Locale.forLanguageTag("ru-RU")
            } else {
                Locale.ENGLISH
            }
        }
    }

    fun currentLocale(context: Context? = null): Locale {
        if (context != null) {
            return resolveLocale(readSavedLanguage(context))
        }
        return Locale.getDefault()
    }

    fun isRussian(locale: Locale = Locale.getDefault()): Boolean =
        locale.language.equals("ru", ignoreCase = true)

    fun wrapContext(base: Context, language: AppLanguage = readSavedLanguage(base)): Context {
        val target = resolveLocale(language)
        Locale.setDefault(target)
        val config = Configuration(base.resources.configuration)
        config.setLocale(target)
        config.setLocales(LocaleList(target))
        config.setLayoutDirection(target)
        return base.createConfigurationContext(config)
    }

    /**
     * Wraps an Activity context for instant in-place Compose localization without destroying the Activity.
     * Preserves the Activity ContextWrapper chain (findActivity, dialogs, result launchers, system services)
     * while overriding resources and assets with the selected locale.
     */
    fun wrapActivityContext(base: Context, language: AppLanguage): Context {
        val localized = wrapContext(base, language)
        return object : ContextWrapper(base) {
            override fun getResources(): Resources = localized.resources
            override fun getAssets(): AssetManager = localized.assets
        }
    }

    fun localizedContext(context: Context): Context {
        val language = readSavedLanguage(context)
        val target = resolveLocale(language)
        Locale.setDefault(target)
        val current = context.resources.configuration.locales.get(0)
        if (current != null && current.language.equals(target.language, ignoreCase = true)) {
            return context
        }
        val config = Configuration(context.resources.configuration)
        config.setLocale(target)
        config.setLocales(LocaleList(target))
        return context.createConfigurationContext(config)
    }

    fun syncOsLocale(context: Context, language: AppLanguage) {
        saveLanguage(context, language)
        val target = resolveLocale(language)
        Locale.setDefault(target)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val manager = context.getSystemService(LocaleManager::class.java)
            if (manager != null) {
                val list = if (language == AppLanguage.SYSTEM) {
                    LocaleList.getEmptyLocaleList()
                } else {
                    LocaleList.forLanguageTags(language.tag)
                }
                manager.applicationLocales = list
            }
        }
    }
}
