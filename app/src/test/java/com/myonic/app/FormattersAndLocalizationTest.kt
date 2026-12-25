package com.myonic.app

import com.myonic.app.core.format.Formatters
import com.myonic.app.core.format.RussianPlural
import com.myonic.app.core.i18n.ExerciseLocalization
import com.myonic.app.core.time.DateTimeUtils
import com.myonic.app.domain.program.TexasMethodEngine
import com.myonic.app.domain.program.TexasMethodOptions
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.DayOfWeek
import java.time.LocalDate
import java.util.Locale
import javax.xml.parsers.DocumentBuilderFactory

class FormattersAndLocalizationTest {

    private val ru = Locale.forLanguageTag("ru-RU")
    private val en = Locale.ENGLISH

    @Test
    fun plurals_russianAndEnglishDeclensions() {
        assertEquals("0 подходов", RussianPlural.sets(0, ru))
        assertEquals("1 подход", RussianPlural.sets(1, ru))
        assertEquals("2 подхода", RussianPlural.sets(2, ru))
        assertEquals("5 подходов", RussianPlural.sets(5, ru))
        assertEquals("11 подходов", RussianPlural.sets(11, ru))
        assertEquals("21 подход", RussianPlural.sets(21, ru))
        assertEquals("24 подхода", RussianPlural.sets(24, ru))
        assertEquals("112 подходов", RussianPlural.sets(112, ru))

        assertEquals("0 sets", RussianPlural.sets(0, en))
        assertEquals("1 set", RussianPlural.sets(1, en))
        assertEquals("2 sets", RussianPlural.sets(2, en))
        assertEquals("11 sets", RussianPlural.sets(11, en))
        assertEquals("1 workout", RussianPlural.workouts(1, en))
        assertEquals("3 workouts", RussianPlural.workouts(3, en))
        assertEquals("1 exercise", RussianPlural.exercises(1, en))
        assertEquals("4 exercises", RussianPlural.exercises(4, en))
    }

    @Test
    fun formatters_respectRussianAndEnglishLocales() {
        assertEquals("102,5 кг", Formatters.weight(102.5, ru))
        assertEquals("102.5 kg", Formatters.weight(102.5, en))
        assertEquals("100 кг", Formatters.weight(100.0, ru))
        assertEquals("100 kg", Formatters.weight(100.0, en))
        assertEquals("1,5 т", Formatters.volume(1500.0, ru))
        assertEquals("1.5 t", Formatters.volume(1500.0, en))
        assertEquals("+2,5 кг", Formatters.signedWeightDelta(2.5, ru))
        assertEquals("−2.5 kg", Formatters.signedWeightDelta(-2.5, en))
        assertEquals("1 ч 15 мин", Formatters.durationHuman(75, ru))
        assertEquals("1 h 15 min", Formatters.durationHuman(75, en))
        assertEquals("2 мин", Formatters.restSeconds(120, ru))
        assertEquals("2 min", Formatters.restSeconds(120, en))
        assertEquals("45 с", Formatters.restSeconds(45, ru))
        assertEquals("45 s", Formatters.restSeconds(45, en))
    }

    @Test
    fun parseDecimal_acceptsBothCommaAndDotAndRejectsJunk() {
        assertEquals(102.5, Formatters.parseDecimal("102,5")!!, 0.001)
        assertEquals(102.5, Formatters.parseDecimal(" 102.5 ")!!, 0.001)
        assertEquals(1000.5, Formatters.parseDecimal("1 000,5")!!, 0.001)
        assertNull(Formatters.parseDecimal(""))
        assertNull(Formatters.parseDecimal("   "))
        assertNull(Formatters.parseDecimal("abc"))
        assertNull(Formatters.parseDecimal("NaN"))
        assertNull(Formatters.parseDecimal("Infinity"))
    }

    @Test
    fun dateTimeUtils_formatsDaysAndMonthsInBothLocales() {
        assertEquals("Пн", DateTimeUtils.dayOfWeekShort(DayOfWeek.MONDAY, ru))
        assertEquals("Mon", DateTimeUtils.dayOfWeekShort(DayOfWeek.MONDAY, en))
        assertEquals("Воскресенье", DateTimeUtils.dayOfWeekFull(DayOfWeek.SUNDAY, ru))
        assertEquals("Sunday", DateTimeUtils.dayOfWeekFull(DayOfWeek.SUNDAY, en))

        val date = LocalDate.of(2026, 12, 26)
        assertTrue(DateTimeUtils.formatMonthYear(date, en).startsWith("December"))
        assertTrue(DateTimeUtils.formatMonthYear(date, ru).contains("2026"))
        assertTrue(DateTimeUtils.formatFullDate(date, en).contains("December"))
    }

