package dev.leonidaremote.loader

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okio.BufferedSink
import java.io.ByteArrayInputStream
import java.io.InputStream
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URLEncoder
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.isActive

/** Where the ELF bytes live. PS5 storage is preferred once the user picks it. */
enum class ElfResidence {
    PS5_STORAGE,
    PHONE_STORAGE,
}

data class LaunchGate(
    val ps5debugAcknowledged: Boolean = false,
    val storyControllable: Boolean = false,
    val otherPatchesWarningAcknowledged: Boolean = false,
)

data class ManagedPayload(
    val slot: String?,
    val pathFromServer: String?,
    val kind: String?,
    val filename: String,
    val name: String?,
    val version: String?,
    val catalogId: String?,
    val origin: String?,
) {
    /** Identity returned by Payload Manager. Never synthesized from a folder layout. */
    val launchIdentity: String?
        get() = slot?.takeIf { it.isNotBlank() } ?: pathFromServer?.takeIf { it.isNotBlank() }

    val label: String
        get() = name?.takeIf { it.isNotBlank() } ?: filename
}

data class ManagerSelf(
    val id: String?,
    val runningVersion: String?,
    val pendingVersion: String?,
)

data class PayloadInventory(
    val self: ManagerSelf?,
    val items: List<ManagedPayload>,
)

data class ManagerInfo(
    val version: String?,
    val apiLevel: Int?,
    val enabled: Boolean?,
)

data class UploadCheck(
    val fileExists: Boolean,
    val folderExists: Boolean,
    val existingSlot: String?,
    val existingFilename: String?,
    val error: String?,
) {
    val conflicts: Boolean
        get() = fileExists || folderExists || existingSlot != null
}

enum class UploadMode { NEW, REPLACE, KEEP_BOTH }

enum class InstallationReport { COMPLETE, UNVERIFIED, INCOMPLETE }

/** Filename-only preservation is not proof of the uploaded bytes. Failure phrases stay incomplete. */
fun installationReport(notes: List<String>): InstallationReport {
    fun failed(note: String): Boolean {
        val text = note.lowercase()
        return listOf(
            "nothing was", "refused", "could not", "did not", "not assume",
            "not confirmed", "not selected", "install incomplete", "more than one stored",
        ).any { phrase -> phrase in text }
    }
    if (notes.any(::failed)) return InstallationReport.INCOMPLETE
    if (notes.any { "filename match only" in it }) return InstallationReport.UNVERIFIED
    return InstallationReport.COMPLETE
}

data class ByteSource(
    val size: Long,
    val openStream: () -> InputStream,
) {
    companion object {
        fun of(bytes: ByteArray) = ByteSource(bytes.size.toLong()) { ByteArrayInputStream(bytes) }
    }
}

sealed class ManagerCall<out T> {
    data class Ok<T>(val value: T, val httpCode: Int) : ManagerCall<T>()
    data class HttpFailure(val httpCode: Int, val errorCode: String?, val body: String) : ManagerCall<Nothing>()
    data class Transport(val message: String) : ManagerCall<Nothing>()
}

data class LaunchAcceptance(
    val accepted: Boolean,
    val reportedSlot: String?,
    val endpoint: String,
    val body: String,
)

sealed class LoaderOutcome {
    abstract val detail: String

    data class NotSent(override val detail: String) : LoaderOutcome()
    data class NeedsReplace(val existingSlot: String?, override val detail: String) : LoaderOutcome()
    data class Uploaded(
        val verifiedSlot: String?,
        override val detail: String,
    ) : LoaderOutcome()

    /** Manager accepted a launch request. This is not a verified menu. */
    data class RequestAccepted(
        val endpoint: String,
        val identity: String,
        override val detail: String,
    ) : LoaderOutcome()

    data class BytesDelivered(
        val bytesSent: Long,
        val port: Int,
        override val detail: String,
    ) : LoaderOutcome()

    data class Interrupted(
        val bytesSent: Long,
        override val detail: String,
    ) : LoaderOutcome()

    data class Rejected(override val detail: String) : LoaderOutcome()
}

private fun digestHex(bytes: ByteArray): String {
    val digits = "0123456789abcdef"
    return CharArray(bytes.size * 2).also { chars ->
        bytes.forEachIndexed { i, value ->
            val n = value.toInt() and 255
            chars[i * 2] = digits[n ushr 4]; chars[i * 2 + 1] = digits[n and 15]
        }
    }.concatToString()
}

fun sha256Hex(bytes: ByteArray): String {
    val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
    return digestHex(digest)
}

