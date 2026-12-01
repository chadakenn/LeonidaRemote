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
    private const val LOADER_SIZE = 8_781_776
    private const val MENU_START = 0x299c0
    private const val MENU_SIZE = 0x960b0
    private const val BIAS = 0x1000

    fun read(input: InputStream): List<V04bGroup> {
        val loader = ByteArray(LOADER_SIZE)
        java.io.DataInputStream(input).use {
            it.readFully(loader)
            require(it.read() == -1) { "Unexpected loader size" }
        }
        require(sha256Hex(loader) == LeonidaBuild.V04B_LOADER_SHA256) { "This is not the pinned Leonida v0.4b file" }
        val menu = loader.copyOfRange(MENU_START, MENU_START + MENU_SIZE)
        require(sha256Hex(menu) == LeonidaBuild.V04B_MENU_SHA256) { "Embedded menu hash mismatch" }
        val data = ByteBuffer.wrap(menu).order(ByteOrder.LITTLE_ENDIAN)
        val relocations = HashSet<Int>()
        var next = 0
        for (p in 0x94218 until 0x94638 step 8) {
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
        for (address in 0x5cfc0..(0x6ccf0 - 64) step 16) {
            if (address + 8 !in relocations) continue
            val kind = menu[address + BIAS].toInt() and 255
            if (kind !in 0..6) continue
            val pointer = data.getLong(address + BIAS + 8)
            if (pointer !in 0x6cd00L until 0x920a8L) continue
            val start = pointer.toInt() + BIAS
            val stop = minOf(start + 256, menu.size, 0x920a8 + BIAS)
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
        return groups
    }
}
