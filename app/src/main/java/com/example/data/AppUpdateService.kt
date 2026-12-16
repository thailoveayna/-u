package com.example.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import com.example.BuildConfig
import com.example.player.AuraMediaCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit

data class AppUpdateInfo(
    val releaseSignature: String,
    val tagName: String,
    val versionLabel: String,
    val releaseTitle: String,
    val changelog: String,
    val apkAssetName: String?,
    val apkSizeBytes: Long,
    val apkDownloadUrl: String?,
    val releasePageUrl: String,
    val publishedAtMs: Long,
    val publishedAtLabel: String,
    val isRollingBuild: Boolean
) {
    val formattedApkSize: String
        get() {
            if (apkSizeBytes <= 0L) return ""
            val mb = apkSizeBytes.toDouble() / (1024.0 * 1024.0)
            return String.format(Locale.US, "%.1f MB", mb)
        }

    val primaryActionUrl: String
        get() = apkDownloadUrl?.takeIf { it.startsWith("https://") || it.startsWith("http://") }
            ?: releasePageUrl
}

sealed class AppUpdateCheckResult {
    data class UpdateAvailable(val info: AppUpdateInfo) : AppUpdateCheckResult()
    data class UpToDate(val latestTag: String?) : AppUpdateCheckResult()
    data object NotConfigured : AppUpdateCheckResult()
    data class Error(val message: String) : AppUpdateCheckResult()
}

