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
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.CharacterCodingException
import java.nio.charset.CodingErrorAction
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

@Serializable data class CommunityRecord(val hash: String, val kind: String, val name: String, val author: String,
    val entries: Int, val category: String = "", val favorite: Boolean = false, val folder: String = "", val addedAt: Long = 0)
@Serializable private data class CommunityIndex(val schemaVersion: Int = 1, val records: List<CommunityRecord> = emptyList())

/** Content addressed originals plus atomic metadata; failed imports never replace saved work. */
class CommunityStore(private val root: File, private val indexLimit: Int = MAX_INDEX_BYTES) {
    init { require(indexLimit in 1..MAX_INDEX_BYTES) }
    private fun file(hash: String): File { require(hash.matches(STORED_HASH)); return File(root, "$hash.xml") }
    private fun indexFile() = File(root, "index.json")
    @Synchronized fun records(): List<CommunityRecord> {
        val index = indexFile()
        if (!index.exists()) return emptyList()
        require(index.length() in 1..LEGACY_INDEX_BYTES) { "Community index is damaged" }
        val bytes = index.readBytes()
        if (bytes.size <= MAX_INDEX_BYTES) return decodeCommunityIndex(bytes)
        require(bytes.first() == '{'.code.toByte()) { "Community index is damaged" }
        val recovered = decodeCommunityIndex(bytes)
        atomic(index, encodeCommunityIndex(recovered, indexLimit))
        return recovered
    }
    @Synchronized fun preview(hash: String): CommunityPreview = file(hash).inputStream().use { CommunityXml.read(it) }.also {
        require(it.sha256 == hash) { "Saved XML integrity changed" }
    }
    data class ImportResult(val record: CommunityRecord, val duplicate: Boolean)
    @Synchronized fun import(input: InputStream): CommunityRecord = importDetailed(input).record
    @Synchronized fun importDetailed(input: InputStream, addedAt: Long = System.currentTimeMillis(), category: String = "",
        favorite: Boolean = false, folder: String = ""): ImportResult {
        val preview = CommunityXml.read(input)
        val existing = records()
        existing.singleOrNull { it.hash == preview.sha256 }?.let { preview(it.hash); return ImportResult(it, true) }
        require(existing.count { it.kind == preview.kind.name } < 200) { "Original menu lists at most 200 files per folder" }
        category(category); folder(folder)
        val record = CommunityRecord(preview.sha256, preview.kind.name, preview.name.ifBlank { "Untitled" }, preview.author,
            preview.entries, category, favorite, folder, addedAt)
        val destination = file(preview.sha256)
        val created = !destination.exists()
        try {
            atomic(destination, preview.bytes)
            write(existing + record)
        } catch (error: Exception) {
            if (created) destination.delete()
            throw error
        }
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
    private fun category(text: String) = storedCategory(text)
    private fun folder(text: String) = storedFolder(text)
    @Synchronized fun organize(hash: String, category: String, favorite: Boolean, folder: String? = null) {
        category(category); folder?.let { folder(it) }; val records = records(); require(records.any { it.hash == hash })
        write(records.map { if (it.hash == hash) it.copy(category = category, favorite = favorite, folder = folder ?: it.folder) else it })
    }
    data class RestoreReport(val added: Int, val duplicates: Int, val rejected: Int)
    @Synchronized fun backup(output: OutputStream) {
        val saved = records()
        ZipOutputStream(output).use { zip ->
            zip.putNextEntry(ZipEntry("index.json"))
            val index = indexFile()
            zip.write(if (index.exists()) index.readBytes() else encodeCommunityIndex(emptyList(), indexLimit))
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
                val result = runCatching {
                    staged.getValue(saved.hash).inputStream().use {
                        importDetailed(it, saved.addedAt, saved.category, saved.favorite, saved.folder)
                    }
                }
                if (result.isFailure) rejected += 1
                else if (result.getOrThrow().duplicate) duplicates += 1
                else added += 1
            }
            return RestoreReport(added, duplicates, rejected)
        } finally { temp.toFile().deleteRecursively() }
    }

