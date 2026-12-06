package dev.leonidaremote.compatibility

import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption

data class OriginalReleaseSelection(val release: VerifiedRelease, val source: File)

/** Automatic identity selection. No user-entered version and no filename-based identity. */
class OriginalReleaseStore(private val root: File) {
    private val validatedProfiles = mutableSetOf<CompatibilityProfile>()
    private val selection get() = File(root, "selected.sha256")

    @Synchronized fun current(): OriginalReleaseSelection? {
        if (!selection.isFile) return null
        require(selection.length() == 64L) { "Saved original selection is damaged" }
        val hash = selection.readText(Charsets.US_ASCII)
        require(hash.matches(Regex("[0-9a-f]{64}"))) { "Saved original identity is invalid" }
        val source = File(root, "$hash.original")
        require(source.length() in 4..MAX_SOURCE_BYTES.toLong()) { "Saved original is unavailable" }
        val release = source.inputStream().use { UniversalReleaseImporter.read(it) }
        require(release.profile.loaderSha256 == hash) { "Saved original identity changed" }
        validate(release)
        return OriginalReleaseSelection(release, source)
    }

    @Synchronized fun import(input: InputStream): OriginalReleaseSelection {
        val bytes = input.readBytesBounded(MAX_SOURCE_BYTES)
        val release = UniversalReleaseImporter.read(bytes.inputStream())
        validate(release)
        require(root.isDirectory || root.mkdirs()) { "Cannot save original resources" }
        val target = File(root, "${release.profile.loaderSha256}.original")
        atomicWrite(target, bytes)
        // Select last, so a malformed or interrupted import never replaces the active identity.
        atomicWrite(selection, release.profile.loaderSha256.toByteArray(Charsets.US_ASCII))
        return OriginalReleaseSelection(release, target)
    }

    /**
     * Keep a previously saved v0.4b1 loader beside a newer selection.
     * A phone copy of any other release is ignored so it cannot replace that release's saved archive.
     */
    @Synchronized fun retainLegacyFavoriteSource(legacy: InputStream, keepRelease: String?): OriginalReleaseSelection? {
        if (cachedVersion(FavoriteIdentities.LEGACY_RELEASE) != null) return current()
        val bytes = legacy.readBytesBounded(MAX_SOURCE_BYTES)
        val preview = runCatching { UniversalReleaseImporter.read(bytes.inputStream()) }.getOrNull() ?: return current()
        if (preview.profile.release != FavoriteIdentities.LEGACY_RELEASE) return current()
        import(bytes.inputStream())
        return keepRelease?.let { selectDetectedVersion(it) } ?: current()
    }

    /** A runtime fingerprint may select only an already imported, reverified original. */
    @Synchronized fun selectDetectedVersion(version: String): OriginalReleaseSelection? {
        val selected = cachedVersion(version) ?: return null
        atomicWrite(selection, selected.release.profile.loaderSha256.toByteArray(Charsets.US_ASCII))
        return selected
    }

    @Synchronized fun cachedVersion(version: String): OriginalReleaseSelection? {
        val profile = CompatibilityProfiles.all().singleOrNull { it.release == version && it.reviewed } ?: return null
        val source = File(root, "${profile.loaderSha256}.original")
        if (!source.isFile) return null
        require(source.length() in 4..MAX_SOURCE_BYTES.toLong())
        val release = source.inputStream().use { UniversalReleaseImporter.read(it) }
        require(release.profile.loaderSha256 == profile.loaderSha256)
        validate(release)
        return OriginalReleaseSelection(release, source)
    }

    private fun validate(release: VerifiedRelease) {
        // Every read still verifies the complete original and each resource hash. For the same
        // immutable bytes and profile, semantic parsing is needed once per store instance.
        release.profile.resources.forEach { release.resource(it.id) }
        if (release.profile !in validatedProfiles) {
            release.profile.resources.forEach { resource ->
                if (CapabilityRegistry(release.profile).canBrowse("catalog.${resource.id}")) UniversalCatalog.read(release, resource.id)
            }
            validatedProfiles.add(release.profile)
        }
    }

    private fun atomicWrite(target: File, bytes: ByteArray) {
        val temporary = File.createTempFile("original-", ".tmp", root)
        try {
            FileOutputStream(temporary).use { out -> out.write(bytes); out.fd.sync() }
            Files.move(temporary.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
        } finally { temporary.delete() }
    }

    companion object { const val MAX_SOURCE_BYTES = 32 * 1024 * 1024 }
}
