package dev.leonidaremote

import dev.leonidaremote.loader.sha256Hex
import dev.leonidaremote.research.LeonidaBuild
import dev.leonidaremote.research.B1MenuStep
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.CodingErrorAction

internal data class V04bLabel(val label: String, val kind: Int, val target: Int? = null, val descriptorRva: Int = 0, val header: Long = 0, val labelRva: Int = 0)
internal data class V04bGroup(val id: Int, val rows: List<V04bLabel>, val generatedCount: Int? = null)

/**
 * Pinned-file indexed menu table. Submenu targets come from original descriptors.
 * Dynamic rows still require original runtime generation.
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
        val layout = layouts[sha256Hex(loader)] ?: throw IllegalArgumentException("Expected the original Leonida v0.4b1 ELF")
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
            val target = if (kind == 1) (data.getLong(address + BIAS) ushr 8 and 255L).toInt() else null
            candidates[address] = V04bLabel(label, kind, target, address, data.getLong(address + BIAS), pointer.toInt())
        }
        val groups = mutableListOf<V04bGroup>()
        // Original page table ends exactly where the first static descriptor begins.
        for (id in 0 until 182) {
            val at = 0x62890 + id * 16
            val pointer = data.getLong(at + BIAS)
            val count = data.getLong(at + BIAS + 8)
            require(count in 0..2000)
            if (pointer == 0L) {
                groups.add(V04bGroup(id, emptyList(), count.toInt()))
                continue
            }
            require(at in relocations && pointer in 0x633f0L..0x6fe30L && count > 0 &&
                pointer + count * 64 <= 0x6fe70L)
            val rows = (0 until count.toInt()).map { index ->
                requireNotNull(candidates[pointer.toInt() + index * 64]) { "Missing original descriptor" }
            }
            require(rows.all { it.target == null || it.target in 0 until 182 })
            groups.add(V04bGroup(id, rows))
        }
        require(groups.count { it.rows.isNotEmpty() } == 55 && groups.sumOf { it.rows.size } == 751)
        return layout.version to groups
    }
}


/** Route only through static, parameter-free submenus. No invented dynamic list entries. */
internal fun staticActionRoute(groups: List<V04bGroup>, pageId: Int, rowIndex: Int): List<B1MenuStep>? {
    val byId = groups.associateBy { it.id }
    // The original wanted menu can substitute a different runtime descriptor table.
    if (pageId == 51) return null
    val target = byId[pageId]?.rows?.getOrNull(rowIndex) ?: return null
    if (target.kind !in listOf(0,2,3,4)) return null
    fun step(id: Int, index: Int, row: V04bLabel) =
        B1MenuStep(id, index, row.descriptorRva, row.header, row.labelRva, row.label)
    val routes = mutableMapOf(0 to emptyList<B1MenuStep>())
    val queue = ArrayDeque<Int>()
    queue.add(0)
    while (queue.isNotEmpty()) {
        val id = queue.removeFirst()
        if (id == pageId) return routes.getValue(id) + step(id, rowIndex, target)
        byId[id]?.rows?.forEachIndexed { index, row ->
            val next = row.target
            if (row.kind == 1 && next != null && next != 51 && row.header == (1L or (next.toLong() shl 8)) &&
                byId[next]?.rows?.isNotEmpty() == true && next !in routes) {
                routes[next] = routes.getValue(id) + step(id, index, row)
                queue.add(next)
            }
        }
    }
    return null
}
