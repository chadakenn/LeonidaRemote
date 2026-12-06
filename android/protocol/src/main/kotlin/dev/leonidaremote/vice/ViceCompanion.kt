package dev.leonidaremote.vice

import dev.leonidaremote.compatibility.requireUniqueJsonKeys
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Interceptor
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.net.Proxy
import java.net.URI
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.cert.CertificateException
import java.security.cert.X509Certificate
import java.util.UUID
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import javax.net.ssl.SSLContext
import javax.net.ssl.X509TrustManager
import javax.net.ssl.SSLException

/** Only fixed privacy-safe explanations may reach UI; never raw network/server errors. */
class ViceCompanionFailure internal constructor(message: String) : IllegalStateException(message)

/** Console observations, never an acknowledgement that a request was merely submitted. */
@Serializable
data class ViceCompanionSnapshot(
    val schema: Int,
    val release: String,
    val availability: String,
    val state: String,
    val sessionId: String?,
    val players: Int?,
    val operation: String?,
    val message: String,
) {
    val canCommand: Boolean get() = availability == "ready" && operation !in listOf("pending", "unknown") && state != "unknown"

    internal fun checked(): ViceCompanionSnapshot = apply {
        require(schema == 1 && release == "leonida-v0.6")
        require(availability in setOf("ready", "unavailable"))
        require(state in setOf("idle", "hosting", "joined", "unknown"))
        require(operation == null || operation in setOf("pending", "confirmed", "failed", "unknown"))
        require(message.length <= 256 && message.none { it.isISOControl() })
        if (state in setOf("hosting", "joined")) {
            require(availability == "ready" && sessionId != null && ViceInvitation.sessionId(sessionId) == sessionId)
            require(players in 1..ViceInvitation.PLAYER_LIMIT && operation !in setOf("pending", "failed", "unknown"))
        } else require(sessionId == null && players == null)
        if (availability == "unavailable") require(state == "unknown" && operation != "confirmed")
    }
}

/** Explicit private IPv4 only: no DNS, public services, redirects, proxies, or discovery. */
internal fun viceEndpoint(text: String): String {
    val uri = URI(text)
    require(uri.scheme == "https" && uri.rawUserInfo == null && uri.rawQuery == null && uri.rawFragment == null)
    require(uri.rawPath.isNullOrEmpty() || uri.rawPath == "/")
    require(uri.port in 1..65535)
    val host = requireNotNull(uri.host)
    val parts = host.split('.')
    require(parts.size == 4 && parts.all { it.matches(Regex("0|[1-9][0-9]{0,2}")) && it.toInt() <= 255 })
    val n = parts.map { it.toInt() }
    require(n[0] == 10 || n[0] == 172 && n[1] in 16..31 || n[0] == 192 && n[1] == 168 || n[0] == 127)
    return "https://$host:${uri.port}"
}

internal fun vicePinnedTrust(certificateSha256: String): X509TrustManager {
    require(certificateSha256.matches(Regex("[0-9a-fA-F]{64}"))) { "Enter the certificate SHA-256 fingerprint" }
    val pin = certificateSha256.chunked(2).map { it.toInt(16).toByte() }.toByteArray()
    return object : X509TrustManager {
        override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
        override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) = throw CertificateException()
        override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) {
            val leaf = chain?.firstOrNull() ?: throw CertificateException()
            leaf.checkValidity()
            if (!MessageDigest.isEqual(pin, MessageDigest.getInstance("SHA-256").digest(leaf.encoded))) throw CertificateException()
        }
    }
}

/** One pinned private TLS connection. Secrets live only for this pairing's lifetime. */
class ViceCompanionClient internal constructor(endpoint: String, token: String, certificateSha256: String, fixture: Interceptor?) : AutoCloseable {
    constructor(endpoint: String, token: String, certificateSha256: String) : this(endpoint, token, certificateSha256, null)
    private val base = viceEndpoint(endpoint)
    private var bearer = token.also { require(it.matches(Regex("[A-Za-z0-9_-]{32,256}"))) }
    private val busy = AtomicBoolean(false)
    private var closed = false
    private var uncertain = false
    private var observed: ViceCompanionSnapshot? = null
    private val json = Json { encodeDefaults = true }
    private val http: OkHttpClient

