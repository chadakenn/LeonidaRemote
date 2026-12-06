package dev.leonidaremote.compatibility

import dev.leonidaremote.loader.sha256Hex
import kotlinx.serialization.Serializable
import kotlinx.serialization.Required
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import java.io.InputStream

@Serializable
data class ResourceSpec(val id: String, val format: String, val offset: Int, val size: Int, val sha256: String)

@Serializable
data class Capability(val id: String, val status: String, val reason: String = "")

/** Data only. Adapter names select reviewed code already compiled into the APK. */
@Serializable
data class CompatibilityProfile(
    @Required val schemaVersion: Int = 1, val id: String, val release: String,
    val loaderSha256: String, val loaderSize: Int, val loaderVersion: String,
    val archiveSha256: String, val languageSha256: String,
    val reviewed: Boolean = false, val commandAdapter: String = "none",
    val resources: List<ResourceSpec> = emptyList(), val capabilities: List<Capability> = emptyList(),
    val revision: Int = 1,
) {
    fun validate() {
        val hash = Regex("[0-9a-f]{64}")
        val identifier = Regex("[a-z][a-z0-9_.-]{0,95}")
        require(schemaVersion == 1) { "Unsupported compatibility schema" }
        require(revision > 0) { "Invalid compatibility profile revision" }
        require(identifier.matches(id) && release.length in 1..40 && release.none { it.isISOControl() })
        require(loaderVersion.matches(Regex("[0-9]+\\.[0-9]+")))
        require(listOf(loaderSha256, archiveSha256, languageSha256).all { hash.matches(it) })
        require(loaderSize in 4..MAX_LOADER_SIZE)
        require(commandAdapter in setOf("none", "v04b1", "v05-basic", "v06-settings")) { "Unknown compiled command adapter" }
        require(commandAdapter != "v04b1" || loaderSha256 == B1_HASH) { "Command mappings need independent review" }
        require(commandAdapter != "v05-basic" || loaderSha256 == V05_HASH) { "Command mappings need independent review" }
        require(commandAdapter != "v06-settings" || loaderSha256 == V06_HASH) { "Command mappings need independent review" }
        require(resources.size <= 16 && resources.map { it.id }.distinct().size == resources.size)
        resources.forEach {
            require(it.id in setOf("animations", "data", "objects"))
            require(it.format == mapOf("animations" to "LAN1", "data" to "LDT1", "objects" to "LSP1")[it.id])
            require(it.offset >= 0 && it.size >= 32 && it.offset.toLong() + it.size <= loaderSize && hash.matches(it.sha256))
        }
        resources.sortedBy { it.offset }.zipWithNext().forEach { (a,b) -> require(a.offset.toLong() + a.size <= b.offset) }
        require(capabilities.size <= 128 && capabilities.map { it.id }.distinct().size == capabilities.size)
        capabilities.forEach {
            require(identifier.matches(it.id) && it.status in setOf("verified", "experimental", "unsupported", "review_required"))
            require(it.reason.length <= 512)
            require(commandAdapter != "v05-basic" || !it.id.startsWith("command.") ||
                it.status in setOf("unsupported", "review_required") || it.id in V05_COMMANDS) { "Unreviewed v0.5b command" }
            require(commandAdapter != "v06-settings" || !it.id.startsWith("command.") ||
                it.status in setOf("unsupported", "review_required") || it.id in V06_COMMANDS) { "Unreviewed v0.6 command" }
            require(!it.id.startsWith("command.") || commandAdapter != "none" || it.status in setOf("unsupported", "review_required"))
        }
    }

    companion object {
        const val MAX_LOADER_SIZE = 16 * 1024 * 1024
        const val V06_HASH = "c4024da2a8e6e1958fb61c83de31e1427ddce7d9740f81f20db515cd6a8dccf0"
        val V06_COMMANDS = setOf(
            "command.player.no_ragdoll", "command.model", "command.wardrobe",
            "command.vehicle_spawn", "command.object", "command.animation")
        val V05_COMMANDS = setOf("command.player.infinite_health", "command.player.no_ragdoll",
            "command.player.infinite_breath", "command.player.never_wanted", "command.vehicle.god_mode",
            "command.vehicle.no_visual_damage", "command.vehicle.infinite_fuel")
        const val V05_HASH = "7e9e78eef279ffd912852583ba4f0bc6176b4fad316f711b807663427a871338"
        const val B1_HASH = "dd965f19b3da7ae409fa0b73bcfbbe11d144b419355d14400f0da5efde3a88f7"
    }
}

