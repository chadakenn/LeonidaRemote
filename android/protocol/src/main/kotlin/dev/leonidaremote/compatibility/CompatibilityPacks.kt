package dev.leonidaremote.compatibility

import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import java.io.File
import java.nio.ByteBuffer
import java.nio.charset.CodingErrorAction
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import java.security.PublicKey
import java.security.Signature
import java.security.interfaces.RSAPublicKey
import java.util.Base64

/** Only verified, declarative profiles are returned. The signature covers the exact payload bytes. */
class VerifiedCompatibilityPack internal constructor(
    val version: Int,
    val profiles: List<CompatibilityProfile>,
    val keyId: String,
    val digest: String,
)

@Serializable
private data class PackEnvelope(val schemaVersion: Int, val keyId: String, val payload: String, val signature: String)

class CompatibilityPackVerifier(trustedKeys: Map<String, PublicKey>) {
    private val trustedKeys = trustedKeys.toMap()
    fun verify(bytes: ByteArray): VerifiedCompatibilityPack {
        require(bytes.size in 1..MAX_PACK_BYTES) { "Compatibility pack exceeds size limit" }
        val envelopeText = utf8(bytes).also(::requireUniqueJsonKeys)
        val envelope = strict.decodeFromString<PackEnvelope>(envelopeText)
        require(envelope.schemaVersion == 1) { "Unsupported pack envelope schema" }
        require(envelope.keyId.matches(Regex("[A-Za-z0-9._-]{1,64}"))) { "Invalid signing key identifier" }
        val key = trustedKeys[envelope.keyId] as? RSAPublicKey ?: error("Untrusted compatibility signing key")
        require(key.modulus.bitLength() in 2048..8192) { "Unsupported compatibility signing key" }
        val payload = Base64.getDecoder().decode(envelope.payload)
        val signature = Base64.getDecoder().decode(envelope.signature)
        require(payload.size in 1..MAX_PAYLOAD_BYTES && signature.size in 256..1024) { "Invalid signed pack size" }
        val valid = Signature.getInstance("SHA256withRSA").run {
            initVerify(key); update(payload); verify(signature)
        }
        require(valid) { "Compatibility signature verification failed" }
        val body = strict.parseToJsonElement(utf8(payload).also(::requireUniqueJsonKeys)).jsonObject
        require(body.keys == setOf("schemaVersion", "packVersion", "profiles")) { "Unexpected compatibility pack field" }
        val metadata = strict.decodeFromString<PackMetadata>(body.filterKeys { it != "profiles" }.let {
            kotlinx.serialization.json.JsonObject(it).toString()
        })
        require(metadata.schemaVersion == 1 && metadata.packVersion > 0) { "Unsupported pack schema or version" }
        val rows = body.getValue("profiles").jsonArray
        require(rows.size in 1..MAX_PROFILES) { "Invalid profile count" }
        val profiles = rows.map { CompatibilityProfiles.parse(it.toString()) }
        require(profiles.all { it.reviewed }) { "Compatibility pack contains an unreviewed candidate" }
        // Multiple profiles for the same exact original release would make detection ambiguous.
        require(profiles.map { it.loaderSha256 }.distinct().size == profiles.size) { "Ambiguous release fingerprints" }
        require(profiles.map { it.id }.distinct().size == profiles.size) { "Duplicate compatibility profile identifier" }
        return VerifiedCompatibilityPack(metadata.packVersion, profiles, envelope.keyId, digest(bytes))
    }

    companion object {
        const val MAX_PACK_BYTES = 2 * 1024 * 1024
        const val MAX_PAYLOAD_BYTES = 1024 * 1024
        const val MAX_PROFILES = 64
        internal val strict = Json { ignoreUnknownKeys = false; isLenient = false; coerceInputValues = false }
        internal fun utf8(bytes: ByteArray): String = Charsets.UTF_8.newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT).onUnmappableCharacter(CodingErrorAction.REPORT)
            .decode(ByteBuffer.wrap(bytes)).toString()
        internal fun digest(bytes: ByteArray): String = MessageDigest.getInstance("SHA-256").digest(bytes)
            .joinToString("") { "%02x".format(it.toInt() and 255) }
    }
}

@Serializable
private data class PackMetadata(val schemaVersion: Int, val packVersion: Int)

@Serializable
private data class PackIndex(val schemaVersion: Int = 1, val active: String, val previous: String? = null, val highestVersion: Int)

/**
 * Cache first, atomically replace the small index last. A failed/interrupted install leaves the
 * last complete index usable. Every offline load rechecks both the signature and all profiles.
 * No executable file is downloaded or loaded, and no unverified profile is returned to callers.
 */
class CompatibilityPackStore(private val root: File, private val verifier: CompatibilityPackVerifier) {
    private val indexFile get() = File(root, "index.json")

    @Synchronized fun active(): VerifiedCompatibilityPack? {
        val index = index() ?: return null
        return cached(index.active) ?: index.previous?.let(::cached)
    }

    @Synchronized fun previous(): VerifiedCompatibilityPack? = index()?.previous?.let(::cached)

