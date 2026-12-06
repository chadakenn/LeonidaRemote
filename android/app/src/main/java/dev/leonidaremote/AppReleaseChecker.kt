package dev.leonidaremote

import android.content.Context
import dev.leonidaremote.loader.compareVersions
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import java.util.concurrent.TimeUnit

data class AppReleaseStatus(
    val checking: Boolean = false,
    val message: String = "Check GitHub for a published app release.",
    val updateAvailable: Boolean = false,
)

internal object AppReleaseChecker {
    const val releasesUrl = "https://github.com/chadakenn/LeonidaRemote/releases"
    private const val latestUrl = "https://api.github.com/repos/chadakenn/LeonidaRemote/releases?per_page=30"

    @Suppress("DEPRECATION")
    fun installedVersion(context: Context): String =
        context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "unknown"

    fun check(context: Context): AppReleaseStatus {
        val client = OkHttpClient.Builder()
            .callTimeout(12, TimeUnit.SECONDS)
            .followRedirects(false)
            .followSslRedirects(false)
            .retryOnConnectionFailure(false)
            .build()
        return try {
            client.newCall(Request.Builder().url(latestUrl)
                .header("Accept", "application/vnd.github+json").build()).execute().use { response ->
                if (response.code == 404) return AppReleaseStatus(message = "No public release found. The repository may still be private.")
                if (!response.isSuccessful) return AppReleaseStatus(message = "Could not check releases (HTTP ${response.code}).")
                val raw = response.peekBody(262145).bytes()
                if (raw.size > 262144) return AppReleaseStatus(message = "Release response too large.")
                val releases = JSONArray(raw.toString(Charsets.UTF_8))
                val installed = installedVersion(context)
                val format = Regex("""[vV]?\d+\.\d+\.\d+""")
                val comparableInstalled = installed.removeSuffix("-ps5test")
                if (!format.matches(comparableInstalled)) {
                    return AppReleaseStatus(message = "Development build detected ($installed). Public release version comparison is unavailable.")
                }
                var tag: String? = null
                for (index in 0 until releases.length()) {
                    val release = releases.optJSONObject(index) ?: continue
                    val candidate = release.optString("tag_name")
                    if (release.optBoolean("draft") || !format.matches(candidate)) continue
                    val assets = release.optJSONArray("assets") ?: continue
                    val hasApk = (0 until assets.length()).any { assets.optJSONObject(it)?.optString("name")?.endsWith(".apk") == true }
                    if (!hasApk) continue
                    val previous = tag
                    if (previous == null || compareVersions(candidate, previous) > 0) tag = candidate
                }
                val latest = tag ?: return AppReleaseStatus(message = "No published Android release found.")
                val newer = compareVersions(latest, comparableInstalled) > 0
                AppReleaseStatus(
                    message = if (newer) "App update available: $latest (installed $installed)." else "Installed $installed; latest Android release $latest.",
                    updateAvailable = newer,
                )
            }
        } catch (_: Exception) {
            AppReleaseStatus(message = "Unable to check GitHub releases. Check your internet connection.")
        } finally {
            client.connectionPool.evictAll()
        }
    }
}