    init {
        val trust = vicePinnedTrust(certificateSha256)
        val tls = SSLContext.getInstance("TLS").apply { init(null, arrayOf(trust), SecureRandom()) }
        http = OkHttpClient.Builder().sslSocketFactory(tls.socketFactory, trust)
            .proxy(Proxy.NO_PROXY).retryOnConnectionFailure(false).followRedirects(false).followSslRedirects(false)
            .connectTimeout(3, TimeUnit.SECONDS).readTimeout(40, TimeUnit.SECONDS).callTimeout(45, TimeUnit.SECONDS)
            .apply { fixture?.let { addInterceptor(it) } }.build()
    }

    fun status(): ViceCompanionSnapshot = call("status", null)

    fun host(name: String, password: CharArray): ViceCompanionSnapshot = secret(password) {
        require(name.isNotBlank() && name.length <= 23 && name.all { it.code in 32..126 }) { "Use a session name of 1–23 ASCII characters" }
        command("host", json.encodeToString(Host(UUID.randomUUID().toString(), name, String(password))))
    }

    fun join(sessionId: String, password: CharArray): ViceCompanionSnapshot = secret(password) {
        require(ViceInvitation.sessionId(sessionId) == sessionId) { "Enter a canonical session ID" }
        command("join", json.encodeToString(Join(UUID.randomUUID().toString(), sessionId, String(password))))
    }

    fun leave(): ViceCompanionSnapshot = command("leave", json.encodeToString(Leave(UUID.randomUUID().toString())))

    private inline fun secret(password: CharArray, block: () -> ViceCompanionSnapshot): ViceCompanionSnapshot = try {
        require(password.size in 1..16 && password.all { it.code in 32..126 }) { "Use a private password of 1–16 ASCII characters" }
        block()
    } finally { password.fill('\u0000') }

    private fun command(operation: String, body: String): ViceCompanionSnapshot {
        check(!uncertain) { "Refresh console status before another operation" }
        val previous = observed
        check(previous?.availability == "ready") { "A qualified console companion is required" }
        check(previous.canCommand && if (operation == "leave") previous.state in setOf("hosting", "joined") else previous.state == "idle") { "Refresh console status before another operation" }
        return call(operation, body)
    }

    private fun call(operation: String, body: String?): ViceCompanionSnapshot {
        check(!closed && busy.compareAndSet(false, true)) { "Another operation is in progress" }
        try {
            val request = Request.Builder().url("$base/vice/v1/$operation").header("Authorization", "Bearer $bearer")
                .header("Cache-Control", "no-store").apply { if (body != null) post(body.toByteArray(Charsets.UTF_8).toRequestBody("application/json".toMediaType())) }.build()
            val result = http.newCall(request).execute().use { response ->
                if (!response.isSuccessful) throw ViceCompanionFailure(when (response.code) {
                    401 -> "Pairing token rejected. Pair again with the private companion."
                    409 -> "Console state does not permit this request. Refresh status before continuing."
                    503 -> "Console integration unavailable. Check original v0.6, debugger and loader access."
                    else -> "Companion rejected the request. Check that its version is supported."
                })
                val source = requireNotNull(response.body).source()
                require(!source.request(4097)) { "Companion response exceeded its limit" }
                val text = source.readUtf8()
                requireUniqueJsonKeys(text)
                json.decodeFromString<ViceCompanionSnapshot>(text).checked()
            }
            observed = result
            uncertain = result.state == "unknown" || result.operation in setOf("pending", "unknown")
            return result
        } catch (error: Exception) {
            observed = null
            uncertain = true
            throw if (error is ViceCompanionFailure) error else ViceCompanionFailure(when (error) {
                is SSLException -> "TLS verification failed. Check the certificate fingerprint, IP address and validity."
                is java.net.SocketTimeoutException -> "Console request timed out. Refresh status; do not repeat the request."
                else -> "Console result unavailable. Refresh status; do not repeat the request."
            })
        } finally { busy.set(false) }
    }

    override fun close() {
        closed = true
        bearer = ""
        observed = null
        http.dispatcher.cancelAll()
        http.connectionPool.evictAll()
        http.dispatcher.executorService.shutdown()
    }

    @Serializable private data class Host(val requestId: String, val name: String, val password: String)
    @Serializable private data class Join(val requestId: String, val sessionId: String, val password: String)
    @Serializable private data class Leave(val requestId: String)
}