fun sha256Hex(source: ByteSource): String {
    val digest = MessageDigest.getInstance("SHA-256")
    source.openStream().use { input ->
        val buf = ByteArray(8192)
        while (true) {
            val n = input.read(buf)
            if (n < 0) break
            digest.update(buf, 0, n)
        }
    }
    return digestHex(digest.digest())
}

private val parser = Json { ignoreUnknownKeys = true; isLenient = false }

private fun JsonObject.optString(key: String): String? {
    val el = this[key] ?: return null
    val prim = el as? JsonPrimitive ?: return null
    return prim.contentOrNull
}

private fun JsonObject.optBool(key: String): Boolean? =
    (this[key] as? JsonPrimitive)?.booleanOrNull

private fun JsonObject.optInt(key: String): Int? =
    (this[key] as? JsonPrimitive)?.intOrNull

fun parseManagerInfo(text: String): ManagerInfo {
    val obj = parser.parseToJsonElement(text).jsonObject
    if (obj.optBool("ok") == false) {
        throw IllegalArgumentException("Payload Manager info reported ok=false")
    }
    return ManagerInfo(
        version = obj.optString("version"),
        apiLevel = obj.optInt("api"),
        enabled = obj.optBool("enabled"),
    )
}

fun parseUploadCheck(text: String): UploadCheck {
    val obj = parser.parseToJsonElement(text).jsonObject
    val existing = obj["existing"] as? JsonObject
    return UploadCheck(
        fileExists = obj.optBool("file_exists") == true,
        folderExists = obj.optBool("folder_exists") == true,
        existingSlot = existing?.optString("slot"),
        existingFilename = existing?.optString("filename"),
        error = obj.optString("error") ?: obj.optString("message")?.takeIf { obj.optString("status") == "error" },
    )
}

fun parseInventory(text: String): PayloadInventory {
    val obj = parser.parseToJsonElement(text).jsonObject
    val selfObj = obj["self"] as? JsonObject
    val self = selfObj?.let {
        ManagerSelf(
            id = it.optString("id"),
            runningVersion = it.optString("running_version"),
            pendingVersion = it.optString("pending_version")?.takeIf { v -> v.isNotBlank() },
        )
    }
    val items = mutableListOf<ManagedPayload>()
    val seen = mutableSetOf<String>()
    val itemArray = obj["items"] as? JsonArray
    itemArray?.forEach { el ->
        val row = el as? JsonObject ?: return@forEach
        val slot = row.optString("slot")?.takeIf { it.isNotBlank() }
        val path = row.optString("path")?.takeIf { it.isNotBlank() }
        val filename = row.optString("filename")?.takeIf { it.isNotBlank() }
            ?: path?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
            ?: return@forEach
        if (slot == null && path == null) return@forEach
        val payload = ManagedPayload(
            slot = slot,
            pathFromServer = path,
            kind = row.optString("kind"),
            filename = filename,
            name = row.optString("name"),
            version = row.optString("version"),
            catalogId = row.optString("id"),
            origin = row.optString("origin"),
        )
        payload.launchIdentity?.let { id ->
            if (seen.add(id)) items += payload
        }
    }
    fun addPath(path: String, kind: String) {
        if (!seen.add(path)) return
        val filename = path.substringAfterLast('/').ifBlank { return }
        items += ManagedPayload(
            slot = null,
            pathFromServer = path,
            kind = kind,
            filename = filename,
            name = null,
            version = null,
            catalogId = null,
            origin = null,
        )
    }
    (obj["usb"] as? JsonArray)?.forEach { el ->
        val path = (el as? JsonPrimitive)?.contentOrNull ?: return@forEach
        addPath(path, "usb")
    }
    // Older managers only return the payloads array. Those strings are server-supplied.
    if (itemArray == null) {
        (obj["payloads"] as? JsonArray)?.forEach { el ->
            val path = (el as? JsonPrimitive)?.contentOrNull ?: return@forEach
            val kind = if (path.startsWith("/mnt/usb")) "usb" else "legacy"
            addPath(path, kind)
        }
    }
    return PayloadInventory(self = self, items = items)
}

