package com.example.data.autonomy

import android.content.Context
import com.example.BuildConfig
import com.example.data.ai.NovaAiRepository
import com.example.data.device.NetworkStatusHelper
import com.example.data.model.AssistantSettings
import com.example.data.prefs.AssistantPreferences
import com.example.lastAppCheckError
import com.example.lastAppCheckTokenMs
import com.example.prefetchAppCheckToken
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

data class OtaReleaseInfo(
    val repoSlug: String,
    val tagName: String,
    val releaseTitle: String,
    val publishedAt: String,
    val htmlUrl: String,
    val apkDownloadUrl: String?,
    val apkSizeMb: Double?
)

data class AutoHealReport(
    val summary: String,
    val fixedCount: Int,
    val hasFatalCrashRecorded: Boolean
)

/**
 * Autonomous crash & error recorder, on-device self-healer, and official GitHub Releases
 * OTA upgrade checker. Complies strictly with Google Play policies (no DCL / no restricted install permissions).
 */
object SelfHealingManager {

    private const val PREFS = "nova_self_heal_prefs"
    private const val KEY_LAST_CRASH = "last_crash_trace"
    private const val KEY_LAST_CRASH_TIME = "last_crash_time"
    private const val KEY_ERROR_HISTORY = "recent_error_history"
    private const val KEY_GITHUB_REPO = "github_repo_slug"
    const val DEFAULT_GITHUB_REPO = "pankajkumar6363803-source/Nova-ai"

    @Volatile
    private var crashHandlerInstalled = false

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .followRedirects(true)
        .build()