object CompatibilityProfiles {
    private val json = Json { ignoreUnknownKeys = false; isLenient = false }
    fun parse(text: String): CompatibilityProfile {
        require(text.length <= 128 * 1024)
        requireUniqueJsonKeys(text)
        return json.decodeFromString<CompatibilityProfile>(text).also { it.validate() }
    }
    val builtIn: List<CompatibilityProfile> by lazy {
        val input = requireNotNull(javaClass.getResourceAsStream("/compatibility/profiles.json"))
        input.bufferedReader().use { json.decodeFromString<List<CompatibilityProfile>>(it.readText()) }
            .onEach { it.validate(); require(it.reviewed) }
    }
    @Volatile private var installed: List<CompatibilityProfile> = emptyList()
    fun useVerifiedPack(profiles: List<CompatibilityProfile>) {
        profiles.forEach { it.validate(); require(it.reviewed) }
        require(profiles.map { it.loaderSha256 }.distinct().size == profiles.size)
        installed = profiles.toList()
    }
    fun all(): List<CompatibilityProfile> = merge(installed, builtIn)
    internal fun merge(downloaded: List<CompatibilityProfile>, bundled: List<CompatibilityProfile>): List<CompatibilityProfile> =
        (downloaded + bundled).groupBy { it.loaderSha256 }.values.map { profiles -> profiles.maxBy { it.revision } }
    fun detect(hash: String): CompatibilityProfile? = all().singleOrNull { it.loaderSha256 == hash.lowercase() && it.reviewed }
}

/** Single source of feature availability; identity alone never proves a live console session. */
class CapabilityRegistry(val profile: CompatibilityProfile?) {
    fun feature(id: String): Capability = profile?.takeIf { it.reviewed }?.capabilities?.singleOrNull { it.id == id }
        ?: Capability(id, "unsupported", "No reviewed compatibility mapping")
    fun canBrowse(id: String): Boolean = feature(id).status == "verified"
    fun requireCommand(id: String, observedLoaderHash: String) {
        val p = requireNotNull(profile) { "Unknown release; commands blocked" }
        p.validate()
        require(p.reviewed && p.loaderSha256 == observedLoaderHash && p.commandAdapter in setOf("v04b1", "v05-basic", "v06-settings")) { "Unverified command profile" }
        if (p.commandAdapter == "v05-basic") require(id in CompatibilityProfile.V05_COMMANDS) {
            "Command is outside the compiled v0.5b adapter"
        }
        if (p.commandAdapter == "v06-settings") require(id in CompatibilityProfile.V06_COMMANDS) {
            "Command is outside the compiled v0.6 adapter"
        }
        require(feature(id).status in setOf("verified", "experimental")) { "Command unavailable for this release" }
    }
}

/** Bounded input, full fingerprint, then per-resource integrity checks before parsing. */
class VerifiedRelease private constructor(val profile: CompatibilityProfile, private val loader: ByteArray) {
    /** Copies only the user's verified local import; never used for downloaded compatibility data. */
    fun copyLoaderTo(output: java.io.OutputStream) { output.write(loader) }

    fun matchesWindow(offset: Int, size: Int, sha256: String): Boolean =
        offset >= 0 && size > 0 && offset.toLong() + size <= loader.size &&
            sha256Hex(loader.copyOfRange(offset, offset + size)) == sha256
    /** Copies one verified window. Callers avoid cloning the whole loader. */
    fun slice(offset: Int, size: Int): ByteArray {
        require(offset >= 0 && size > 0 && offset.toLong() + size <= loader.size.toLong()) { "Resource window is outside the loader" }
        return loader.copyOfRange(offset, offset + size)
    }
    fun resource(id: String): ByteArray {
        val spec = profile.resources.single { it.id == id }
        val bytes = loader.copyOfRange(spec.offset, spec.offset + spec.size)
        require(sha256Hex(bytes) == spec.sha256) { "Resource integrity mismatch" }
        require(bytes.copyOfRange(0, 4).toString(Charsets.US_ASCII) == spec.format) { "Resource format mismatch" }
        return bytes
    }
    companion object {
        fun read(input: InputStream): VerifiedRelease {
            val bytes = input.readBytesBounded(CompatibilityProfile.MAX_LOADER_SIZE)
            val p = CompatibilityProfiles.detect(sha256Hex(bytes)) ?: error("Unknown or modified original release; no commands enabled")
            require(bytes.size == p.loaderSize && bytes.take(4) == listOf<Byte>(0x7f,0x45,0x4c,0x46))
            return VerifiedRelease(p, bytes)
        }
    }
}

fun InputStream.readBytesBounded(limit: Int): ByteArray {
    val out = java.io.ByteArrayOutputStream()
    val buffer = ByteArray(65536)
    while (true) {
        val count = read(buffer)
        if (count < 0) break
        require(count > 0 && out.size().toLong() + count <= limit) { "File exceeds size limit" }
        out.write(buffer, 0, count)
    }
    return out.toByteArray()
}