fun parseLaunchBody(body: String, endpoint: String): LaunchAcceptance {
    val trimmed = body.trim()
    if (trimmed == "OK") {
        return LaunchAcceptance(accepted = true, reportedSlot = null, endpoint = endpoint, body = trimmed)
    }
    return try {
        val obj = parser.parseToJsonElement(trimmed).jsonObject
        val ok = obj.optBool("ok")
        LaunchAcceptance(
            accepted = ok == true,
            reportedSlot = obj.optString("slot"),
            endpoint = endpoint,
            body = trimmed,
        )
    } catch (_: Exception) {
        LaunchAcceptance(accepted = false, reportedSlot = null, endpoint = endpoint, body = trimmed.take(180))
    }
}

fun errorCodeOf(body: String): String? = try {
    parser.parseToJsonElement(body).jsonObject.optString("error")
} catch (_: Exception) {
    null
}

fun isPrivateLanHost(host: String): Boolean {
    val h = host.trim().lowercase(Locale.US)
    if (h == "localhost" || h.endsWith(".local")) return true
    val parts = h.split('.')
    if (parts.size != 4) return false
    val nums = parts.map { it.toIntOrNull() ?: return false }
    if (nums.any { it !in 0..255 }) return false
    val (a, b) = nums
    return a == 10 ||
        a == 127 ||
        (a == 192 && b == 168) ||
        (a == 172 && b in 16..31) ||
        (a == 169 && b == 254)
}

fun lanRefusal(host: String, allowPublicLiteral: Boolean): String? {
    val trimmed = host.trim()
    if (trimmed.isEmpty()) return "Enter the PS5 address. Nothing was contacted."
    if (trimmed.any { it.isWhitespace() } || trimmed.contains('/')) {
        return "The address must be a host, not a URL path. Nothing was contacted."
    }
    if (!allowPublicLiteral && !isPrivateLanHost(trimmed) && trimmed.none { it.isLetter() }) {
        return "That address is not a private LAN address. Nothing was contacted. Payloads stay off the public internet."
    }
    return null
}

fun safeElfFilename(name: String): String? {
    val base = name.substringAfterLast('/').substringAfterLast('\\').trim()
    if (base.isEmpty() || base.length > 180) return null
    if (base.contains("..") || base.contains('/') || base.contains('\\')) return null
    val lower = base.lowercase(Locale.US)
    if (!lower.endsWith(".elf") && !lower.endsWith(".bin")) return null
    if (base.any { it.code < 32 || it == '"' }) return null
    return base
}

fun leonidaBlockReason(gate: LaunchGate, explicitConfirm: Boolean, simulator: Boolean): String? {
    if (simulator) return "Simulator mode does not transmit payloads. Nothing was sent."
    if (!explicitConfirm) return "Launch was not confirmed. Nothing was sent."
    if (!gate.ps5debugAcknowledged) {
        return "ps5debug has not been confirmed running. Leonida was not launched."
    }
    if (!gate.storyControllable) {
        return "Story mode control has not been confirmed. Leonida was not launched."
    }
    if (!gate.otherPatchesWarningAcknowledged) {
        return "The other game-patch warning has not been acknowledged. Leonida was not launched."
    }
    return null
}

fun debuggerBlockReason(explicitConfirm: Boolean, simulator: Boolean): String? {
    if (simulator) return "Simulator mode does not transmit payloads. Nothing was sent."
    if (!explicitConfirm) return "Debugger send was not confirmed. Nothing was sent."
    return null
}

interface ManagerApi {
    suspend fun info(baseUrl: String): ManagerCall<ManagerInfo>
    suspend fun versionText(baseUrl: String): ManagerCall<String>
    suspend fun list(baseUrl: String): ManagerCall<PayloadInventory>
    suspend fun check(baseUrl: String, filename: String): ManagerCall<UploadCheck>
    suspend fun upload(
        baseUrl: String,
        filename: String,
        mode: UploadMode,
        source: ByteSource,
        onProgress: (sent: Long, total: Long) -> Unit,
    ): ManagerCall<String>

    suspend fun launchV1(baseUrl: String, slot: String): ManagerCall<LaunchAcceptance>
    suspend fun launchUi(baseUrl: String, identity: String): ManagerCall<LaunchAcceptance>
}

fun newManagerClient(): OkHttpClient = OkHttpClient.Builder()
    .proxy(java.net.Proxy.NO_PROXY)
    .connectTimeout(4, TimeUnit.SECONDS)
    .readTimeout(30, TimeUnit.SECONDS)
    .writeTimeout(120, TimeUnit.SECONDS)
    .followRedirects(false)
    .followSslRedirects(false)
    .retryOnConnectionFailure(false)
    .build()

class HttpManagerApi(private val client: OkHttpClient) : ManagerApi {
    override suspend fun info(baseUrl: String): ManagerCall<ManagerInfo> =
        get(baseUrl, "/api/v1/info") { parseManagerInfo(it) }

