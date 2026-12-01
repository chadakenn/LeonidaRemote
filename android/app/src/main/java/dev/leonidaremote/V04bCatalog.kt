package dev.leonidaremote

import dev.leonidaremote.loader.sha256Hex
import dev.leonidaremote.research.LeonidaBuild
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.CodingErrorAction

internal data class V04bLabel(val label: String, val kind: Int)
internal data class V04bGroup(val id: Int, val rows: List<V04bLabel>)

/**
 * Pinned-file static catalog only. Relocated label pointers and consecutive
 * descriptors are candidates, not verified page boundaries or command IDs.
 * No console access or writes. No third-party binary is bundled.
 */
internal object V04bCatalog {
    private const val MAX_LOADER_SIZE = 8_952_896
    private const val BIAS = 0x1000
    private data class Layout(
        val version: String, val size: Int, val menuStart: Int, val menuSize: Int,
        val menuHash: String, val tableStart: Int, val tableEnd: Int,
        val relrStart: Int, val relrEnd: Int, val stringsStart: Int, val stringsEnd: Int,
    )
    private val layouts = mapOf(
        LeonidaBuild.V04B_LOADER_SHA256 to Layout("v0.4b", 8_781_776, 0x299c0, 0x960b0,
            LeonidaBuild.V04B_MENU_SHA256, 0x5cfc0, 0x6ccf0, 0x94218, 0x94638, 0x6cd00, 0x920a8),
        LeonidaBuild.V04B1_LOADER_SHA256 to Layout("v0.4b1", 8_952_896, 0x40ee0, 0x9e0d0,
            LeonidaBuild.V04B1_MENU_SHA256, 0x61b20, 0x719d0, 0x9c218, 0x9c640, 0x719e0, 0x9ad34),
    )
    fun read(input: InputStream): Pair<String, List<V04bGroup>> {
        val loader = input.use {
            val out = java.io.ByteArrayOutputStream()
            val buf = ByteArray(65536)
            while (true) {
                val n = it.read(buf)
                if (n < 0) break
                require(out.size() + n <= MAX_LOADER_SIZE) { "Unexpected loader size" }
                out.write(buf, 0, n)
            }
            out.toByteArray()
        }
        val layout = layouts[sha256Hex(loader)] ?: throw IllegalArgumentException("Expected the pinned v0.4b or v0.4b1 ELF")
        require(loader.size == layout.size) { "Unexpected loader size" }
        val menu = loader.copyOfRange(layout.menuStart, layout.menuStart + layout.menuSize)
        require(sha256Hex(menu) == layout.menuHash) { "Embedded menu hash mismatch" }
        val data = ByteBuffer.wrap(menu).order(ByteOrder.LITTLE_ENDIAN)
        val relocations = HashSet<Int>()
        var next = 0
        for (p in layout.relrStart until layout.relrEnd step 8) {
            val entry = data.getLong(p)
            if (entry and 1L == 0L) {
                require(entry in 0..Int.MAX_VALUE.toLong()) { "Invalid relocation" }
                next = entry.toInt()
                relocations.add(next)
                next += 8
            } else {
                for (i in 0 until 63) if ((entry ushr (i + 1)) and 1L != 0L) relocations.add(next + 8 * i)
                next += 63 * 8
            }
        }
        val candidates = sortedMapOf<Int, V04bLabel>()
        for (address in layout.tableStart..(layout.tableEnd - 64) step 16) {
            if (address + 8 !in relocations) continue
            val kind = menu[address + BIAS].toInt() and 255
            if (kind !in 0..6) continue
            val pointer = data.getLong(address + BIAS + 8)
            if (pointer !in layout.stringsStart.toLong() until layout.stringsEnd.toLong()) continue
            val start = pointer.toInt() + BIAS
            val stop = minOf(start + 256, menu.size, layout.stringsEnd + BIAS)
            var end = start
            while (end < stop && menu[end] != 0.toByte()) end++
            if (end == stop || end == start) continue
            val label = runCatching {
                Charsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(menu, start, end - start)).toString()
            }.getOrNull() ?: continue
            if (label.isBlank() || label.any { it.isISOControl() || Character.getType(it) == Character.FORMAT.toInt() }) continue
            candidates[address] = V04bLabel(label, kind)
        }
        val groups = mutableListOf<V04bGroup>()
        for (address in candidates.keys) {
            if (address - 64 in candidates) continue
            val rows = mutableListOf<V04bLabel>()
            var p = address
            while (true) {
                rows.add(candidates[p] ?: break)
                p += 64
            }
            if (rows.size >= 3) groups.add(V04bGroup(groups.size + 1, rows))
        }
        require(groups.isNotEmpty()) { "No candidate descriptor groups found" }
        return layout.version to groups
    }
}