    @Test
    fun localizationResources_haveFullEnRuParityAndNoStrayCyrillicInEnglish() {
        val enDir = locateResDir("values")
        val ruDir = locateResDir("values-ru")
        val enFiles = enDir.listFiles { f -> f.name.startsWith("strings") && f.name.endsWith(".xml") }!!.sortedBy { it.name }
        val ruFiles = ruDir.listFiles { f -> f.name.startsWith("strings") && f.name.endsWith(".xml") }!!.sortedBy { it.name }

        assertEquals(
            "EN and RU string resource files must match 1:1",
            enFiles.map { it.name },
            ruFiles.map { it.name },
        )

        val enMap = linkedMapOf<String, String>()
        val ruMap = linkedMapOf<String, String>()
        enFiles.forEach { enMap.putAll(parseStringXml(it)) }
        ruFiles.forEach { ruMap.putAll(parseStringXml(it)) }

        val missingInRu = enMap.keys - ruMap.keys
        val missingInEn = ruMap.keys - enMap.keys
        assertTrue("Keys missing in values-ru: $missingInRu", missingInRu.isEmpty())
        assertTrue("Keys missing in values (EN): $missingInEn", missingInEn.isEmpty())

        // Android resource strings use positional placeholders (%1$s, %1$d, etc.); skip literal "%%" and prose like "100% offline"
        val placeholderRegex = Regex("""%%|%\d+\$[-+# 0,(]*\d*(?:\.\d+)?[a-zA-Z]""")
        val cyrillicAllowList = setOf("lang_ru") // native endonym "Русский"
        val cyrillicRegex = Regex("""[А-Яа-яЁё]""")

        enMap.forEach { (key, enVal) ->
            val ruVal = ruMap.getValue(key)
            val enPlaceholders = placeholderRegex.findAll(enVal).map { it.value }.filter { it != "%%" }.sorted().toList()
            val ruPlaceholders = placeholderRegex.findAll(ruVal).map { it.value }.filter { it != "%%" }.sorted().toList()
            assertEquals("Format placeholder mismatch for '$key'", enPlaceholders, ruPlaceholders)
            if (key !in cyrillicAllowList) {
                assertTrue(
                    "Stray Cyrillic found in English resource '$key': $enVal",
                    !cyrillicRegex.containsMatchIn(enVal),
                )
            }
        }
    }

    private fun locateResDir(folderName: String): File {
        val candidates = listOf(
            File("src/main/res/$folderName"),
            File("app/src/main/res/$folderName"),
        )
        return candidates.firstOrNull { it.isDirectory }
            ?: error("Could not locate res/$folderName from ${File(".").absolutePath}")
    }

    private fun parseStringXml(file: File): Map<String, String> {
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file)
        val nodes = doc.getElementsByTagName("string")
        val map = linkedMapOf<String, String>()
        for (i in 0 until nodes.length) {
            val node = nodes.item(i)
            val name = node.attributes.getNamedItem("name").nodeValue
            map[name] = node.textContent
        }
        return map
    }

    @Test
    fun texasMethodAuxExercises_allHaveLocalizationMappings() {
        val mappings = ExerciseLocalization.allCanonicalMappings()
        val defaults = TexasMethodOptions()
        val allNames = buildSet {
            add(defaults.auxPull)
            add(defaults.auxArms)
            add(defaults.auxBack)
            add(defaults.auxVertPress)
            add(defaults.auxCore)
            addAll(TexasMethodEngine.auxPullChoices)
            addAll(TexasMethodEngine.auxBackChoices)
            addAll(TexasMethodEngine.auxVertPressChoices)
            addAll(TexasMethodEngine.auxCoreChoices)
        }
        val missing = allNames.filter { it.trim() !in mappings }
        assertTrue("Texas Method aux exercises missing from ExerciseLocalization: $missing", missing.isEmpty())
    }
}
