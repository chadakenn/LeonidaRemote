package dev.leonidaremote.compatibility

import dev.leonidaremote.loader.sha256Hex
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.CodingErrorAction
import java.util.zip.ZipInputStream

/** Only imports user-owned bytes; importing never contacts a console. */
object UniversalReleaseImporter {
    fun read(input: InputStream): VerifiedRelease {
        val buffered = input.buffered()
        buffered.mark(4)
        val magic = ByteArray(4)
        require(buffered.read(magic) == 4) { "File is truncated" }
        buffered.reset()
        if (magic[0] == 0x7f.toByte()) return VerifiedRelease.read(buffered)
        require(magic.contentEquals(byteArrayOf(0x50,0x4b,3,4))) { "Select an original ZIP or ELF" }
        return readArchive(buffered).release
    }

    data class VerifiedArchive(val release: VerifiedRelease, val loader: ByteArray, val language: ByteArray?, val ignored: List<String>, val archiveSha256: String) {
        val exactOriginalArchive: Boolean get() = archiveSha256 == release.profile.archiveSha256
    }

    fun readArchive(input: InputStream): VerifiedArchive {
        var loader: ByteArray? = null
        var language: ByteArray? = null
        val names = hashSetOf<String>()
        val ignored = mutableListOf<String>()
        var count = 0
        var total = 0L
        val archiveBytes = input.readBytesBounded(32 * 1024 * 1024)
        val archiveHash = sha256Hex(archiveBytes)
        ZipInputStream(archiveBytes.inputStream()).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                val path = entry.name.trimEnd('/')
                require(++count <= 128 && path.length in 1..240 && !path.startsWith('/') &&
                    path.none { it == '\\' || it == ':' || it.isISOControl() } &&
                    path.split('/').none { it.isEmpty() || it == "." || it == ".." } &&
                    names.add(path.lowercase(java.util.Locale.ROOT))) { "Unsafe or duplicate ZIP entry" }
                val name = path.substringAfterLast('/')
                val isLoader = !entry.isDirectory && name.endsWith(".elf", true)
                val isLanguage = !entry.isDirectory && name == "language.json"
                val output = if (isLoader || isLanguage) java.io.ByteArrayOutputStream() else null
                val limit = if (isLanguage) 1024*1024 else CompatibilityProfile.MAX_LOADER_SIZE
                var size = 0L
                val buf = ByteArray(65536)
                while (true) {
                    val n = zip.read(buf)
                    if (n < 0) break
                    size += n; total += n
                    require(size <= limit && total <= 64L*1024*1024) { "Archive exceeds size limit" }
                    output?.write(buf, 0, n)
                }
                if (isLoader) { require(loader == null) { "Multiple loaders in ZIP" }; loader = output!!.toByteArray() }
                if (isLanguage) { require(language == null) { "Multiple language files" }; language = output!!.toByteArray() }
                if (!entry.isDirectory && !isLoader && !isLanguage) ignored.add(path)
                zip.closeEntry()
            }
        }
        val release = VerifiedRelease.read((loader ?: error("No original loader in ZIP")).inputStream())
        language?.let { require(sha256Hex(it) == release.profile.languageSha256) { "Modified language template" } }
        return VerifiedArchive(release, requireNotNull(loader), language, ignored, archiveHash)
    }
}

data class UniversalCatalogEntry(val id: String, val label: String, val category: String, val detail: String = "") {
    fun matchesQuery(query: String): Boolean {
        val needle = query.trim()
        return needle.isEmpty() || label.contains(needle, ignoreCase = true) ||
            category.contains(needle, ignoreCase = true) || detail.contains(needle, ignoreCase = true)
    }
}