    @Synchronized fun highestVersion(): Int = index()?.highestVersion ?: 0

    @Synchronized fun install(bytes: ByteArray): VerifiedCompatibilityPack {
        val pack = verifier.verify(bytes)
        val old = index()
        require(pack.version > (old?.highestVersion ?: 0)) { "Pack is older than or equal to an installed version" }
        require(root.isDirectory || root.mkdirs()) { "Compatibility cache is unavailable" }
        // Cache bytes are immutable by name; replace a damaged cache only after fresh verification.
        atomicWrite(File(root, "${pack.digest}.json"), bytes)
        val oldActive = old?.active?.takeIf { cached(it) != null } ?: old?.previous?.takeIf { cached(it) != null }
        val next = PackIndex(active = pack.digest, previous = oldActive, highestVersion = pack.version)
        atomicWrite(indexFile, CompatibilityPackVerifier.strict.encodeToString(PackIndex.serializer(), next).toByteArray(Charsets.UTF_8))
        return pack
    }

    @Synchronized fun rollback(): VerifiedCompatibilityPack {
        val old = index() ?: error("No installed compatibility pack")
        val target = old.previous ?: error("No previous compatibility pack")
        val pack = cached(target) ?: error("Previous compatibility pack failed verification")
        val active = cached(old.active)
        require(active == null || pack.version < active.version) { "Previous pack is not an older version" }
        atomicWrite(indexFile, CompatibilityPackVerifier.strict.encodeToString(PackIndex.serializer(),
            old.copy(active = target, previous = null)).toByteArray(Charsets.UTF_8))
        return pack
    }

    private fun index(): PackIndex? {
        if (!indexFile.exists()) return null
        require(indexFile.length() in 1..4096) { "Compatibility cache index is damaged" }
        return CompatibilityPackVerifier.strict.decodeFromString<PackIndex>(
            CompatibilityPackVerifier.utf8(indexFile.readBytes()).also(::requireUniqueJsonKeys)).also {
            require(it.schemaVersion == 1 && it.highestVersion > 0 && validDigest(it.active) &&
                (it.previous == null || validDigest(it.previous))) { "Compatibility cache index is damaged" }
        }
    }

    private fun cached(hash: String): VerifiedCompatibilityPack? = runCatching {
        require(validDigest(hash))
        val file = File(root, "$hash.json")
        require(file.length() in 1..CompatibilityPackVerifier.MAX_PACK_BYTES.toLong())
        verifier.verify(file.readBytes()).also { require(it.digest == hash) { "Compatibility cache integrity failure" } }
    }.getOrNull()

    private fun validDigest(value: String) = value.matches(Regex("[a-f0-9]{64}"))

    private fun atomicWrite(target: File, bytes: ByteArray) {
        val temporary = File.createTempFile("compat-", ".tmp", root)
        try {
            java.io.FileOutputStream(temporary).use { out -> out.write(bytes); out.fd.sync() }
            // Android 8+ and the JVM support atomic rename on the app-private filesystem.
            Files.move(temporary.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
        } finally { temporary.delete() }
    }
}

/** Reject ambiguous duplicate members before a JSON decoder can silently keep the last value. */
internal fun requireUniqueJsonKeys(text: String) {
    var at = 0
    fun whitespace() { while (at < text.length && text[at] in " \t\r\n") at++ }
    fun string(): String {
        require(at < text.length && text[at] == '"') { "Expected JSON string" }
        val start = at++
        while (at < text.length) {
            when (text[at++]) {
                '\\' -> { require(at < text.length); at++ }
                '"' -> return CompatibilityPackVerifier.strict.decodeFromString<String>(text.substring(start, at))
            }
        }
        error("Unterminated JSON string")
    }
    fun value(depth: Int) {
        require(depth <= 64) { "Compatibility JSON is too deeply nested" }
        whitespace(); require(at < text.length) { "Truncated JSON" }
        when (text[at]) {
            '{' -> {
                at++; whitespace()
                val keys = hashSetOf<String>()
                if (at < text.length && text[at] == '}') { at++; return }
                while (true) {
                    whitespace()
                    require(keys.add(string())) { "Duplicate JSON member" }
                    whitespace(); require(at < text.length && text[at++] == ':')
                    value(depth+1); whitespace()
                    require(at < text.length)
                    when (text[at++]) { '}' -> return; ',' -> Unit; else -> error("Invalid JSON object") }
                }
            }
            '[' -> {
                at++; whitespace()
                if (at < text.length && text[at] == ']') { at++; return }
                while (true) {
                    value(depth+1); whitespace(); require(at < text.length)
                    when (text[at++]) { ']' -> return; ',' -> Unit; else -> error("Invalid JSON array") }
                }
            }
            '"' -> { string() }
            else -> {
                val start = at
                while (at < text.length && text[at] !in ",]} \t\r\n") at++
                require(at > start) { "Missing JSON value" }
            }
        }
    }
    value(0); whitespace(); require(at == text.length) { "Trailing JSON data" }
}
