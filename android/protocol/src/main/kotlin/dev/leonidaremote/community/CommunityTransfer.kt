package dev.leonidaremote.community

import dev.leonidaremote.loader.sha256Hex
import java.io.ByteArrayInputStream
import java.util.UUID

/** File-only FTP boundary for installing a reviewed community XML file. */
interface CommunityRemoteFiles {
    fun ensureDirectory(path: String)
    data class Entry(val name: String, val regularFile: Boolean)
    /** Includes every direct child so directories and symbolic links also reserve names. */
    fun listEntries(path: String): List<Entry>
    fun store(path: String, name: String, bytes: ByteArray): Boolean
    fun read(path: String, name: String, maximumBytes: Int): ByteArray?
    fun rename(path: String, from: String, to: String): Boolean
    fun delete(path: String, name: String): Boolean
}

enum class CommunityTransferStatus { INSTALLED, ALREADY_INSTALLED }
data class CommunityTransferResult(val status: CommunityTransferStatus, val path: String, val sha256: String)

/**
 * Installs only XML documented by the original v0.6 XML_COMMUNITY.md contract.
 * Remote files are content-addressed and existing paths are never overwritten.
 */
object CommunityTransfer {
    fun install(bytes: ByteArray, expectedHash: String, expectedKind: CommunityKind,
                remote: CommunityRemoteFiles, stagingToken: String = UUID.randomUUID().toString().replace("-", "")):
        CommunityTransferResult {
        require(expectedHash.matches(Regex("[0-9a-f]{64}"))) { "Invalid saved XML identity" }
        require(bytes.size in 1..CommunityXml.MAX_BYTES) { "Community XML exceeds the supported size" }
        require(sha256Hex(bytes) == expectedHash) { "Saved XML hash changed; transfer refused" }
        val preview = CommunityXml.read(ByteArrayInputStream(bytes))
        require(preview.kind == expectedKind && preview.sha256 == expectedHash) { "Saved XML type or hash changed; transfer refused" }
        require(stagingToken.matches(Regex("[0-9a-f]{32}"))) { "Invalid transfer staging identity" }

        val directory = "/data/leonida/xml/${expectedKind.directory}"
        remote.ensureDirectory(directory)
        val base = "LR-${expectedHash.take(16)}"
        val listing = remote.listEntries(directory)
        require(listing.map { it.name }.distinct().size == listing.size) { "Ambiguous destination listing; no file was changed" }
        val entries = listing.associateBy { it.name }
        var target: String? = null
        var suffix = 0
        while (suffix <= 9999) {
            val candidate = "$base${if (suffix == 0) "" else "-$suffix"}.xml"
            val entry = entries[candidate]
            if (entry == null) { target = candidate; break }
            val existing = if (entry.regularFile) remote.read(directory, candidate, CommunityXml.MAX_BYTES) else null
            if (existing != null && existing.contentEquals(bytes) && sha256Hex(existing) == expectedHash) {
                return CommunityTransferResult(CommunityTransferStatus.ALREADY_INSTALLED, "$directory/$candidate", expectedHash)
            }
            suffix++
        }
        require(entries.keys.count { it.endsWith(".xml", ignoreCase = true) && !it.startsWith('.') } < 200) {
            "The original menu's 200-file folder limit is reached; existing files were preserved"
        }
        val finalName = requireNotNull(target) { "No unused destination filename is available; existing files were preserved" }
        val stage = ".leonidaremote-$stagingToken.tmp"
        require(stage !in entries) { "A staging filename already exists; transfer was not started" }

        var staged = true
        try {
            require(remote.store(directory, stage, bytes)) { "XML staging upload failed; check the console before retrying" }
            val readback = remote.read(directory, stage, CommunityXml.MAX_BYTES)
                ?: error("Staged XML could not be read back; check the console before retrying")
            require(readback.contentEquals(bytes) && sha256Hex(readback) == expectedHash) {
                "Staged XML verification failed; the final file was not installed"
            }
            require(remote.listEntries(directory).none { it.name == finalName }) {
                "Destination changed during transfer; temporary upload will be cleaned up and no existing file was replaced"
            }
            require(remote.rename(directory, stage, finalName)) {
                "Final XML rename was not confirmed; inspect the destination before retrying"
            }
            staged = false
            val installed = remote.read(directory, finalName, CommunityXml.MAX_BYTES)
                ?: error("Final XML readback failed; inspect the destination before retrying")
            require(installed.contentEquals(bytes) && sha256Hex(installed) == expectedHash) {
                "Final XML readback did not match; inspect the destination before retrying"
            }
            return CommunityTransferResult(CommunityTransferStatus.INSTALLED, "$directory/$finalName", expectedHash)
        } finally {
            if (staged) runCatching { remote.delete(directory, stage) }
        }
    }
}
