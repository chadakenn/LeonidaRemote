package dev.leonidaremote

import dev.leonidaremote.compatibility.CompatibilityPackStore
import dev.leonidaremote.compatibility.CompatibilityPackVerifier
import dev.leonidaremote.compatibility.VerifiedCompatibilityPack
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import java.security.PublicKey
import java.util.concurrent.TimeUnit

/** Compatibility signing is separate from the permanent Android APK signing key. */
internal object CompatibilityPackTrust {
    // Never accept a key supplied by a release, downloaded pack, or user resource archive.
    val keys: Map<String, PublicKey> = dev.leonidaremote.compatibility.CompatibilityPackKeys.trusted()
    fun verifier() = CompatibilityPackVerifier(keys)
}

internal class CompatibilityPackOffer internal constructor(val version: Int, internal val envelope: ByteArray)
internal data class CompatibilityPackUpdateStatus(val message: String, val offer: CompatibilityPackOffer? = null)

/** Fixed-repository, data-only update channel independent of APK releases. Call on an IO dispatcher. */
internal class CompatibilityPackUpdater(
    private val store: CompatibilityPackStore,
    private val verifier: CompatibilityPackVerifier,
    private val trustConfigured: Boolean = CompatibilityPackTrust.keys.isNotEmpty(),
) {
    fun check(): CompatibilityPackUpdateStatus {
        if (!trustConfigured) return CompatibilityPackUpdateStatus(
            "Compatibility updates are not configured for this build. Built-in profiles remain available offline.")
        val client = OkHttpClient.Builder().callTimeout(20, TimeUnit.SECONDS)
            .followRedirects(false).followSslRedirects(false).retryOnConnectionFailure(false).build()
        return try {
            val releases = JSONArray(fetch(client, RELEASES_API, 512 * 1024).toString(Charsets.UTF_8))
            var newest: Pair<Int, String>? = null
            for (i in 0 until releases.length()) {
                val release = releases.optJSONObject(i) ?: continue
                if (release.optBoolean("draft") || release.optBoolean("prerelease")) continue
                val tag = release.optString("tag_name")
                val match = TAG.matchEntire(tag) ?: continue
                val advertised = match.groupValues[1].toIntOrNull()?.takeIf { it > 0 } ?: continue
                val assets = release.optJSONArray("assets") ?: continue
                val expected = "https://github.com/chadakenn/LeonidaRemote/releases/download/$tag/$ASSET"
                val found = (0 until assets.length()).any { n ->
                    val asset = assets.optJSONObject(n) ?: return@any false
                    asset.optString("name") == ASSET && asset.optString("browser_download_url") == expected &&
                        asset.optLong("size", -1) in 1..CompatibilityPackVerifier.MAX_PACK_BYTES.toLong()
                }
                if (found && advertised > (newest?.first ?: 0)) newest = advertised to expected
            }
            val found = newest ?: return CompatibilityPackUpdateStatus("No published compatibility pack found.")
            if (found.first <= store.highestVersion()) return CompatibilityPackUpdateStatus("Compatibility packs are up to date.")
            val envelope = fetchAsset(client, found.second)
            val pack = verifier.verify(envelope)
            require(pack.version == found.first) { "Pack version does not match its release" }
            CompatibilityPackUpdateStatus("Verified compatibility pack ${pack.version} is available.",
                CompatibilityPackOffer(pack.version, envelope.copyOf()))
        } catch (_: Exception) {
            CompatibilityPackUpdateStatus("Compatibility update could not be verified. Existing offline profiles remain available.")
        } finally { client.connectionPool.evictAll(); client.dispatcher.executorService.shutdown() }
    }

    fun activate(offer: CompatibilityPackOffer): VerifiedCompatibilityPack = store.install(offer.envelope)

    private fun fetch(client: OkHttpClient, url: String, limit: Int): ByteArray =
        client.newCall(Request.Builder().url(url).header("Accept", "application/vnd.github+json").build()).execute().use { response ->
            require(response.isSuccessful) { "GitHub request failed" }
            response.peekBody(limit.toLong() + 1).bytes().also { require(it.size in 1..limit) { "GitHub response exceeds limit" } }
        }

    private fun fetchAsset(client: OkHttpClient, initial: String): ByteArray {
        var url = initial
        repeat(4) {
            client.newCall(Request.Builder().url(url).header("Accept", "application/octet-stream").build()).execute().use { response ->
                if (response.code in listOf(301, 302, 303, 307, 308)) {
                    val location = response.header("Location") ?: error("Missing asset redirect")
                    val next = response.request.url.resolve(location) ?: error("Invalid asset redirect")
                    require(next.scheme == "https" && next.username.isEmpty() && next.password.isEmpty() &&
                        next.port == 443 && next.host in setOf("release-assets.githubusercontent.com", "objects.githubusercontent.com")) {
                        "Untrusted compatibility download destination"
                    }
                    url = next.toString()
                } else {
                    require(response.isSuccessful) { "Compatibility download failed" }
                    return response.peekBody(CompatibilityPackVerifier.MAX_PACK_BYTES.toLong() + 1).bytes().also {
                        require(it.size in 1..CompatibilityPackVerifier.MAX_PACK_BYTES) { "Compatibility pack exceeds size limit" }
                    }
                }
            }
        }
        error("Too many compatibility download redirects")
    }

    companion object {
        const val ASSET = "compatibility-pack.json"
        private const val RELEASES_API = "https://api.github.com/repos/chadakenn/LeonidaRemote/releases?per_page=100"
        private val TAG = Regex("compatibility-v([1-9][0-9]{0,8})")
    }
}
