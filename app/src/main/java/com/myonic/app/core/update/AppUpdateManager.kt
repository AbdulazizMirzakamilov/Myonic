package com.myonic.app.core.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import com.myonic.app.BuildConfig
import com.myonic.app.R
import com.myonic.app.core.i18n.AppStrings
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton

@Serializable
data class GitHubReleaseDto(
    @SerialName("tag_name") val tagName: String = "",
    val name: String = "",
    val body: String = "",
    @SerialName("html_url") val htmlUrl: String = "",
    @SerialName("published_at") val publishedAt: String? = null,
    val draft: Boolean = false,
    val prerelease: Boolean = false,
    val assets: List<GitHubAssetDto> = emptyList(),
)

@Serializable
data class GitHubAssetDto(
    val name: String = "",
    val size: Long = 0L,
    @SerialName("browser_download_url") val browserDownloadUrl: String = "",
    val digest: String? = null,
)

data class AppUpdateInfo(
    val versionName: String,
    val tagName: String,
    val releaseNotes: String,
    val htmlUrl: String,
    val apkDownloadUrl: String?,
    val apkFileName: String?,
    val apkSizeBytes: Long,
    val expectedSha256: String?,
)

sealed interface UpdateCheckResult {
    data object UpToDate : UpdateCheckResult
    data object Skipped : UpdateCheckResult
    data class UpdateAvailable(val info: AppUpdateInfo) : UpdateCheckResult
    data class Error(val message: String) : UpdateCheckResult
}