    fun installCrashHandler(context: Context) {
        if (crashHandlerInstalled) return
        val appContext = context.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            try {
                val sw = StringWriter()
                throwable.printStackTrace(PrintWriter(sw))
                val trace = "Thread=${thread.name}\n${sw.toString().take(3500)}"
                val now = SimpleDateFormat("dd MMM HH:mm:ss", Locale.US).format(Date())
                appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                    .edit()
                    .putString(KEY_LAST_CRASH, trace)
                    .putString(KEY_LAST_CRASH_TIME, now)
                    .commit()
            } catch (_: Exception) {
            }
            previous?.uncaughtException(thread, throwable)
        }
        crashHandlerInstalled = true
    }

    fun getLastCrash(context: Context): Pair<String, String>? {
        val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val trace = prefs.getString(KEY_LAST_CRASH, null)?.takeIf { it.isNotBlank() } ?: return null
        val time = prefs.getString(KEY_LAST_CRASH_TIME, "Unknown time").orEmpty()
        return time to trace
    }

    fun clearLastCrash(context: Context) {
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .remove(KEY_LAST_CRASH)
            .remove(KEY_LAST_CRASH_TIME)
            .apply()
    }

    fun recordRuntimeIssue(context: Context, source: String, detail: String) {
        val clean = detail.trim().replace("\n", " ").take(180)
        if (clean.isBlank()) return
        val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val stamp = SimpleDateFormat("HH:mm", Locale.US).format(Date())
        val line = "[$stamp] $source: $clean"
        val existing = prefs.getString(KEY_ERROR_HISTORY, "").orEmpty()
            .split("\n")
            .filter { it.isNotBlank() }
            .take(10)
        val updated = (listOf(line) + existing).distinct().take(10).joinToString("\n")
        prefs.edit().putString(KEY_ERROR_HISTORY, updated).apply()
    }

    fun getRecentIssues(context: Context): List<String> {
        val raw = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_ERROR_HISTORY, "").orEmpty()
        return raw.split("\n").filter { it.isNotBlank() }
    }

    fun clearRecentIssues(context: Context) {
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .remove(KEY_ERROR_HISTORY)
            .apply()
    }

    fun getGitHubRepo(context: Context): String {
        val saved = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_GITHUB_REPO, DEFAULT_GITHUB_REPO)
            ?.trim()
            .orEmpty()
        return saved.ifBlank { DEFAULT_GITHUB_REPO }
    }

    fun setGitHubRepo(context: Context, slug: String) {
        val clean = slug.trim()
            .removePrefix("https://github.com/")
            .removePrefix("http://github.com/")
            .trim('/')
            .ifBlank { DEFAULT_GITHUB_REPO }
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_GITHUB_REPO, clean)
            .apply()
    }

    /**
     * Autonomous self-healing routine:
     * 1. Clears stale model cooldowns & corrupted caches
     * 2. Fixes broken custom AI / voice configs safely without discarding keys
     * 3. Refreshes App Check attestation token & model cache
     * 4. Audits real connectivity and previous crash logs
     */
    suspend fun runAutoHeal(
        context: Context,
        aiRepo: NovaAiRepository,
        prefs: AssistantPreferences,
        onSettingsFixed: (AssistantSettings) -> Unit
    ): AutoHealReport = withContext(Dispatchers.IO) {
        val fixes = mutableListOf<String>()
        var fixedCount = 0

        // 1. Reset stalled model cooldowns & cache
        aiRepo.resetCooldownsAndCache()
        fixes.add("Model cooldowns & cache reset")
        fixedCount++

        // 2. Repair inconsistent settings automatically
        val current = prefs.settings.value
        var repaired = current
        var settingsChanged = false
        if (current.customAiEnabled && current.customAiEndpoint.isBlank()) {
            repaired = repaired.copy(customAiEnabled = false)
            settingsChanged = true
            fixes.add("Disabled blank custom endpoint (switched to built-in AI)")
            fixedCount++
        } else if (current.customAiEnabled && !current.customAiFallbackToCloud) {
            repaired = repaired.copy(customAiFallbackToCloud = true)
            settingsChanged = true
            fixes.add("Enabled automatic cloud backup on custom API errors")
            fixedCount++
        }
        if (settingsChanged) {
            withContext(Dispatchers.Main) {
                onSettingsFixed(repaired)
            }
        }

        // 3. Re-warm App Check & built-in models
        prefetchAppCheckToken(context)
        aiRepo.warmModelInstances(repaired)
        fixes.add("AI models & App Check re-warmed")
        fixedCount++

        // 4. Inspect network & previous crash state
        val net = NetworkStatusHelper.snapshot(context)
        fixes.add(if (net.isOnline) "Network: ${net.transportLabel}" else "Network: Offline (local Quick Tools active)")
        val acErr = lastAppCheckError
        if (!acErr.isNullOrBlank()) {
            fixes.add("App Check note: $acErr")
        } else if (lastAppCheckTokenMs > 0) {
            fixes.add("App Check: Healthy (${lastAppCheckTokenMs}ms)")
        }

        val hasCrash = getLastCrash(context) != null
        if (hasCrash) {
            fixes.add("Previous crash trace saved — tap 'Fix in Code Studio' to patch")
        }

        AutoHealReport(
            summary = fixes.joinToString("\n• ", prefix = "• "),
            fixedCount = fixedCount,
            hasFatalCrashRecorded = hasCrash
        )
    }

    suspend fun checkGitHubUpgrade(repoSlug: String): Result<OtaReleaseInfo> = withContext(Dispatchers.IO) {
        val cleanSlug = repoSlug.trim()
            .removePrefix("https://github.com/")
            .removePrefix("http://github.com/")
            .trim('/')
        if (!cleanSlug.contains("/") || cleanSlug.split("/").size != 2) {
            return@withContext Result.failure(IllegalArgumentException("Valid repo format: owner/repo (e.g. $DEFAULT_GITHUB_REPO)"))
        }
        try {
            val req = Request.Builder()
                .url("https://api.github.com/repos/$cleanSlug/releases/latest")
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "NovaAndroid/${BuildConfig.VERSION_NAME}")
                .get()
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return@withContext Result.failure(
                        IllegalStateException(
                            when (resp.code) {
                                404 -> "Repo '$cleanSlug' par abhi koi published release nahi mila."
                                403 -> "GitHub API rate limit temporarily reached. Thodi der baad check karein."
                                else -> "GitHub check error (HTTP ${resp.code})."
                            }
                        )
                    )
                }
                val raw = resp.body?.string().orEmpty()
                val json = JSONObject(raw)
                val tag = json.optString("tag_name", "latest")
                val title = json.optString("name", tag).ifBlank { tag }
                val published = json.optString("published_at", "").take(10)
                val htmlUrl = json.optString("html_url", "https://github.com/$cleanSlug/releases/latest")

                var apkUrl: String? = null
                var apkMb: Double? = null
                val assets = json.optJSONArray("assets")
                if (assets != null) {
                    for (i in 0 until assets.length()) {
                        val asset = assets.optJSONObject(i) ?: continue
                        val name = asset.optString("name", "")
                        if (name.endsWith(".apk", ignoreCase = true)) {
                            apkUrl = asset.optString("browser_download_url", "").takeIf { it.isNotBlank() }
                            val bytes = asset.optLong("size", 0L)
                            if (bytes > 0L) apkMb = bytes / (1024.0 * 1024.0)
                            break
                        }
                    }
                }

                Result.success(
                    OtaReleaseInfo(
                        repoSlug = cleanSlug,
                        tagName = tag,
                        releaseTitle = title,
                        publishedAt = published,
                        htmlUrl = htmlUrl,
                        apkDownloadUrl = apkUrl,
                        apkSizeMb = apkMb
                    )
                )
            }
        } catch (e: Exception) {
            Result.failure(IllegalStateException(e.localizedMessage ?: "GitHub release check failed."))
        }
    }
}