    override suspend fun versionText(baseUrl: String): ManagerCall<String> =
        get(baseUrl, "/version") { body ->
            val trimmed = body.trim()
            if (trimmed.isEmpty() || trimmed.length > 80 || trimmed.contains('\n') || trimmed.startsWith("{")) {
                throw IllegalArgumentException("Unrecognized version text")
            }
            trimmed
        }

    override suspend fun list(baseUrl: String): ManagerCall<PayloadInventory> =
        get(baseUrl, "/list_payloads") { parseInventory(it) }

    override suspend fun check(baseUrl: String, filename: String): ManagerCall<UploadCheck> {
        val q = URLEncoder.encode(filename, Charsets.UTF_8.name())
        return get(baseUrl, "/manage:check?filename=$q") { parseUploadCheck(it) }
    }

    override suspend fun upload(
        baseUrl: String,
        filename: String,
        mode: UploadMode,
        source: ByteSource,
        onProgress: (sent: Long, total: Long) -> Unit,
    ): ManagerCall<String> {
        val modeName = when (mode) {
            UploadMode.NEW -> "new"
            UploadMode.REPLACE -> "replace"
            UploadMode.KEEP_BOTH -> "keep_both"
        }
        val path = "/manage:upload?filename=${URLEncoder.encode(filename, Charsets.UTF_8.name())}" +
            "&mode=${URLEncoder.encode(modeName, Charsets.UTF_8.name())}"
        val body = object : RequestBody() {
            override fun contentType() = "application/octet-stream".toMediaType()
            override fun contentLength() = source.size
            override fun writeTo(sink: BufferedSink) {
                source.openStream().use { input ->
                    val buf = ByteArray(8192)
                    var sent = 0L
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        sink.write(buf, 0, n)
                        sent += n
                        onProgress(sent, source.size)
                    }
                }
            }
        }
        return call(baseUrl, path, body, marker = true) { it.trim() }
    }

    override suspend fun launchV1(baseUrl: String, slot: String): ManagerCall<LaunchAcceptance> {
        val q = URLEncoder.encode(slot, Charsets.UTF_8.name())
        val path = "/api/v1/launch?slot=$q"
        val empty = ByteArray(0).toRequestBody(null)
        return call(baseUrl, path, empty, marker = true) { parseLaunchBody(it, "api/v1/launch") }
    }

    override suspend fun launchUi(baseUrl: String, identity: String): ManagerCall<LaunchAcceptance> {
        val path = "/loadpayload:" + encodePathIdentity(identity)
        val empty = ByteArray(0).toRequestBody(null)
        return call(baseUrl, path, empty, marker = true) { parseLaunchBody(it, "loadpayload") }
    }

    private fun <T> get(baseUrl: String, path: String, decode: (String) -> T): ManagerCall<T> =
        call(baseUrl, path, body = null, marker = false, decode = decode)

    private fun <T> call(
        baseUrl: String,
        path: String,
        body: RequestBody?,
        marker: Boolean,
        decode: (String) -> T,
    ): ManagerCall<T> {
        val root = baseUrl.trimEnd('/')
        val builder = Request.Builder().url(root + path).header("Accept", "*/*").header("Connection", "close")
        if (marker) builder.header("X-PLDMGR-Request", "1")
        if (body == null) builder.get() else builder.post(body)
        val request = builder.build()
        // A stale keep-alive socket can be aborted by the console. Only retry GETs.
        // Uploads and launch POSTs are never automatically repeated.
        val attempts = if (body == null) 2 else 1
        for (attempt in 0 until attempts) {
            try {
            return client.newCall(request).execute().use { response ->
                val text = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    ManagerCall.HttpFailure(response.code, errorCodeOf(text), text.take(400))
                } else {
                    try {
                        ManagerCall.Ok(decode(text), response.code)
                    } catch (e: Exception) {
                        ManagerCall.Transport(e.message ?: "Unreadable Payload Manager response")
                    }
                }
            }
            } catch (e: java.io.IOException) {
                if (attempt + 1 == attempts) return ManagerCall.Transport(e.message ?: "Payload Manager did not answer")
            } catch (e: Exception) {
                return ManagerCall.Transport(e.message ?: "Payload Manager did not answer")
            }
        }
        return ManagerCall.Transport("Payload Manager did not answer")
    }
}

