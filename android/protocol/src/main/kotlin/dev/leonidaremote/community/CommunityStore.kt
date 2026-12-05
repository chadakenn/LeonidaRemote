package dev.leonidaremote.community

import dev.leonidaremote.compatibility.requireUniqueJsonKeys
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption

@Serializable data class CommunityRecord(val hash: String, val kind: String, val name: String, val author: String,
    val entries: Int, val category: String = "", val favorite: Boolean = false)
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
        data.records.forEach { file(it.hash); CommunityKind.valueOf(it.kind); category(it.category) }
        return data.records
    }
    @Synchronized fun preview(hash: String): CommunityPreview = file(hash).inputStream().use { CommunityXml.read(it) }.also {
        require(it.sha256 == hash) { "Saved XML integrity changed" }
    }
    @Synchronized fun import(input: InputStream): CommunityRecord {
        val preview = CommunityXml.read(input)
        val existing = records()
        existing.singleOrNull { it.hash == preview.sha256 }?.let { preview(it.hash); return it }
        require(existing.count { it.kind == preview.kind.name } < 200) { "Original menu lists at most 200 files per folder" }
        val record = CommunityRecord(preview.sha256, preview.kind.name, preview.name.ifBlank { "Untitled" }, preview.author, preview.entries)
        atomic(file(preview.sha256), preview.bytes)
        write(existing + record)
        return record
    }
    private fun category(text: String) { require(text.length <= 40 && text.none { it.isISOControl() || Character.getType(it) == Character.FORMAT.toInt() }) { "Invalid category" } }
    @Synchronized fun organize(hash: String, category: String, favorite: Boolean) {
        category(category); val records = records(); require(records.any { it.hash == hash })
        write(records.map { if (it.hash == hash) it.copy(category = category, favorite = favorite) else it })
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
