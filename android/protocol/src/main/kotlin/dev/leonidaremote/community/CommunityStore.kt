package dev.leonidaremote.community

import dev.leonidaremote.compatibility.readBytesBounded
import dev.leonidaremote.compatibility.requireUniqueJsonKeys
import dev.leonidaremote.loader.sha256Hex
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

@Serializable data class CommunityRecord(val hash: String, val kind: String, val name: String, val author: String,
    val entries: Int, val category: String = "", val favorite: Boolean = false, val folder: String = "", val addedAt: Long = 0)
@Serializable private data class CommunityIndex(val schemaVersion: Int = 1, val records: List<CommunityRecord> = emptyList())

/** Content addressed originals plus atomic metadata; failed imports never replace saved work. */
class CommunityStore(private val root: File) {
    private val json = Json { encodeDefaults = true }
    private fun file(hash: String): File { require(hash.matches(Regex("[0-9a-f]{64}"))); return File(root, "$hash.xml") }
    @Synchronized fun records(): List<CommunityRecord> {
        val index = File(root, "index.json")
        if (!index.exists()) return emptyList()
        require(index.length() in 1..MAX_INDEX_BYTES) { "Community index is damaged" }
        val text = index.readText(); requireUniqueJsonKeys(text)
        val data = json.decodeFromString<CommunityIndex>(text)
        require(data.schemaVersion == 1 && data.records.size <= MAX_FILES && data.records.map { it.hash }.distinct().size == data.records.size)
        data.records.forEach { file(it.hash); CommunityKind.valueOf(it.kind); category(it.category); folder(it.folder); require(it.addedAt >= 0) }
        return data.records
    }
    @Synchronized fun preview(hash: String): CommunityPreview = file(hash).inputStream().use { CommunityXml.read(it) }.also {
        require(it.sha256 == hash) { "Saved XML integrity changed" }
    }
    data class ImportResult(val record: CommunityRecord, val duplicate: Boolean)
    @Synchronized fun import(input: InputStream): CommunityRecord = importDetailed(input).record
    @Synchronized fun importDetailed(input: InputStream, addedAt: Long = System.currentTimeMillis()): ImportResult {
        val preview = CommunityXml.read(input)
        val existing = records()
        existing.singleOrNull { it.hash == preview.sha256 }?.let { preview(it.hash); return ImportResult(it, true) }
        require(existing.count { it.kind == preview.kind.name } < 200) { "Original menu lists at most 200 files per folder" }
        val record = CommunityRecord(preview.sha256, preview.kind.name, preview.name.ifBlank { "Untitled" }, preview.author, preview.entries, addedAt = addedAt)
        atomic(file(preview.sha256), preview.bytes)
        write(existing + record)
        return ImportResult(record, false)
    }
    data class BatchItem(val source: String, val record: CommunityRecord?, val duplicate: Boolean, val error: String?)
    @Synchronized fun importBatch(items: List<Pair<String, InputStream>>): List<BatchItem> {
        require(items.size in 1..40) { "Import at most 40 files at once" }
        return items.map { (source, stream) ->
            stream.use {
                try {
                    val result = importDetailed(it)
                    BatchItem(source, result.record, result.duplicate, null)
                } catch (error: Exception) {
                    BatchItem(source, null, false, error.message ?: "Import failed")
                }
            }
        }
    }
    @Synchronized fun saveMetadata(hash: String, name: String, author: String): CommunityRecord {
        val original = file(hash).readBytes()
        require(original.size <= CommunityXml.MAX_BYTES)
        return import(CommunityXml.editedMetadata(original, name, author).inputStream())
    }
    private fun category(text: String) { require(text.length <= 40 && text.none { it.isISOControl() || Character.getType(it) == Character.FORMAT.toInt() }) { "Invalid category" } }
    private fun folder(text: String) { require(text.length <= 40 && text.none { it.isISOControl() || it == '/' || it == '\\' || Character.getType(it) == Character.FORMAT.toInt() }) { "Invalid folder" } }
    @Synchronized fun organize(hash: String, category: String, favorite: Boolean, folder: String? = null) {
        category(category); folder?.let { folder(it) }; val records = records(); require(records.any { it.hash == hash })
        write(records.map { if (it.hash == hash) it.copy(category = category, favorite = favorite, folder = folder ?: it.folder) else it })
    }
    data class RestoreReport(val added: Int, val duplicates: Int, val rejected: Int)
    @Synchronized fun backup(output: OutputStream) {
        val saved = records()
        ZipOutputStream(output).use { zip ->
            zip.putNextEntry(ZipEntry("index.json"))
            val index = File(root, "index.json")
            zip.write(if (index.exists()) index.readBytes() else json.encodeToString(CommunityIndex()).toByteArray())
            zip.closeEntry()
            saved.forEach { record ->
                zip.putNextEntry(ZipEntry("${record.hash}.xml"))
                file(record.hash).inputStream().use { it.copyTo(zip) }
                zip.closeEntry()
            }
        }
    }
    @Synchronized fun restore(input: InputStream): RestoreReport =
        restoreLimited(input, MAX_COMPRESSED_BYTES, MAX_DECOMPRESSED_BYTES)

