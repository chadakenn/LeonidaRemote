package dev.leonidaremote.research

import dev.leonidaremote.compatibility.*
import dev.leonidaremote.loader.sha256Hex
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Uses the same fingerprint and archive validation as gameplay resource imports. */
class ReleaseZip private constructor(val profile: CompatibilityProfile, val loader: ByteArray,
    val language: ByteArray?, val ignored: List<String>, val archiveSha256: String? = null) {
    val filename: String get() = ReleaseInstallation.filename(profile)
    val exactOriginalArchive: Boolean get() = archiveSha256 == profile.archiveSha256
    fun verify() {
        require(ReleaseInstallation.profile(sha256Hex(loader)) == profile) { "Original loader changed; inspect the ZIP again" }
        require(loader.size == profile.loaderSize) { "Original loader size changed" }
        language?.let { require(sha256Hex(it) == profile.languageSha256) { "Modified language template" } }
    }
    fun save(output: OutputStream) {
        verify()
        ZipOutputStream(output).use { zip ->
            zip.putNextEntry(ZipEntry(filename)); zip.write(loader); zip.closeEntry()
            language?.let { zip.putNextEntry(ZipEntry("language.json")); zip.write(it); zip.closeEntry() }
        }
    }
    companion object {
        fun fromLoader(input: InputStream): ReleaseZip {
            val bytes = input.readBytesBounded(CompatibilityProfile.MAX_LOADER_SIZE)
            val release = VerifiedRelease.read(bytes.inputStream())
            ReleaseInstallation.filename(release.profile)
            release.profile.resources.forEach { release.resource(it.id) }
            return ReleaseZip(release.profile, bytes, null, emptyList()).also { it.verify() }
        }

        fun read(input: InputStream): ReleaseZip {
            val archive = UniversalReleaseImporter.readArchive(input)
            ReleaseInstallation.filename(archive.release.profile)
            archive.release.profile.resources.forEach { archive.release.resource(it.id) }
            return ReleaseZip(archive.release.profile, archive.loader, archive.language, archive.ignored, archive.archiveSha256).also { it.verify() }
        }
    }
}
