package dev.leonidaremote.research

import java.io.*
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.util.UUID

/** Private local demo drafts. No game state, network access or console commands. */
data class SavedDemoPreset(val id: String, val draft: DemoPreset)

class CharacterPresetStore(private val file: Path, private val catalog: ShapeCatalog) {
    private val allowed = catalog.visibleGroups().flatMap { it.items }.map { it.label }.toSet()

    @Synchronized fun list(): List<SavedDemoPreset> {
        if (Files.notExists(file)) return emptyList()
        require(Files.size(file) in 8..MAX_BYTES) { "Invalid preset file size" }
        DataInputStream(BufferedInputStream(Files.newInputStream(file))).use { input ->
            require(input.readInt() == MAGIC) { "Unsupported preset format" }
            val count = input.readInt()
            require(count in 0..MAX_PRESETS)
            val records = (0 until count).map {
                val id = input.readUTF()
                val name = input.readUTF()
                val model = input.readUTF()
                val hash = input.readUTF()
                val n = input.readInt()
                require(n in 0..39)
                val choices = linkedMapOf<String, Int>()
                repeat(n) {
                    val label = input.readUTF()
                    require(!choices.containsKey(label))
                    choices[label] = input.readInt()
                }
                SavedDemoPreset(id, DemoPreset(name, model, hash, choices)).also { validate(it) }
            }
            require(records.map { it.id }.distinct().size == records.size)
            require(input.read() == -1) { "Unexpected trailing data" }
            return records
        }
    }

    @Synchronized fun add(draft: DemoPreset): SavedDemoPreset {
        val record = SavedDemoPreset(UUID.randomUUID().toString(), draft.copy(choices = draft.choices.toMap()))
        validate(record)
        val old = list()
        require(old.size < MAX_PRESETS) { "Preset storage full" }
        write(old + record)
        return record
    }

    @Synchronized fun rename(id: String, name: String) {
        val old = list()
        require(old.any { it.id == id }) { "Preset not found" }
        val next = old.map { if (it.id == id) it.copy(draft = it.draft.copy(name = name.trim())) else it }
        next.forEach { validate(it) }
        write(next)
    }

    @Synchronized fun delete(id: String): Boolean {
        val old = list()
        val next = old.filterNot { it.id == id }
        if (next.size == old.size) return false
        write(next)
        return true
    }

    private fun validate(record: SavedDemoPreset) {
        require(UUID.fromString(record.id).toString() == record.id)
        val p = record.draft
        require(p.name.isNotBlank() && p.name.length <= 80)
        require(p.modelKey.isNotBlank() && p.modelKey.length <= 128)
        require(p.loaderHash == catalog.loaderHash) { "Preset catalog mismatch" }
        require(p.choices.all { (label, index) -> label in allowed && index in 0..31 })
    }

    private fun write(records: List<SavedDemoPreset>) {
        val target = file.toAbsolutePath()
        Files.createDirectories(target.parent)
        val temp = Files.createTempFile(target.parent, "presets-", ".tmp")
        try {
            FileOutputStream(temp.toFile()).use { raw ->
                val out = DataOutputStream(BufferedOutputStream(raw))
                out.writeInt(MAGIC); out.writeInt(records.size)
                for (record in records) {
                    val p = record.draft
                    out.writeUTF(record.id); out.writeUTF(p.name); out.writeUTF(p.modelKey); out.writeUTF(p.loaderHash)
                    out.writeInt(p.choices.size)
                    for ((label, index) in p.choices.toSortedMap()) { out.writeUTF(label); out.writeInt(index) }
                }
                out.flush(); raw.fd.sync()
            }
            require(Files.size(temp) <= MAX_BYTES)
            Files.move(temp, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
        } finally { Files.deleteIfExists(temp) }
    }

    companion object {
        private const val MAGIC = 0x4c525031 // LRP1
        private const val MAX_PRESETS = 256
        private const val MAX_BYTES = 2L * 1024 * 1024
    }
}