@Singleton
class AppUpdateManager @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val appStrings: AppStrings,
) {
    private val prefs by lazy { context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE) }
    private val json = Json { ignoreUnknownKeys = true }

    fun markVersionNotified(versionTag: String) {
        prefs.edit().putString(KEY_NOTIFIED_VERSION, versionTag).apply()
    }

    fun wasVersionNotified(versionTag: String): Boolean =
        prefs.getString(KEY_NOTIFIED_VERSION, null) == versionTag

    suspend fun checkForUpdate(force: Boolean = false): UpdateCheckResult = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val lastCheck = prefs.getLong(KEY_LAST_CHECK_MILLIS, 0L)
        if (!force && lastCheck > 0L && now - lastCheck < CHECK_INTERVAL_MS) {
            return@withContext UpdateCheckResult.Skipped
        }

        val cachedEtag = if (!force) prefs.getString(KEY_ETAG, null) else null
        var conn: HttpURLConnection? = null
        try {
            conn = (URL(LATEST_RELEASE_API).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 10_000
                readTimeout = 15_000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "Myonic-Android/${BuildConfig.VERSION_NAME}")
                if (!cachedEtag.isNullOrBlank()) {
                    setRequestProperty("If-None-Match", cachedEtag)
                }
            }

            val code = conn.responseCode
            prefs.edit().putLong(KEY_LAST_CHECK_MILLIS, now).apply()

            if (code == HttpURLConnection.HTTP_NOT_MODIFIED) {
                return@withContext UpdateCheckResult.UpToDate
            }
            if (code !in 200..299) {
                return@withContext UpdateCheckResult.Error(
                    appStrings.get(R.string.feat_update_err_http, code)
                )
            }

            conn.getHeaderField("ETag")?.takeIf { it.isNotBlank() }?.let { etag ->
                prefs.edit().putString(KEY_ETAG, etag).apply()
            }

            val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            val parsed = parseReleaseJson(body, BuildConfig.VERSION_NAME, json)
                ?: return@withContext UpdateCheckResult.UpToDate

            UpdateCheckResult.UpdateAvailable(parsed)
        } catch (e: Exception) {
            UpdateCheckResult.Error(e.message ?: appStrings.get(R.string.feat_update_err_network))
        } finally {
            conn?.disconnect()
        }
    }

    suspend fun downloadAndVerifyApk(
        info: AppUpdateInfo,
        onProgress: (Float) -> Unit,
    ): Result<File> = withContext(Dispatchers.IO) {
        val url = info.apkDownloadUrl ?: return@withContext Result.failure(
            IllegalStateException(appStrings.get(R.string.feat_update_err_no_apk))
        )
        val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
        updatesDir.listFiles()?.forEach { it.delete() }

        val safeName = (info.apkFileName ?: "Myonic-${info.tagName}.apk")
            .replace(Regex("[^a-zA-Z0-9._-]"), "_")
            .take(80)
            .let { if (it.endsWith(".apk", ignoreCase = true)) it else "$it.apk" }
        val target = File(updatesDir, safeName)
        val tmp = File(updatesDir, "$safeName.tmp")

        var conn: HttpURLConnection? = null
        try {
            conn = (URL(url).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = true
                connectTimeout = 15_000
                readTimeout = 30_000
                setRequestProperty("User-Agent", "Myonic-Android/${BuildConfig.VERSION_NAME}")
            }
            if (conn.responseCode !in 200..299) {
                error(appStrings.get(R.string.feat_update_err_http, conn.responseCode))
            }

            val totalBytes = conn.contentLengthLong.takeIf { it > 0L } ?: info.apkSizeBytes
            val digest = MessageDigest.getInstance("SHA-256")
            var downloaded = 0L

            conn.inputStream.use { input ->
                FileOutputStream(tmp).use { output ->
                    val buffer = ByteArray(16 * 1024)
                    while (true) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        downloaded += read
                        require(downloaded <= MAX_APK_BYTES) {
                            appStrings.get(R.string.feat_update_err_too_large)
                        }
                        digest.update(buffer, 0, read)
                        output.write(buffer, 0, read)
                        if (totalBytes > 0L) {
                            onProgress((downloaded.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f))
                        }
                    }
                }
            }

            val expectedHash = info.expectedSha256?.lowercase()?.trim()
            if (!expectedHash.isNullOrBlank()) {
                val actualHash = digest.digest().joinToString("") { "%02x".format(it) }
                if (actualHash != expectedHash) {
                    tmp.delete()
                    error(appStrings.get(R.string.feat_update_err_checksum))
                }
            }

            if (!tmp.renameTo(target)) {
                tmp.copyTo(target, overwrite = true)
                tmp.delete()
            }
            onProgress(1f)
            Result.success(target)
        } catch (e: Exception) {
            if (tmp.exists()) tmp.delete()
            Result.failure(e)
        } finally {
            conn?.disconnect()
        }
    }

    /**
     * Launches Android's package installer for the downloaded APK.
     * Returns false if the user still needs to grant "Install unknown apps" permission.
     */
    fun installApk(activityContext: Context, apkFile: File): Boolean {
        if (!activityContext.packageManager.canRequestPackageInstalls()) {
            val settingsIntent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${activityContext.packageName}"),
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            activityContext.startActivity(settingsIntent)
            return false
        }
        val uri = FileProvider.getUriForFile(
            activityContext,
            "${activityContext.packageName}.fileprovider",
            apkFile,
        )
        val installIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        activityContext.startActivity(installIntent)
        return true
    }

    companion object {
        const val LATEST_RELEASE_API = "https://api.github.com/repos/AbdulazizMirzakamilov/Myonic/releases/latest"
        const val RELEASES_PAGE_URL = "https://github.com/AbdulazizMirzakamilov/Myonic/releases/latest"
        private const val PREFS_NAME = "myonic_updates"
        private const val KEY_LAST_CHECK_MILLIS = "last_check_millis"
        private const val KEY_ETAG = "last_etag"
        private const val KEY_NOTIFIED_VERSION = "notified_version"
        private const val CHECK_INTERVAL_MS = 24L * 60L * 60L * 1000L
        private const val MAX_APK_BYTES = 100L * 1024L * 1024L

        fun parseReleaseJson(
            rawJson: String,
            currentVersion: String,
            json: Json = Json { ignoreUnknownKeys = true },
        ): AppUpdateInfo? {
            val dto = runCatching {
                json.decodeFromString(GitHubReleaseDto.serializer(), rawJson)
            }.getOrNull() ?: return null
            if (dto.draft || dto.prerelease || dto.tagName.isBlank()) return null
            if (!isNewerVersion(dto.tagName, currentVersion)) return null

            val apk = dto.assets.firstOrNull {
                it.name.endsWith(".apk", ignoreCase = true) && it.browserDownloadUrl.startsWith("https://")
            }
            val sha256 = apk?.digest
                ?.takeIf { it.startsWith("sha256:", ignoreCase = true) }
                ?.substringAfter(':')
                ?.trim()
                ?.takeIf { it.length == 64 }

            return AppUpdateInfo(
                versionName = dto.tagName.trim().removePrefix("v").removePrefix("V"),
                tagName = dto.tagName.trim(),
                releaseNotes = dto.body.trim(),
                htmlUrl = dto.htmlUrl.ifBlank { RELEASES_PAGE_URL },
                apkDownloadUrl = apk?.browserDownloadUrl,
                apkFileName = apk?.name,
                apkSizeBytes = apk?.size ?: 0L,
                expectedSha256 = sha256,
            )
        }

        fun isNewerVersion(remoteRaw: String, currentRaw: String): Boolean {
            val remote = parseVersionParts(remoteRaw)
            val current = parseVersionParts(currentRaw)
            if (remote.isEmpty() || current.isEmpty()) return false
            val maxLen = maxOf(remote.size, current.size)
            for (i in 0 until maxLen) {
                val r = remote.getOrElse(i) { 0 }
                val c = current.getOrElse(i) { 0 }
                if (r != c) return r > c
            }
            return false
        }

        private val englishSectionRegex = Regex("""(?imu)^(?:#{1,6}\s*)?english\s*:?\s*$""")
        private val russianHeadingRegex = Regex("""(?imu)^(?:#{1,6}\s*)?(?:русский|russian)\s*:?\s*$""")

        /**
         * Picks only the Russian or English section from bilingual GitHub release notes.
         * Falls back to the original text if no explicit English marker is present or a side is blank.
         */
        fun selectLocalizedReleaseNotes(raw: String, isRussian: Boolean): String {
            val normalized = raw.replace("\r\n", "\n").trim()
            if (normalized.isEmpty()) return ""
            val match = englishSectionRegex.find(normalized) ?: return normalized
            val before = normalized.substring(0, match.range.first)
                .trimEnd()
                .removeSuffix("---")
                .removeSuffix("***")
                .trim()
                .let { section ->
                    val lines = section.lines()
                    if (lines.isNotEmpty() && russianHeadingRegex.matches(lines.first().trim())) {
                        lines.drop(1).joinToString("\n").trim()
                    } else {
                        section
                    }
                }
            val after = normalized.substring(match.range.last + 1).trim()
            val selected = if (isRussian) before else after
            return selected.ifBlank { normalized }
        }

        private fun parseVersionParts(raw: String): List<Int> {
            val clean = raw.trim()
                .removePrefix("v")
                .removePrefix("V")
                .substringBefore('-')
                .substringBefore('+')
            if (clean.isBlank()) return emptyList()
            return clean.split('.').mapNotNull { it.trim().toIntOrNull() }
        }
    }
}