class AppUpdateService(
    baseClient: OkHttpClient = AuraMediaCache.sharedOkHttpClient
) {
    private val httpClient: OkHttpClient = baseClient.newBuilder()
        .connectTimeout(4, TimeUnit.SECONDS)
        .readTimeout(6, TimeUnit.SECONDS)
        .callTimeout(7, TimeUnit.SECONDS)
        .build()

    companion object {
        private const val TAG = "AppUpdateService"
        private const val BUILD_DRIFT_GRACE_MS = 2L * 60L * 1000L // 2 min grace window after CI build
        private val REPO_SLUG_REGEX = Regex("^[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+$")

        /**
         * Normalizes inputs like "owner/repo", "https://github.com/owner/repo",
         * "https://github.com/owner/repo/releases", or "github.com/owner/repo.git"
         * into clean "owner/repo". Returns empty string if invalid.
         */
        fun normalizeRepoSlug(raw: String): String {
            var cleaned = raw.trim()
            if (cleaned.isEmpty()) return ""
            cleaned = cleaned
                .removePrefix("https://")
                .removePrefix("http://")
                .removePrefix("www.")
                .removePrefix("github.com/")
                .trim('/')
            val parts = cleaned.split('/').filter { it.isNotBlank() }
            if (parts.size < 2) return ""
            val owner = parts[0].trim()
            val repo = parts[1].trim().removeSuffix(".git")
            val candidate = "$owner/$repo"
            return if (REPO_SLUG_REGEX.matches(candidate)) candidate else ""
        }

        /**
         * Play-policy-compliant system handoff: opens direct APK download URL or GitHub Release page
         * via Intent.ACTION_VIEW without requesting REQUEST_INSTALL_PACKAGES.
         */
        fun openUpdateLink(context: Context, url: String): Boolean {
            val trimmed = url.trim()
            if (!trimmed.startsWith("https://") && !trimmed.startsWith("http://")) {
                return false
            }
            return try {
                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(trimmed)).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
                true
            } catch (e: Exception) {
                Log.w(TAG, "Could not launch browser for update URL: ${e.message}")
                false
            }
        }
    }

    suspend fun checkLatestRelease(
        rawRepo: String,
        currentVersionName: String = BuildConfig.VERSION_NAME,
        currentBuildTimeMs: Long = BuildConfig.BUILD_TIME_MS
    ): AppUpdateCheckResult = withContext(Dispatchers.IO) {
        val repoSlug = normalizeRepoSlug(rawRepo)
        if (repoSlug.isBlank()) {
            return@withContext AppUpdateCheckResult.NotConfigured
        }

        try {
            val releaseJson = fetchLatestReleaseJson(repoSlug)
                ?: return@withContext AppUpdateCheckResult.UpToDate(null)

            val tagName = releaseJson.optString("tag_name", "").trim()
            val releaseTitle = releaseJson.optString("name", "").trim()
                .ifBlank { tagName.ifBlank { "AuraMusic Update" } }
            val body = releaseJson.optString("body", "").trim()
                .ifBlank { "A newer build of AuraMusic is available on GitHub Releases." }
            val htmlUrl = releaseJson.optString("html_url", "").trim()
                .ifBlank { "https://github.com/$repoSlug/releases" }
            val publishedAtRaw = releaseJson.optString("published_at", "").trim()
            val publishedAtMs = parseIso8601Utc(publishedAtRaw)

            // Find best .apk asset attached to the release
            var apkName: String? = null
            var apkSize = 0L
            var apkDownloadUrl: String? = null
            var apkUpdatedAtMs = 0L

            val assets = releaseJson.optJSONArray("assets")
            if (assets != null) {
                for (i in 0 until assets.length()) {
                    val asset = assets.optJSONObject(i) ?: continue
                    val name = asset.optString("name", "").trim()
                    val downloadUrl = asset.optString("browser_download_url", "").trim()
                    if (name.endsWith(".apk", ignoreCase = true) && downloadUrl.startsWith("http")) {
                        apkName = name
                        apkSize = asset.optLong("size", 0L)
                        apkDownloadUrl = downloadUrl
                        apkUpdatedAtMs = parseIso8601Utc(asset.optString("updated_at", "").trim())
                        break
                    }
                }
            }

            val effectiveTimestampMs = maxOf(apkUpdatedAtMs, publishedAtMs)
            val remoteSemVer = extractSemVer(tagName)
            val localSemVer = extractSemVer(currentVersionName)

            val isNewer: Boolean
            val isRollingBuild: Boolean
            val displayVersionLabel: String

            if (remoteSemVer != null && localSemVer != null) {
                isRollingBuild = false
                val cmp = compareSemVer(remoteSemVer, localSemVer)
                isNewer = when {
                    cmp > 0 -> true
                    cmp < 0 -> false
                    else -> effectiveTimestampMs > (currentBuildTimeMs + BUILD_DRIFT_GRACE_MS)
                }
                displayVersionLabel = if (tagName.startsWith("v", ignoreCase = true)) tagName else "v$tagName"
            } else {
                // Rolling release tag such as "latest-apk" from GitHub Actions workflow
                isRollingBuild = true
                isNewer = effectiveTimestampMs > (currentBuildTimeMs + BUILD_DRIFT_GRACE_MS)
                displayVersionLabel = if (tagName.isNotBlank()) tagName else "Latest Build"
            }

            if (!isNewer) {
                return@withContext AppUpdateCheckResult.UpToDate(displayVersionLabel)
            }

            val signature = "${tagName.ifBlank { "release" }}|$effectiveTimestampMs"
            val info = AppUpdateInfo(
                releaseSignature = signature,
                tagName = tagName,
                versionLabel = displayVersionLabel,
                releaseTitle = releaseTitle,
                changelog = body,
                apkAssetName = apkName,
                apkSizeBytes = apkSize,
                apkDownloadUrl = apkDownloadUrl,
                releasePageUrl = htmlUrl,
                publishedAtMs = effectiveTimestampMs,
                publishedAtLabel = formatDisplayDate(effectiveTimestampMs),
                isRollingBuild = isRollingBuild
            )
            AppUpdateCheckResult.UpdateAvailable(info)
        } catch (e: Exception) {
            Log.w(TAG, "GitHub update check failed for $repoSlug: ${e.message}")
            AppUpdateCheckResult.Error(e.message ?: "Unable to reach GitHub Releases")
        }
    }

    private fun fetchLatestReleaseJson(repoSlug: String): JSONObject? {
        val latestUrl = "https://api.github.com/repos/$repoSlug/releases/latest"
        val latestReq = buildGithubRequest(latestUrl)
        httpClient.newCall(latestReq).execute().use { resp ->
            when {
                resp.isSuccessful -> {
                    val body = resp.body?.string() ?: return null
                    return JSONObject(body)
                }
                resp.code == 404 -> {
                    // Repo may only have prereleases or rolling tags; fall back to /releases list
                }
                resp.code == 403 -> {
                    throw IllegalStateException("GitHub API rate limit reached — try again shortly")
                }
                else -> {
                    throw IllegalStateException("GitHub returned HTTP ${resp.code}")
                }
            }
        }

        val listUrl = "https://api.github.com/repos/$repoSlug/releases?per_page=3"
        val listReq = buildGithubRequest(listUrl)
        httpClient.newCall(listReq).execute().use { resp ->
            if (!resp.isSuccessful) {
                if (resp.code == 404) {
                    throw IllegalStateException("Repository '$repoSlug' not found or private")
                }
                throw IllegalStateException("GitHub returned HTTP ${resp.code}")
            }
            val body = resp.body?.string() ?: return null
            val arr = JSONArray(body)
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                if (!obj.optBoolean("draft", false)) {
                    return obj
                }
            }
            return null
        }
    }

    private fun buildGithubRequest(url: String): Request {
        return Request.Builder()
            .url(url)
            .header("Accept", "application/vnd.github+json")
            .header("X-GitHub-Api-Version", "2022-11-28")
            .header("User-Agent", "AuraMusic-Android/${BuildConfig.VERSION_NAME}")
            .get()
            .build()
    }

    private fun extractSemVer(raw: String): List<Int>? {
        val match = Regex("(\\d+(?:\\.\\d+){0,3})").find(raw) ?: return null
        val parts = match.groupValues[1].split('.').mapNotNull { it.toIntOrNull() }
        return if (parts.isEmpty()) null else parts
    }

    private fun compareSemVer(remote: List<Int>, local: List<Int>): Int {
        val maxLen = maxOf(remote.size, local.size)
        for (i in 0 until maxLen) {
            val r = remote.getOrElse(i) { 0 }
            val l = local.getOrElse(i) { 0 }
            if (r != l) return r.compareTo(l)
        }
        return 0
    }

    private fun parseIso8601Utc(raw: String): Long {
        if (raw.isBlank()) return 0L
        return try {
            val sdf = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
                timeZone = TimeZone.getTimeZone("UTC")
            }
            sdf.parse(raw)?.time ?: 0L
        } catch (_: Exception) {
            0L
        }
    }

    private fun formatDisplayDate(timestampMs: Long): String {
        if (timestampMs <= 0L) return ""
        return try {
            val sdf = SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.getDefault())
            sdf.format(Date(timestampMs))
        } catch (_: Exception) {
            ""
        }
    }
}