fun encodePathIdentity(identity: String): String {
    val out = StringBuilder()
    identity.forEach { ch ->
        if (ch == '/') out.append(ch)
        else out.append(URLEncoder.encode(ch.toString(), Charsets.UTF_8.name()).replace("+", "%20"))
    }
    return out.toString()
}

interface DirectSender {
    suspend fun send(
        host: String,
        port: Int,
        source: ByteSource,
        onProgress: (sent: Long, total: Long) -> Unit,
    ): DirectSendResult
}

sealed class DirectSendResult {
    data class Completed(val bytesSent: Long) : DirectSendResult()
    data class Interrupted(val bytesSent: Long, val message: String) : DirectSendResult()
}

class SocketDirectSender : DirectSender {
    override suspend fun send(
        host: String,
        port: Int,
        source: ByteSource,
        onProgress: (sent: Long, total: Long) -> Unit,
    ): DirectSendResult {
        val socket = Socket()
        var sent = 0L
        return try {
            socket.connect(InetSocketAddress(host, port), 5_000)
            val output = socket.getOutputStream()
            source.openStream().use { input ->
                val buf = ByteArray(8192)
                while (true) {
                    if (!coroutineContext.isActive) {
                        return DirectSendResult.Interrupted(sent, "Cancelled")
                    }
                    val n = input.read(buf)
                    if (n < 0) break
                    output.write(buf, 0, n)
                    sent += n
                    onProgress(sent, source.size)
                }
                output.flush()
                runCatching { socket.shutdownOutput() }
            }
            if (sent == source.size) DirectSendResult.Completed(sent)
            else DirectSendResult.Interrupted(sent, "Short write")
        } catch (e: Exception) {
            DirectSendResult.Interrupted(sent, e.message ?: "Transfer stopped")
        } finally {
            runCatching { socket.close() }
        }
    }
}

