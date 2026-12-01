package dev.leonidaremote

import android.content.Context
import dev.leonidaremote.loader.compareVersions
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class AppReleaseStatus(
    val checking: Boolean = false,
    val message: String = "Check GitHub for a published app release.",
    val updateAvailable: Boolean = false,
)

internal object AppReleaseChecker {
    const val releasesUrl = "https://github.com/chadakenn/LeonidaRemote/releases"
    private const val latestUrl = "https://api.github.com/repos/chadakenn/LeonidaRemote/releases/latest"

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
                val json = JSONObject(raw.toString(Charsets.UTF_8))
                val tag = json.optString("tag_name")
                val installed = installedVersion(context)
                val format = Regex("""[vV]?\d+\.\d+\.\d+""")
                if (!format.matches(tag) || !format.matches(installed) || json.optBoolean("draft") || json.optBoolean("prerelease")) {
                    return AppReleaseStatus(message = "No comparable stable release version found.")
                }
                val newer = compareVersions(tag, installed) > 0
                AppReleaseStatus(
                    message = if (newer) "App update available: $tag (installed $installed)." else "Installed $installed; latest stable release $tag.",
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