    /** Stream a backup. Hash and index failures throw before the library changes. */
    @Synchronized internal fun restoreLimited(input: InputStream, maxCompressed: Long, maxDecompressed: Long): RestoreReport {
        require(maxCompressed > 0 && maxDecompressed > 0) { "Community backup exceeds size limit" }
        val temp = Files.createTempDirectory("community-restore")
        try {
            val staged = linkedMapOf<String, File>()
            var indexBytes: ByteArray? = null
            var inflated = 0L
            BoundedInputStream(input, maxCompressed).use { counted ->
                ZipInputStream(UnclosableInputStream(counted)).use { zip ->
                    var count = 0
                    while (true) {
                        val entry = zip.nextEntry ?: break
                        val name = entry.name
                        require(++count <= MAX_ENTRIES && !entry.isDirectory && !name.contains('/') && !name.contains('\\')) { "Unsafe community backup" }
                        if (name == "index.json") {
                            require(indexBytes == null) { "Unsafe community backup" }
                            val payload = zip.readBytesBounded(MAX_INDEX_BYTES)
                            inflated = countInflated(inflated, payload.size, maxDecompressed)
                            indexBytes = payload
                        } else {
                            require(name.matches(XML_NAME)) { "Unsafe community backup" }
                            val hash = name.removeSuffix(".xml")
                            require(hash !in staged) { "Unsafe community backup" }
                            val payload = zip.readBytesBounded(CommunityXml.MAX_BYTES)
                            inflated = countInflated(inflated, payload.size, maxDecompressed)
                            require(sha256Hex(payload) == hash) { "Community backup hash mismatch" }
                            val out = File(temp.toFile(), "$hash.xml")
                            out.writeBytes(payload)
                            staged[hash] = out
                        }
                        zip.closeEntry()
                    }
                }
                val sink = ByteArray(8192)
                while (true) {
                    val n = counted.read(sink)
                    if (n < 0) break
                }
            }
            val index = parseBackupIndex(indexBytes ?: error("Community backup is missing its index"))
            require(index.records.map { it.hash }.toSet() == staged.keys) { "Community backup index is invalid" }
            var added = 0
            var duplicates = 0
            var rejected = 0
            index.records.forEach { saved ->
                val result = runCatching { staged.getValue(saved.hash).inputStream().use { importDetailed(it, saved.addedAt) } }
                if (result.isFailure) rejected += 1
                else if (result.getOrThrow().duplicate) duplicates += 1
                else {
                    added += 1
                    organize(saved.hash, saved.category, saved.favorite, saved.folder)
                }
            }
            return RestoreReport(added, duplicates, rejected)
        } finally { temp.toFile().deleteRecursively() }
    }

    private fun parseBackupIndex(bytes: ByteArray): CommunityIndex {
        val text = bytes.toString(Charsets.UTF_8)
        requireUniqueJsonKeys(text)
        val data = json.decodeFromString<CommunityIndex>(text)
        require(data.schemaVersion == 1 && data.records.size <= MAX_FILES && data.records.map { it.hash }.distinct().size == data.records.size) { "Community backup index is invalid" }
        data.records.forEach { record ->
            require(record.hash.matches(HASH)) { "Community backup index is invalid" }
            CommunityKind.valueOf(record.kind)
            category(record.category)
            folder(record.folder)
            require(record.addedAt >= 0 && record.entries >= 0) { "Community backup index is invalid" }
        }
        return data
    }
    @Synchronized fun remove(hash: String) { val records = records(); require(records.any { it.hash == hash }); write(records.filterNot { it.hash == hash }); file(hash).delete() }
    private fun write(records: List<CommunityRecord>) = atomic(File(root, "index.json"), json.encodeToString(CommunityIndex(records = records)).toByteArray())
    companion object {
        internal const val MAX_ENTRIES = 1201
        internal const val MAX_INDEX_BYTES = 512 * 1024
        internal val MAX_FILES = CommunityKind.entries.size * 200
        internal val MAX_DECOMPRESSED_BYTES = MAX_INDEX_BYTES.toLong() + MAX_FILES.toLong() * CommunityXml.MAX_BYTES
        internal val MAX_COMPRESSED_BYTES = MAX_DECOMPRESSED_BYTES + 1024L * 1024L
        private val HASH = Regex("[0-9a-f]{64}")
        private val XML_NAME = Regex("[0-9a-f]{64}\\.xml")
        private fun countInflated(inflated: Long, extra: Int, limit: Long): Long {
            require(extra >= 0) { "Community backup exceeds size limit" }
            val next = Math.addExact(inflated, extra.toLong())
            require(next <= limit) { "Community backup exceeds size limit" }
            return next
        }
    }
    private fun atomic(target: File, bytes: ByteArray) {
        require(root.isDirectory || root.mkdirs())
        val temp = File.createTempFile("community-", ".tmp", root)
        try {
            FileOutputStream(temp).use { it.write(bytes); it.fd.sync() }
            Files.move(temp.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
        } finally { temp.delete() }
    }
}

/** Counts bytes pulled from a zip so a compressed upload cannot grow without a bound. */
private class BoundedInputStream(private val input: InputStream, private val limit: Long) : InputStream() {
    private var total = 0L
    private fun count(n: Int) {
        if (n <= 0) return
        total = Math.addExact(total, n.toLong())
        require(total <= limit) { "Community backup exceeds size limit" }
    }
    override fun read(): Int {
        val value = input.read()
        if (value >= 0) count(1)
        return value
    }
    override fun read(b: ByteArray, off: Int, len: Int): Int {
        val n = input.read(b, off, len)
        if (n > 0) count(n)
        return n
    }
    override fun close() = input.close()
}

/** Lets the zip reader finish without closing the stream that still has the central directory to count. */
private class UnclosableInputStream(private val input: InputStream) : InputStream() {
    override fun read() = input.read()
    override fun read(b: ByteArray, off: Int, len: Int) = input.read(b, off, len)
    override fun close() = Unit
}
