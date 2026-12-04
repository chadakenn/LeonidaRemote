package dev.leonidaremote.research

import dev.leonidaremote.compatibility.*
import dev.leonidaremote.loader.*

/** Storage/launch support is independent of a release's gameplay command adapter. */
object ReleaseInstallation {
    private val releaseName = Regex("v[0-9]+\\.[0-9]+[a-z]?[0-9]*")
    fun profile(hash: String?): CompatibilityProfile? = hash?.let { CompatibilityProfiles.detect(it) }
        ?.takeIf { it.release.matches(releaseName) }
    fun filename(profile: CompatibilityProfile): String {
        profile.validate()
        require(profile.reviewed && this.profile(profile.loaderSha256) == profile) { "Unsupported original installation profile" }
        require(profile.release.matches(releaseName)) { "Original filename convention needs review" }
        return "LeonidaLoader_${profile.release}.elf"
    }
    fun storedName(name: String): Boolean = CompatibilityProfiles.all().any {
        runCatching { filename(it).equals(name, true) }.getOrDefault(false)
    }
    fun choices(profile: CompatibilityProfile?, items: List<ManagedPayload>): List<ManagedPayload> =
        if (profile == null) emptyList() else items.filter { it.launchIdentity != null && it.filename.equals(filename(profile), true) }
    fun select(profile: CompatibilityProfile?, items: List<ManagedPayload>, previous: String?): ManagedPayload? {
        val matching = choices(profile, items)
        return matching.singleOrNull() ?: matching.singleOrNull { it.launchIdentity == previous }
    }
    fun launchRefusal(hash: String?, runningVersion: String?): String? {
        if (runningVersion != null) return "Leonida $runningVersion is already identified. Nothing was launched again."
        return if (profile(hash) == null) "Import a verified supported original before launching Leonida. Nothing was sent." else null
    }
    data class Result(val inventory: PayloadInventory, val selected: ManagedPayload?, val uploaded: Boolean, val detail: String)
    /** All byte checks precede any network operation. Never replaces a stored payload or launches it. */
    suspend fun install(pkg: ReleaseZip, previous: String?, list: suspend () -> PayloadInventory,
        upload: suspend (String, ByteSource, Set<String>) -> Pair<LoaderOutcome, PayloadInventory?>): Result {
        pkg.verify()
        val old = list()
        if (old.items.any { it.filename.equals(pkg.filename, true) }) return Result(old, select(pkg.profile, old.items, previous), false,
            "Existing ${pkg.profile.release} loader preserved. Stored content hash is not available from Payload Manager; filename match only.")
        val slots = old.items.mapNotNull { it.slot }.toSet()
        pkg.verify()
        val (outcome, fresh) = upload(pkg.filename, ByteSource.of(pkg.loader.copyOf()), slots)
        val uploaded = outcome as? LoaderOutcome.Uploaded
        val stored = fresh?.items?.singleOrNull { it.slot != null && it.slot == uploaded?.verifiedSlot &&
            it.slot !in slots && it.filename.equals(pkg.filename, true) }
        require(stored != null && fresh != null) {
            "Loader storage not confirmed. ${outcome.detail} Check Payload Manager before retrying."
        }
        return Result(fresh, stored, true, "Leonida ${pkg.profile.release} / Loader ${pkg.profile.loaderVersion} stored; new manager entry confirmed. Nothing launched.")
    }
}