/** Versioned, bounded format readers. Offsets and integrity come from reviewed data profiles. */
object UniversalCatalog {
    private val parsedCatalogs = object : java.util.LinkedHashMap<String, List<UniversalCatalogEntry>>(8, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, List<UniversalCatalogEntry>>?) = size > 8
    }
    fun read(release: VerifiedRelease, resourceId: String): List<UniversalCatalogEntry> {
        require(CapabilityRegistry(release.profile).canBrowse("catalog.$resourceId")) { "Resource format needs review" }
        val spec = release.profile.resources.single { it.id == resourceId }
        val includeVehicleParts = CapabilityRegistry(release.profile).canBrowse("catalog.vehicle_parts")
        val bytes = release.resource(resourceId)
        val key = "${release.profile.loaderSha256}:${spec.sha256}:$resourceId:$includeVehicleParts"
        synchronized(parsedCatalogs) { parsedCatalogs[key]?.let { return it } }
        val rows = parse(spec.format, bytes, includeVehicleParts)
        synchronized(parsedCatalogs) { parsedCatalogs[key] = rows }
        return rows
    }
    internal fun parse(format: String, bytes: ByteArray, includeVehicleParts: Boolean = false): List<UniversalCatalogEntry> {
        require(bytes.size >= 32 && bytes.take(4).toByteArray().toString(Charsets.US_ASCII) == format)
        return when (format) { "LAN1" -> animations(bytes); "LSP1" -> objects(bytes); "LDT1" -> data(bytes, includeVehicleParts); else -> error("Unsupported resource format") }
    }
    private fun buffer(bytes: ByteArray) = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
    private class LabelSpan(val text: String, val bytes: Int)
    private fun label(bytes: ByteArray, start: Int, end: Int, terminated: Boolean = false) =
        labelSpan(bytes, start, end, terminated).text
    private fun labelSpan(bytes: ByteArray, start: Int, end: Int, terminated: Boolean): LabelSpan {
        require(start >= 0 && end <= bytes.size && start < end)
        val stop = (start until end).firstOrNull { bytes[it] == 0.toByte() }
        require(!terminated || stop != null) { "Unterminated resource label" }
        val length = (stop ?: end) - start
        val text = if ((start until start + length).all { ((bytes[it].toInt() and 255) in 0x20..0x7e) }) {
            String(bytes, start, length, Charsets.US_ASCII)
        } else {
            Charsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT).onUnmappableCharacter(CodingErrorAction.REPORT)
                .decode(ByteBuffer.wrap(bytes, start, length)).toString().also { decoded ->
                    require(decoded.none { it.isISOControl() || Character.getType(it) == Character.FORMAT.toInt() })
                }
        }
        return LabelSpan(text, length)
    }
    private fun animations(bytes: ByteArray): List<UniversalCatalogEntry> {
        val b = buffer(bytes)
        val count = b.getInt(8); val offset = b.getInt(12); val strings = b.getInt(16)
        val indexOffset = b.getInt(20); val poolOffset = b.getInt(24)
        require(b.getInt(4) == 1 && b.getInt(28) == bytes.size && count in 14..150000 && strings in 1..200000 &&
            offset == 64 && offset.toLong()+count*32L == indexOffset.toLong() &&
            indexOffset.toLong()+strings*8L == poolOffset.toLong() && poolOffset < bytes.size)
        var prior = -1L; var position = 0
        repeat(strings) { i ->
            val key = b.getInt(indexOffset+i*8).toLong() and 0xffffffffL
            val p = b.getInt(indexOffset+i*8+4)
            require(key > prior && p == position && p >= 0 && poolOffset.toLong()+p < bytes.size)
            val span = labelSpan(bytes, poolOffset+p, bytes.size, true)
            require(span.text.isNotEmpty())
            position += span.bytes + 1
            prior = key
        }
        require(poolOffset.toLong()+position == bytes.size.toLong())
        val visited = BooleanArray(count)
        val terminalKeys = hashSetOf<Int>()
        val result = ArrayList<UniversalCatalogEntry>()
        val roots = (0 until count).filter { b.getInt(offset+it*32+4) > 0 }
            .minOfOrNull { b.getInt(offset+it*32) } ?: count
        require(roots in 1..count)
        fun name(i: Int) = label(bytes, offset+i*32+8, offset+(i+1)*32).also { require(it.isNotBlank()) }
        fun walk(i: Int, category: String, parent: String, depth: Int) {
            require(depth < 64 && i in 0 until count && !visited[i]) { "Invalid animation tree" }
            visited[i] = true
            val text = name(i); val path = if (parent.isEmpty()) text else "$parent / $text"
            val first = b.getInt(offset+i*32); val children = b.getInt(offset+i*32+4)
            if (children == 0) {
                require(terminalKeys.add(first)) { "Duplicate animation identity" }
                result.add(UniversalCatalogEntry("dict:$i", text, category, path))
            }
            else {
                require(first > i && children > 0 && first.toLong()+children <= count)
                repeat(children) { walk(first+it, category, path, depth+1) }
            }
        }
        repeat(roots) { walk(it, name(it), "", 0) }
        require(visited.all { it })
        return result
    }
    private fun objects(bytes: ByteArray): List<UniversalCatalogEntry> {
        val b = buffer(bytes)
        val groups = b.getInt(16); val groupOffset = b.getInt(20); val count = b.getInt(24); val records = b.getInt(28)
        require(b.getInt(4) == 1 && b.getInt(8) == bytes.size && groups in 1..1024 && count in 1..100000 &&
            groupOffset == 64 && groupOffset.toLong()+groups*32L == records.toLong() &&
            b.getInt(32) == 48 && records.toLong()+count*48L == bytes.size.toLong())
        val rows = ArrayList<UniversalCatalogEntry>(count)
        repeat(groups) { category ->
            val at = groupOffset+category*32
            val first = b.getInt(at); val size = b.getInt(at+4)
            require(first == rows.size && size > 0 && first.toLong()+size <= count)
            val group = label(bytes, at+8, at+32).also { require(it.isNotBlank()) }
            repeat(size) { index ->
                val row = records+(first+index)*48
                val name = label(bytes, row+8, row+48).also { require(it.isNotBlank()) }
                rows.add(UniversalCatalogEntry("catalog:$category:$index", name, group))
            }
        }
        require(rows.size == count)
        return rows
    }
    private fun data(bytes: ByteArray, includeVehicleParts: Boolean): List<UniversalCatalogEntry> {
        val b = buffer(bytes)
        val tables = b.getInt(16)
        require(b.getInt(4) == bytes.size && b.getInt(12) == 512 && tables in 9..32 && 20+tables*8 <= 512 && bytes.size % 512 == 0)
        val prefixes = listOf(8,8,24,24,4,0,8,4,4)
        val fields = listOf(1,1,2,2,1,1,1,1,1)
        val categories = listOf("Garments", "Outfits", "Places", "Secrets", "Characters", "Map labels", "HUD labels", "Effects", "Wardrobe variants")
        val result = ArrayList<UniversalCatalogEntry>()
        var cursor = 1
        repeat(tables) { table ->
            val first = b.getInt(20+table*8); val pages = b.getInt(24+table*8)
            require(first == cursor && pages > 0 && first.toLong()+pages <= bytes.size/512)
            cursor += pages
            if (table < 9) {
                var ordinal = 0
                val wardrobeIds = hashSetOf<Int>()
                repeat(pages) { page ->
                    var pos = (first+page)*512
                    val end = pos+512
                    val count = b.getShort(pos).toInt() and 65535
                    pos += 2
                    require(count <= 510/(prefixes[table]+fields[table]))
                    repeat(count) {
                        require(pos + prefixes[table] < end) { "Truncated resource record" }
                        val wardrobeHash = if (table <= 1) b.getInt(pos) else null
                        if (wardrobeHash != null) require(wardrobeHash != 0 && wardrobeIds.add(wardrobeHash)) { "Duplicate wardrobe identity" }
                        pos += prefixes[table]
                        val values = ArrayList<String>(fields[table])
                        repeat(fields[table]) {
                            val span = labelSpan(bytes, pos, end, true)
                            pos += span.bytes + 1
                            values.add(span.text)
                        }
                        val id = if (wardrobeHash != null) "${if (table == 0) "GARMENT" else "OUTFIT"}:$wardrobeHash" else "table:$table:$ordinal"
                        ordinal++
                        val name = values[0].ifBlank { if (wardrobeHash != null) "Garment 0x%08X".format(wardrobeHash) else "Unnamed item $ordinal" }
                        result.add(UniversalCatalogEntry(id, name, categories[table], values.drop(1).joinToString(" ")))
                        require(result.size <= 200_000) { "Too many data resource records" }
                    }
                    require((pos until end).all { bytes[it] == 0.toByte() }) { "Changed resource record layout" }
                }
            } else if (table == 9 && includeVehicleParts) {
                result.addAll(vehiclePartRecords(bytes, first, pages))
                require(result.size <= 200_000) { "Too many data resource records" }
            }
            // Later tables are range checked but never interpreted without a compiled format reader.
        }
        require(cursor.toLong()*512 == bytes.size.toLong())
        return result
    }

    /** Verified table-9 format: sorted nonzero unsigned IDs and one bounded UTF-8 label. */
    private fun vehiclePartRecords(bytes: ByteArray, first: Int, pages: Int): List<UniversalCatalogEntry> {
        val b = buffer(bytes)
        val rows = ArrayList<UniversalCatalogEntry>()
        var previous = -1L
        repeat(pages) { page ->
            var pos = (first + page) * 512
            val end = pos + 512
            val count = b.getShort(pos).toInt() and 65535
            pos += 2
            require(count in 1..102) { "Invalid vehicle-part page count" }
            repeat(count) {
                require(pos + 4 < end) { "Truncated vehicle-part record" }
                val hash = b.getInt(pos).toLong() and 0xffffffffL
                require(hash > previous && hash != 0L) { "Duplicate or unsorted vehicle-part identity" }
                previous = hash
                pos += 4
                val span = labelSpan(bytes, pos, end, true)
                require(span.text.isNotBlank()) { "Empty vehicle-part name" }
                pos += span.bytes + 1
                rows.add(UniversalCatalogEntry("part:${hash.toString(16).padStart(8, '0')}", span.text, "Vehicle parts"))
                require(rows.size <= 100_000) { "Too many vehicle-part records" }
            }
            require((pos until end).all { bytes[it] == 0.toByte() }) { "Unexpected vehicle-part trailing data" }
        }
        return rows
    }
}
