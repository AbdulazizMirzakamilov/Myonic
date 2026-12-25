package com.myonic.app

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.myonic.app.core.i18n.AppLanguage
import com.myonic.app.core.i18n.ExerciseLocalization
import com.myonic.app.core.i18n.LocaleHelper
import com.myonic.app.data.local.SeedExercises
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LocalizationRuntimeTest {

    @Test
    fun wrapContext_switchesStringResourcesBetweenEnglishAndRussian() {
        val base = ApplicationProvider.getApplicationContext<Context>()
        val prevLang = LocaleHelper.readSavedLanguage(base)
        try {
            LocaleHelper.saveLanguage(base, AppLanguage.EN)
            val enCtx = LocaleHelper.wrapContext(base, AppLanguage.EN)
            assertEquals("Schedule", enCtx.getString(R.string.nav_schedule))
            assertEquals("Programs", enCtx.getString(R.string.nav_programs))
            assertEquals("Profile", enCtx.getString(R.string.nav_profile))

            LocaleHelper.saveLanguage(base, AppLanguage.RU)
            val ruCtx = LocaleHelper.wrapContext(base, AppLanguage.RU)
            assertEquals("Расписание", ruCtx.getString(R.string.nav_schedule))
            assertEquals("Программы", ruCtx.getString(R.string.nav_programs))
            assertEquals("Профиль", ruCtx.getString(R.string.nav_profile))
        } finally {
            LocaleHelper.saveLanguage(base, prevLang)
            LocaleHelper.wrapContext(base, prevLang)
        }
    }

    @Test
    fun allSeedExercises_localizeCleanlyToEnglishWithoutCyrillic() {
        val base = ApplicationProvider.getApplicationContext<Context>()
        val prevLang = LocaleHelper.readSavedLanguage(base)
        try {
            LocaleHelper.saveLanguage(base, AppLanguage.EN)
            val enCtx = LocaleHelper.wrapContext(base, AppLanguage.EN)
            val cyrillicRegex = Regex("""[А-Яа-яЁё]""")
            SeedExercises.all.forEach { ex ->
                val localized = ExerciseLocalization.displayName(enCtx, ex.name)
                assertTrue(
                    "Seed exercise '${ex.name}' not translated to English: '$localized'",
                    !cyrillicRegex.containsMatchIn(localized),
                )
            }
            // Custom exercise name must stay untouched
            assertEquals("My Custom Lift", ExerciseLocalization.displayName(enCtx, "My Custom Lift"))
        } finally {
            LocaleHelper.saveLanguage(base, prevLang)
            LocaleHelper.wrapContext(base, prevLang)
        }
    }
}