    private fun parseBackupIndex(bytes: ByteArray): CommunityIndex {
        require(bytes.size in 1..MAX_INDEX_BYTES) { "Community backup index is invalid" }
        return CommunityIndex(records = decodeCommunityIndex(bytes, "Community backup index is invalid"))
    }
    @Synchronized fun remove(hash: String) { val records = records(); require(records.any { it.hash == hash }); write(records.filterNot { it.hash == hash }); file(hash).delete() }
    private fun write(records: List<CommunityRecord>) = atomic(indexFile(), encodeCommunityIndex(records, indexLimit))
    companion object {
        internal const val MAX_ENTRIES = 1201
        internal const val MAX_INDEX_BYTES = 512 * 1024
        /** Largest JSON index the previous writer could leave behind. Opening it rewrites within [MAX_INDEX_BYTES]. */
        internal const val LEGACY_INDEX_BYTES = 768 * 1024
        internal val MAX_FILES = CommunityKind.entries.size * 200
        internal val MAX_DECOMPRESSED_BYTES = MAX_INDEX_BYTES.toLong() + MAX_FILES.toLong() * CommunityXml.MAX_BYTES
        internal val MAX_COMPRESSED_BYTES = MAX_DECOMPRESSED_BYTES + 1024L * 1024L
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

private val communityJson = Json { encodeDefaults = true }
private val STORED_HASH = Regex("[0-9a-f]{64}")
private val INDEX_MAGIC = byteArrayOf('L'.code.toByte(), 'R'.code.toByte(), 'C'.code.toByte(), 'I'.code.toByte())

private fun storedCategory(text: String) {
    require(text.length <= 40 && text.none { it.isISOControl() || Character.getType(it) == Character.FORMAT.toInt() }) { "Invalid category" }
}
private fun storedFolder(text: String) {
    require(text.length <= 40 && text.none { it.isISOControl() || it == '/' || it == '\\' || Character.getType(it) == Character.FORMAT.toInt() }) { "Invalid folder" }
}

/**
 * JSON stays the saved form while it fits. A full legal library does not fit in 512 KiB of JSON,
 * so that library is stored as a bounded binary index the same reader accepts.
 */
internal fun encodeCommunityIndex(records: List<CommunityRecord>, limit: Int): ByteArray {
    require(limit in 1..CommunityStore.MAX_INDEX_BYTES)
    validateStored(records, "Community index is damaged")
    val json = communityJson.encodeToString(CommunityIndex(records = records)).toByteArray(Charsets.UTF_8)
    if (json.size <= limit) return json
    val binary = encodeBinaryIndex(records)
    require(binary.size <= limit) { "Community index exceeds its limit" }
    return binary
}

internal fun decodeCommunityIndex(bytes: ByteArray, damaged: String = "Community index is damaged"): List<CommunityRecord> {
    require(bytes.isNotEmpty()) { damaged }
    val records = if (bytes.size >= INDEX_MAGIC.size && bytes.copyOfRange(0, INDEX_MAGIC.size).contentEquals(INDEX_MAGIC)) {
        decodeBinaryIndex(bytes, damaged)
    } else decodeJsonIndex(bytes, damaged)
    validateStored(records, damaged)
    return records
}

private fun validateStored(records: List<CommunityRecord>, damaged: String) {
    require(records.size <= CommunityStore.MAX_FILES && records.map { it.hash }.distinct().size == records.size) { damaged }
    records.forEach { record ->
        require(record.hash.matches(STORED_HASH)) { damaged }
        try { CommunityKind.valueOf(record.kind) } catch (error: IllegalArgumentException) { throw IllegalArgumentException(damaged) }
        storedCategory(record.category)
        storedFolder(record.folder)
        require(record.addedAt >= 0 && record.entries >= 0) { damaged }
    }
}

private fun decodeJsonIndex(bytes: ByteArray, damaged: String): List<CommunityRecord> {
    val text = utf8(bytes, damaged)
    try { requireUniqueJsonKeys(text) } catch (error: IllegalArgumentException) { throw IllegalArgumentException(damaged) }
    val data = try { communityJson.decodeFromString<CommunityIndex>(text) } catch (error: Exception) { throw IllegalArgumentException(damaged) }
    require(data.schemaVersion == 1) { damaged }
    return data.records
}

private fun encodeBinaryIndex(records: List<CommunityRecord>): ByteArray {
    val text = records.map { record ->
        RecordText(record.name.toByteArray(Charsets.UTF_8), record.author.toByteArray(Charsets.UTF_8),
            record.category.toByteArray(Charsets.UTF_8), record.folder.toByteArray(Charsets.UTF_8))
    }
    text.forEach { require(it.name.size <= 255 && it.author.size <= 255 && it.category.size <= 255 && it.folder.size <= 255) }
    val size = 7 + text.fold(0) { sum, item -> sum + 50 + item.name.size + item.author.size + item.category.size + item.folder.size }
    val buffer = ByteBuffer.allocate(size).order(ByteOrder.LITTLE_ENDIAN)
    buffer.put(INDEX_MAGIC)
    buffer.put(1)
    buffer.putShort(records.size.toShort())
    records.forEachIndexed { index, record ->
        val item = text[index]
        buffer.put(hexToBytes(record.hash))
        // Ordinals follow CommunityKind declaration order and are part of the saved index.
        buffer.put(CommunityKind.valueOf(record.kind).ordinal.toByte())
        buffer.put(if (record.favorite) 1 else 0)
        buffer.putInt(record.entries)
        buffer.putLong(record.addedAt)
        buffer.put(item.name.size.toByte()); buffer.put(item.name)
        buffer.put(item.author.size.toByte()); buffer.put(item.author)
        buffer.put(item.category.size.toByte()); buffer.put(item.category)
        buffer.put(item.folder.size.toByte()); buffer.put(item.folder)
    }
    require(buffer.position() == size)
    return buffer.array()
}

private fun decodeBinaryIndex(bytes: ByteArray, damaged: String): List<CommunityRecord> {
    require(bytes.size >= 7 && bytes.copyOfRange(0, INDEX_MAGIC.size).contentEquals(INDEX_MAGIC)) { damaged }
    val buffer = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
    buffer.position(INDEX_MAGIC.size)
    require(buffer.remaining() >= 3 && buffer.get() == 1.toByte()) { damaged }
    val count = buffer.short.toInt()
    require(count in 0..CommunityStore.MAX_FILES) { damaged }
    val records = ArrayList<CommunityRecord>(count)
    repeat(count) {
        require(buffer.remaining() >= 50) { damaged }
        val hash = ByteArray(32).also { buffer.get(it) }
        val kindIndex = buffer.get().toInt() and 0xFF
        require(kindIndex in CommunityKind.entries.indices) { damaged }
        val favorite = buffer.get().toInt()
        require(favorite == 0 || favorite == 1) { damaged }
        val entries = buffer.int
        val addedAt = buffer.long
        fun text(): String {
            require(buffer.remaining() >= 1) { damaged }
            val length = buffer.get().toInt() and 0xFF
            require(buffer.remaining() >= length) { damaged }
            return utf8(ByteArray(length).also { buffer.get(it) }, damaged)
        }
        records.add(CommunityRecord(bytesToHex(hash), CommunityKind.entries[kindIndex].name, text(), text(), entries,
            text(), favorite == 1, text(), addedAt))
    }
    require(!buffer.hasRemaining()) { damaged }
    return records
}

private data class RecordText(val name: ByteArray, val author: ByteArray, val category: ByteArray, val folder: ByteArray)

private fun utf8(bytes: ByteArray, damaged: String): String = try {
    Charsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT).onUnmappableCharacter(CodingErrorAction.REPORT)
        .decode(ByteBuffer.wrap(bytes)).toString()
} catch (error: CharacterCodingException) { throw IllegalArgumentException(damaged) }

private fun hexToBytes(hex: String): ByteArray {
    require(hex.matches(STORED_HASH))
    return ByteArray(32) { index -> ((hex[index * 2].digitToInt(16) shl 4) + hex[index * 2 + 1].digitToInt(16)).toByte() }
}

private fun bytesToHex(bytes: ByteArray): String = buildString(bytes.size * 2) {
    bytes.forEach { byte ->
        val value = byte.toInt() and 0xFF
        append("0123456789abcdef"[value ushr 4])
        append("0123456789abcdef"[value and 0xF])
    }
}
