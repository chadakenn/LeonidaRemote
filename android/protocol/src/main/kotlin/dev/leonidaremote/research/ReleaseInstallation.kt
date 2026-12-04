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
    fun select(profile: CompatibilityProfile?, items: List<ManagedPayload>, @Suppress("UNUSED_PARAMETER") previous: String?): ManagedPayload? {
        // A remembered slot must not choose among duplicate filenames. Payload Manager does not return content hashes.
        return choices(profile, items).singleOrNull()
    }
    fun launchRefusal(hash: String?, runningVersion: String?): String? {
        if (runningVersion != null) return "Leonida $runningVersion is already identified. Nothing was launched again."
        return if (profile(hash) == null) "Import a verified supported original before launching Leonida. Nothing was sent." else null
    }
    data class Result(val inventory: PayloadInventory, val selected: ManagedPayload?, val uploaded: Boolean, val detail: String)
    /** Default is non-destructive. Replacement is restricted to the explicitly confirmed same release. */
    suspend fun install(pkg: ReleaseZip, previous: String?, list: suspend () -> PayloadInventory,
        mode: UploadMode = UploadMode.KEEP_BOTH, replaceConfirmed: Boolean = false,
        upload: suspend (String, ByteSource, Set<String>, ManagedPayload?) -> Pair<LoaderOutcome, PayloadInventory?>): Result {
        pkg.verify()
        require(mode == UploadMode.KEEP_BOTH || (mode == UploadMode.REPLACE && replaceConfirmed)) {
            "Replacement requires explicit confirmation. Choose Keep both to preserve existing loaders."
        }
        val old = list()
        val existing = old.items.filter { it.filename.equals(pkg.filename, true) }
        if (mode == UploadMode.KEEP_BOTH && existing.isNotEmpty()) {
            val chosen = select(pkg.profile, old.items, previous)
            require(existing.size == 1 && chosen != null) {
                "More than one stored ${pkg.filename} was found. Nothing was selected or uploaded."
            }
            return Result(old, chosen, false,
                "Existing ${pkg.profile.release} loader preserved. Stored content hash is not available from Payload Manager; filename match only.")
        }
        val target = if (mode == UploadMode.REPLACE) existing.singleOrNull()?.takeIf { it.slot != null }
            ?: error("No unique stored ${pkg.filename} can be replaced. Choose Keep both; other versions will be preserved.") else null
        val slots = old.items.mapNotNull { it.slot }.toSet()
        pkg.verify()
        val (outcome, fresh) = upload(pkg.filename, ByteSource.of(pkg.loader.copyOf()), slots, target)
        val uploaded = outcome as? LoaderOutcome.Uploaded
        val stored = fresh?.items?.singleOrNull { it.slot != null && it.slot == uploaded?.verifiedSlot &&
            (it.slot !in slots || it.slot == target?.slot) && it.filename.equals(pkg.filename, true) }
        require(stored != null && fresh != null) {
            "Loader storage not confirmed. ${outcome.detail} Check Payload Manager before retrying."
        }
        require(old.items.filter { target == null || it.launchIdentity != target.launchIdentity }.all { prior ->
            fresh.items.any { it.launchIdentity == prior.launchIdentity && it.filename == prior.filename }
        }) { "The refreshed list did not confirm preservation of older payloads. Nothing selected; check Payload Manager before retrying." }
        return Result(fresh, stored, true, "Leonida ${pkg.profile.release} / Loader ${pkg.profile.loaderVersion} stored and matching entry confirmed. " +
            (if (target == null) "Older loaders preserved. " else "Confirmed matching-version replacement completed. ") + "Nothing launched.")
    }
}