class LoaderCoordinator(
    private val api: ManagerApi,
    private val direct: DirectSender,
    private val gate: () -> LaunchGate,
    private val simulator: () -> Boolean,
    private val allowPublicLiteral: () -> Boolean = { false },
) {
    private val phoneResendRequired = AtomicBoolean(false)
    private val debuggerResendRequired = AtomicBoolean(false)

    fun phoneResendPending(): Boolean = phoneResendRequired.get()

    suspend fun listStored(host: String, managerPort: Int): LoaderOutcome {
        val block = lanRefusal(host, allowPublicLiteral())
        if (block != null) return LoaderOutcome.NotSent(block)
        if (simulator()) {
            return LoaderOutcome.NotSent("Simulator mode does not contact Payload Manager.")
        }
        return when (val call = api.list(base(host, managerPort))) {
            is ManagerCall.Ok -> Listed(call.value)
            is ManagerCall.HttpFailure -> LoaderOutcome.Rejected(
                "Payload Manager refused the list (HTTP ${call.httpCode}). ${call.errorCode ?: call.body}",
            )
            is ManagerCall.Transport -> LoaderOutcome.Rejected(
                "Payload Manager did not answer on port $managerPort. ${call.message} The ELF loader on 9021 was not used.",
            )
        }
    }

    data class Listed(val inventory: PayloadInventory) : LoaderOutcome() {
        override val detail: String = "Payload Manager returned ${inventory.items.size} entr${if (inventory.items.size == 1) "y" else "ies"}."
    }

    suspend fun probe(host: String, managerPort: Int): ProbeSnapshot {
        val block = lanRefusal(host, allowPublicLiteral())
        if (block != null) return ProbeSnapshot(false, null, null, null, block)
        if (simulator()) {
            return ProbeSnapshot(false, null, null, null, "Simulator mode does not contact Payload Manager.")
        }
        val base = base(host, managerPort)
        return when (val info = api.info(base)) {
            is ManagerCall.Ok -> ProbeSnapshot(
                detected = true,
                version = info.value.version,
                apiLevel = info.value.apiLevel,
                apiEnabled = info.value.enabled,
                detail = buildString {
                    append("Payload Manager answered /api/v1/info")
                    info.value.version?.let { append(" · version $it") }
                    info.value.apiLevel?.let { append(" · API level $it") }
                    if (info.value.enabled == false) append(" · /api/v1 actions are disabled in its settings")
                    append(". This is not proof a game or elfldr is running.")
                },
            )
            else -> when (val version = api.versionText(base)) {
                is ManagerCall.Ok -> ProbeSnapshot(
                    detected = true,
                    version = version.value,
                    apiLevel = null,
                    apiEnabled = null,
                    detail = "An older Payload Manager answered /version (${version.value}). /api/v1/info was not available. Launch will use the manager UI endpoint, not a guessed file path.",
                )
                else -> when (val list = api.list(base)) {
                    is ManagerCall.Ok -> ProbeSnapshot(
                        detected = true,
                        version = list.value.self?.runningVersion,
                        apiLevel = null,
                        apiEnabled = null,
                        detail = "Payload Manager listed payloads but did not report /api/v1/info. Its version string was not available.",
                    )
                    is ManagerCall.Transport -> ProbeSnapshot(
                        detected = false,
                        version = null,
                        apiLevel = null,
                        apiEnabled = null,
                        detail = "Payload Manager is not reachable on port $managerPort. Start it and keep elfldr running on port 9021. This app cannot bypass either one. ${list.message}",
                    )
                    is ManagerCall.HttpFailure -> ProbeSnapshot(
                        detected = false,
                        version = null,
                        apiLevel = null,
                        apiEnabled = null,
                        detail = "Port $managerPort answered HTTP ${list.httpCode} but it does not look like Payload Manager. Nothing was launched.",
                    )
                }
            }
        }
    }

    /** Verified original storage only. Broad manager component collisions must use keep_both, never NEW. */
    suspend fun uploadLeonida(host: String, managerPort: Int, filename: String, source: ByteSource,
        previousSlots: Set<String>, replacement: ManagedPayload? = null,
        onProgress: (Long, Long) -> Unit): Pair<LoaderOutcome, PayloadInventory?> {
        lanRefusal(host, allowPublicLiteral())?.let { return LoaderOutcome.NotSent(it) to null }
        if (simulator()) return LoaderOutcome.NotSent("Simulator mode does not upload payloads.") to null
        val bytes = source.openStream().use { input ->
            val out = java.io.ByteArrayOutputStream()
            val buffer = ByteArray(65536)
            while (true) {
                val n = input.read(buffer)
                if (n < 0) break
                require(out.size().toLong() + n <= dev.leonidaremote.compatibility.CompatibilityProfile.MAX_LOADER_SIZE) { "Loader exceeds size limit" }
                out.write(buffer, 0, n)
            }
            out.toByteArray()
        }
        val profile = dev.leonidaremote.research.ReleaseInstallation.profile(sha256Hex(bytes))
        if (profile == null || bytes.size != profile.loaderSize || source.size != bytes.size.toLong() || filename != dev.leonidaremote.research.ReleaseInstallation.filename(profile))
            return LoaderOutcome.NotSent("Original loader fingerprint or filename mismatch. Nothing uploaded.") to null
        if (replacement != null) {
            if (replacement.slot == null || replacement.slot !in previousSlots || !replacement.filename.equals(filename, true))
                return LoaderOutcome.NotSent("Replacement target was not confirmed for this release. Choose Keep both.") to null
            val check = api.check(base(host, managerPort), filename)
            if (check !is ManagerCall.Ok || check.value.existingSlot != replacement.slot ||
                check.value.existingFilename?.equals(filename, true) != true)
                return LoaderOutcome.NotSent("Manager replacement target changed or refers to another version. Choose Keep both; nothing overwritten.") to null
        }
        return upload(host, managerPort, filename, ByteSource.of(bytes),
            if (replacement == null) UploadMode.KEEP_BOTH else UploadMode.REPLACE, previousSlots, onProgress)
    }

    suspend fun upload(
        host: String,
        managerPort: Int,
        filename: String,
        source: ByteSource,
        mode: UploadMode,
        previousSlots: Set<String>,
        onProgress: (Long, Long) -> Unit,
    ): Pair<LoaderOutcome, PayloadInventory?> {
        val safe = safeElfFilename(filename)
            ?: return LoaderOutcome.NotSent("Only a .elf or .bin filename can be uploaded. Nothing was sent.") to null
        lanRefusal(host, allowPublicLiteral())?.let { return LoaderOutcome.NotSent(it) to null }
        if (simulator()) {
            return LoaderOutcome.NotSent("Simulator mode does not upload payloads. Nothing was sent.") to null
        }
        val base = base(host, managerPort)
        if (mode == UploadMode.NEW) {
            when (val check = api.check(base, safe)) {
                is ManagerCall.Ok -> if (check.value.conflicts) {
                    return LoaderOutcome.NeedsReplace(
                        check.value.existingSlot,
                        "Payload Manager already has ${check.value.existingFilename ?: safe}. Nothing was overwritten. Choose replace or keep both.",
                    ) to null
                }
                is ManagerCall.HttpFailure -> return LoaderOutcome.Rejected(
                    "Upload check failed (HTTP ${check.httpCode}). Nothing was uploaded.",
                ) to null
                is ManagerCall.Transport -> return LoaderOutcome.Rejected(
                    "Payload Manager did not answer the upload check. Nothing was uploaded.",
                ) to null
            }
        }
        when (val up = api.upload(base, safe, mode, source, onProgress)) {
            is ManagerCall.Ok -> Unit
            is ManagerCall.HttpFailure -> return LoaderOutcome.Rejected(
                "Upload was refused (HTTP ${up.httpCode}). ${up.body.take(160)} The list was not changed by this app.",
            ) to null
            is ManagerCall.Transport -> return LoaderOutcome.Rejected(
                "Upload did not finish. ${up.message} Do not assume the file was stored.",
            ) to null
        }
        val inventory = when (val listed = api.list(base)) {
            is ManagerCall.Ok -> listed.value
            else -> return LoaderOutcome.Uploaded(
                verifiedSlot = null,
                detail = "The manager accepted the upload bytes, but the refreshed list could not be read. Nothing was selected.",
            ) to null
        }
        val matches = inventory.items.filter { it.slot != null && it.filename.equals(safe, ignoreCase = true) }
        val fresh = matches.filter { it.slot !in previousSlots }
        // A single unrelated new slot, or a same-name file that was already stored, is not confirmation of these bytes.
        val verified = when (mode) {
            UploadMode.REPLACE -> when {
                fresh.size == 1 && matches.size == 1 -> fresh.first().slot
                fresh.isEmpty() && matches.size == 1 -> matches.first().slot
                else -> null
            }
            else -> if (fresh.size == 1 && matches.size == 1) fresh.first().slot else null
        }
        val detail = if (verified != null) {
            "Upload stored. Payload Manager reports slot $verified. The ELF was not launched."
        } else {
            "Upload was accepted, but the refreshed list did not identify exactly one new slot for $safe. Nothing was selected and nothing was launched."
        }
        return LoaderOutcome.Uploaded(verified, detail) to inventory
    }

    suspend fun launchStored(
        host: String,
        managerPort: Int,
        payload: ManagedPayload,
        explicitConfirm: Boolean,
        apiLevel: Int?,
        apiEnabled: Boolean?,
        requireStoryMode: Boolean = true,
    ): LoaderOutcome {
        val blocked = if (requireStoryMode) {
            leonidaBlockReason(gate(), explicitConfirm, simulator())
        } else {
            debuggerBlockReason(explicitConfirm, simulator())
        }
        blocked?.let { return LoaderOutcome.NotSent(it) }
        lanRefusal(host, allowPublicLiteral())?.let { return LoaderOutcome.NotSent(it) }
        val identity = payload.launchIdentity
            ?: return LoaderOutcome.NotSent("That entry has no slot or path from Payload Manager. Nothing was sent.")
        if (isManagerSelf(payload)) {
            return LoaderOutcome.NotSent("Payload Manager itself is not launched by this app. Nothing was sent.")
        }
        if (payload.slot == null && payload.pathFromServer == null) {
            return LoaderOutcome.NotSent("That entry has no identity from Payload Manager. Nothing was sent.")
        }
        val base = base(host, managerPort)
        val useV1 = apiLevel != null && apiLevel >= 1 && apiEnabled != false && payload.slot != null
        if (useV1) {
            when (val call = api.launchV1(base, payload.slot!!)) {
                is ManagerCall.Ok -> return if (call.value.accepted) accepted("api/v1/launch", payload.slot) else {
                    LoaderOutcome.Rejected(
                        "Payload Manager answered /api/v1/launch but did not accept it. Port 9021 was not used. ${call.value.body.take(160)}",
                    )
                }
                is ManagerCall.HttpFailure -> {
                    val missing = call.httpCode == 404 || call.errorCode == "not_found"
                    if (!missing) {
                        return LoaderOutcome.Rejected(
                            "Launch was not accepted (HTTP ${call.httpCode}, ${call.errorCode ?: "error"}). Port 9021 was not used.",
                        )
                    }
                    // The v1 route is absent, so the manager did not start the ELF.
                }
                is ManagerCall.Transport -> return LoaderOutcome.Rejected(
                    "No confirmation from /api/v1/launch (${call.message}). Port 9021 was not used.",
                )
            }
        }
        return when (val call = api.launchUi(base, identity)) {
            is ManagerCall.Ok -> if (call.value.accepted) {
                accepted("loadpayload", identity)
            } else {
                LoaderOutcome.Rejected(
                    "Payload Manager did not accept the launch. Port 9021 was not used. ${call.value.body.take(160)}",
                )
            }
            is ManagerCall.HttpFailure -> LoaderOutcome.Rejected(
                "Launch was not accepted (HTTP ${call.httpCode}). Port 9021 was not used.",
            )
            is ManagerCall.Transport -> LoaderOutcome.Rejected(
                "No confirmation from Payload Manager (${call.message}). Port 9021 was not used.",
            )
        }
    }

    suspend fun sendPhoneElf(
        host: String,
        loaderPort: Int,
        source: ByteSource,
        explicitConfirm: Boolean,
        acknowledgeResend: Boolean,
        onProgress: (Long, Long) -> Unit,
    ): LoaderOutcome = sendRaw(
        host, loaderPort, source, explicitConfirm, acknowledgeResend, onProgress,
        leonida = true,
        resendFlag = phoneResendRequired,
    )

    suspend fun sendDebuggerElf(
        host: String,
        loaderPort: Int,
        source: ByteSource,
        explicitConfirm: Boolean,
        acknowledgeResend: Boolean,
        onProgress: (Long, Long) -> Unit,
    ): LoaderOutcome {
        debuggerBlockReason(explicitConfirm, simulator())?.let {
            return LoaderOutcome.NotSent(it)
        }
        return sendRaw(
            host, loaderPort, source, explicitConfirm = true, acknowledgeResend, onProgress,
            leonida = false,
            resendFlag = debuggerResendRequired,
        )
    }

    private suspend fun sendRaw(
        host: String,
        loaderPort: Int,
        source: ByteSource,
        explicitConfirm: Boolean,
        acknowledgeResend: Boolean,
        onProgress: (Long, Long) -> Unit,
        leonida: Boolean,
        resendFlag: AtomicBoolean,
    ): LoaderOutcome {
        if (leonida) {
            leonidaBlockReason(gate(), explicitConfirm, simulator())?.let { return LoaderOutcome.NotSent(it) }
        } else if (simulator()) {
            return LoaderOutcome.NotSent("Simulator mode does not transmit payloads. Nothing was sent.")
        }
        lanRefusal(host, allowPublicLiteral())?.let { return LoaderOutcome.NotSent(it) }
        if (loaderPort !in 1..65535) return LoaderOutcome.NotSent("Loader port is invalid. Nothing was sent.")
        if (source.size <= 0L) return LoaderOutcome.NotSent("The file is empty. Nothing was sent.")
        if (source.size > MAX_ELF_BYTES) {
            return LoaderOutcome.NotSent("The file is larger than ${MAX_ELF_BYTES / (1024 * 1024)} MB. Nothing was sent.")
        }
        if (resendFlag.get() && !acknowledgeResend) {
            return LoaderOutcome.NotSent(
                "A transfer already wrote bytes this session. Confirm a second send explicitly. Nothing was sent.",
            )
        }
        return when (val result = direct.send(host, loaderPort, source, onProgress)) {
            is DirectSendResult.Completed -> {
                resendFlag.set(true)
                LoaderOutcome.BytesDelivered(
                    result.bytesSent,
                    loaderPort,
                    "Sent ${result.bytesSent} bytes to port $loaderPort. The loader did not report that a menu loaded. Do not treat this as Leonida being ready.",
                )
            }
            is DirectSendResult.Interrupted -> {
                if (result.bytesSent > 0L) resendFlag.set(true)
                LoaderOutcome.Interrupted(
                    result.bytesSent,
                    "Transfer stopped after ${result.bytesSent} bytes (${result.message}). It was not retried and port 8084 was not used as a fallback.",
                )
            }
        }
    }

    private fun accepted(endpoint: String, identity: String) = LoaderOutcome.RequestAccepted(
        endpoint = endpoint,
        identity = identity,
        detail = "Payload Manager accepted the launch on $endpoint for $identity. " +
            "That only means the request was accepted. It is not the Leonida menu-loaded notice, and the ELF was not copied from this phone.",
    )

    private fun base(host: String, port: Int) = "http://${host.trim()}:$port"

    companion object {
        const val MAX_ELF_BYTES = 128L * 1024L * 1024L
    }
}

data class ProbeSnapshot(
    val detected: Boolean,
    val version: String?,
    val apiLevel: Int?,
    val apiEnabled: Boolean?,
    val detail: String,
)
