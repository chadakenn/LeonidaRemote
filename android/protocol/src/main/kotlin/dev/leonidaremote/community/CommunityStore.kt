package dev.leonidaremote.community

import dev.leonidaremote.compatibility.readBytesBounded
import dev.leonidaremote.compatibility.requireUniqueJsonKeys
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.ByteArrayInputStream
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
        require(index.length() in 1..512*1024) { "Community index is damaged" }
        val text = index.readText(); requireUniqueJsonKeys(text)
        val data = json.decodeFromString<CommunityIndex>(text)
        require(data.schemaVersion == 1 && data.records.size <= CommunityKind.entries.size*200 && data.records.map { it.hash }.distinct().size == data.records.size)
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
    @Synchronized fun restore(input: InputStream): RestoreReport {
        val bytes = input.readBytesBounded(8 * 1024 * 1024)
        val files = linkedMapOf<String, ByteArray>()
        var indexText: String? = null
        ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
            var count = 0
            while (true) {
                val entry = zip.nextEntry ?: break
                val name = entry.name
                require(++count <= 1201 && !entry.isDirectory && !name.contains('/') && !name.contains('\\')) { "Unsafe community backup" }
                val payload = zip.readBytesBounded(if (name == "index.json") 512 * 1024 else CommunityXml.MAX_BYTES)
                if (name == "index.json") { require(indexText == null); indexText = payload.toString(Charsets.UTF_8) }
                else {
                    require(name.matches(Regex("[0-9a-f]{64}\\.xml")) && name !in files.keys) { "Unsafe community backup" }
                    files[name.removeSuffix(".xml")] = payload
                }
                zip.closeEntry()
            }
        }
        var added = 0; var duplicates = 0; var rejected = 0
        val accepted = mutableListOf<CommunityRecord>()
        files.forEach { (hash, payload) ->
            val result = runCatching { importDetailed(ByteArrayInputStream(payload)) }
            if (result.isFailure) rejected += 1
            else {
                if (result.getOrThrow().duplicate) duplicates += 1 else added += 1
                if (result.getOrThrow().record.hash == hash) accepted += result.getOrThrow().record
            }
        }
        val index = indexText?.let { text -> runCatching { requireUniqueJsonKeys(text); json.decodeFromString<CommunityIndex>(text) }.getOrNull() }
        index?.records?.forEach { saved ->
            if (accepted.none { it.hash == saved.hash }) return@forEach
            runCatching { organize(saved.hash, saved.category, saved.favorite, saved.folder) }
        }
        return RestoreReport(added, duplicates, rejected)
    }
    @Synchronized fun remove(hash: String) { val records = records(); require(records.any { it.hash == hash }); write(records.filterNot { it.hash == hash }); file(hash).delete() }
    private fun write(records: List<CommunityRecord>) = atomic(File(root, "index.json"), json.encodeToString(CommunityIndex(records = records)).toByteArray())
    private fun atomic(target: File, bytes: ByteArray) {
        require(root.isDirectory || root.mkdirs())
        val temp = File.createTempFile("community-", ".tmp", root)
        try {
            FileOutputStream(temp).use { it.write(bytes); it.fd.sync() }
            Files.move(temp.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
        } finally { temp.delete() }
    }
}
