package com.myonic.app

import com.myonic.app.core.update.AppUpdateManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppUpdateManagerTest {

    @Test
    fun isNewerVersion_handlesStandardAndEdgeCases() {
        assertTrue(AppUpdateManager.isNewerVersion("v1.0.1", "1.0.0"))
        assertTrue(AppUpdateManager.isNewerVersion("v1.1.0", "1.0.9"))
        assertTrue(AppUpdateManager.isNewerVersion("2.0", "1.9.9"))
        assertTrue(AppUpdateManager.isNewerVersion("v1.0.10", "1.0.2"))

        assertFalse(AppUpdateManager.isNewerVersion("v1.0.0", "1.0.0"))
        assertFalse(AppUpdateManager.isNewerVersion("1.0", "1.0.0"))
        assertFalse(AppUpdateManager.isNewerVersion("v0.9.9", "1.0.0"))
        assertFalse(AppUpdateManager.isNewerVersion("v1.0.0-beta1", "1.0.0"))
        assertFalse(AppUpdateManager.isNewerVersion("", "1.0.0"))
    }

    @Test
    fun parseReleaseJson_parsesApkAndSha256Digest() {
        val hash = "85695f667f884b52876027fdcd13800f9fa267dd9141669df8fd177b8bcd770e"
        val json = """
            {
              "tag_name": "v1.1.0",
              "name": "Myonic v1.1.0",
              "body": "Bug fixes and improvements",
              "html_url": "https://github.com/AbdulazizMirzakamilov/Myonic/releases/tag/v1.1.0",
              "draft": false,
              "prerelease": false,
              "assets": [
                {
                  "name": "Myonic-v1.1.0.apk",
                  "size": 4800000,
                  "browser_download_url": "https://github.com/AbdulazizMirzakamilov/Myonic/releases/download/v1.1.0/Myonic-v1.1.0.apk",
                  "digest": "sha256:$hash"
                }
              ]
            }
        """.trimIndent()

        val info = AppUpdateManager.parseReleaseJson(json, currentVersion = "1.0.0")
        assertNotNull(info)
        assertEquals("1.1.0", info!!.versionName)
        assertEquals("v1.1.0", info.tagName)
        assertEquals("Bug fixes and improvements", info.releaseNotes)
        assertEquals("Myonic-v1.1.0.apk", info.apkFileName)
        assertEquals(4800000L, info.apkSizeBytes)
        assertEquals(hash, info.expectedSha256)
    }

    @Test
    fun parseReleaseJson_ignoresDraftPrereleaseSameVersionAndInvalidJson() {
        val draftJson = """{"tag_name":"v2.0.0","draft":true,"prerelease":false,"assets":[]}"""
        val preJson = """{"tag_name":"v2.0.0","draft":false,"prerelease":true,"assets":[]}"""
        val sameJson = """{"tag_name":"v1.0.0","draft":false,"prerelease":false,"assets":[]}"""

        assertNull(AppUpdateManager.parseReleaseJson(draftJson, "1.0.0"))
        assertNull(AppUpdateManager.parseReleaseJson(preJson, "1.0.0"))
        assertNull(AppUpdateManager.parseReleaseJson(sameJson, "1.0.0"))
        assertNull(AppUpdateManager.parseReleaseJson("{broken", "1.0.0"))
    }

    @Test
    fun selectLocalizedReleaseNotes_splitsBilingualFormatsAndFallsBackSafely() {
        val bilingualColon = """
            Что нового:
            - Улучшен календарь

            English:
            - Improved calendar
        """.trimIndent()
        assertEquals("Что нового:\n- Улучшен календарь", AppUpdateManager.selectLocalizedReleaseNotes(bilingualColon, isRussian = true))
        assertEquals("- Improved calendar", AppUpdateManager.selectLocalizedReleaseNotes(bilingualColon, isRussian = false))

        val bilingualMarkdown = """
            ## Русский
            - Новый виджет

            ---
            ## English
            - New widget
        """.trimIndent()
        assertEquals("- Новый виджет", AppUpdateManager.selectLocalizedReleaseNotes(bilingualMarkdown, isRussian = true))
        assertEquals("- New widget", AppUpdateManager.selectLocalizedReleaseNotes(bilingualMarkdown, isRussian = false))

        val singleLang = "- Bug fixes only"
        assertEquals(singleLang, AppUpdateManager.selectLocalizedReleaseNotes(singleLang, isRussian = true))
        assertEquals(singleLang, AppUpdateManager.selectLocalizedReleaseNotes(singleLang, isRussian = false))
    }
}
