package dev.leonidaremote.research

import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

data class VehicleClass(val name: String, val count: Int, val names: List<String>, val targets: List<B1StudioTarget> = emptyList())
data class ModelLibraries(val characters: List<String>, val vehicles: List<VehicleClass>, val characterTargets: List<B1StudioTarget> = emptyList())

/** Display only. Verify the pinned release before interpreting its resource tables. */
fun importModelLibraries(stream: InputStream): ModelLibraries {
    val (data, layout) = DisplayProfiles.read(stream)
    require(SupportedRelease.acceptsHash(layout.hash)) { "Only v0.4b1 is supported" }
    val b = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN)
    fun stringAt(start: Int, limit: Int): String {
        require(start in 0 until limit && limit <= data.size)
        var end = start
        while (end < limit && data[end] != 0.toByte()) end++
        require(end < limit && end > start) { "Invalid resource label" }
        return String(data, start, end - start, Charsets.UTF_8)
    }
    val dt = 0x73ff30
    val size = 0x95a00
    require(String(data, dt, 4, Charsets.US_ASCII) == "LDT1" && b.getInt(dt+4) == size &&
        b.getInt(dt+12) == 512 && b.getInt(dt+16) == 9)
    val first = b.getInt(dt + 20 + 4*8)
    val pages = b.getInt(dt + 24 + 4*8)
    require(first > 0 && pages > 0 && first + pages <= size / 512)
    val names = mutableListOf<String>()
    for (i in first until first + pages) {
        val start = dt + i*512
        val end = start + 512
        val count = b.getShort(start).toInt() and 65535
        var p = start + 2
        repeat(count) {
            p += 4
            names.add(stringAt(p, end))
            while (p < end && data[p] != 0.toByte()) p++
            p++
        }
        require((p until end).all { data[it] == 0.toByte() })
    }
    require(names.size == 1664)
    val menu = 0x40ee0
    val text = menu + 0x8dce0
    fun textAt(offset: Int): String {
        require(offset in 1 until 786)
        return stringAt(text + offset, text + 786)
    }
    var characterCursor = 0
    val characterTargets = (0 until 17).flatMap { category ->
        val at = menu + 0x8d690 + category*12
        val first = b.getShort(at+4).toInt() and 65535
        val count = b.getShort(at+6).toInt() and 65535
        val offset = b.getShort(menu + 0x99ca0 + category*2).toInt() and 65535
        val categoryName = stringAt(menu + 0x99590 + offset, menu + 0x99ca0).replace("&amp;", "&")
        require(first == characterCursor && count > 0 && first + count <= names.size)
        characterCursor += count
        (first until first+count).map { ordinal ->
            B1StudioTarget(B1StudioKind.CHARACTER, category, ordinal-first, ordinal, names[ordinal], categoryName)
        }
    }
    require(characterCursor == names.size)
    var cursor = 0
    val vehicles = (0 until 24).map { i ->
        val at = menu + 0x8cbb0 + i*12
        val start = b.getShort(at).toInt() and 65535
        val count = b.getShort(at+2).toInt() and 65535
        require(start == cursor && count > 0 && start + count <= 327)
        cursor += count
        val categoryName = textAt(b.getInt(at+4))
        val targets = (start until start+count).map { j ->
            val offset = b.getShort(menu + 0x89fe0 + j*16+14).toInt() and 65535
            val hash = b.getInt(menu + 0x89fe0 + j*16 + 8)
            val name = if (offset == 0) "Model 0x%08X".format(hash) else textAt(offset)
            B1StudioTarget(B1StudioKind.VEHICLE, i, j-start, j, name, categoryName, if (offset == 0) hash else null)
        }
        VehicleClass(categoryName, count, targets.filter { it.modelHash == null }.map { it.name }, targets)
    }
    require(cursor == 327)
    return ModelLibraries(names.toList(), vehicles, characterTargets)
}
