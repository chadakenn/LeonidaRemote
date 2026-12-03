package dev.leonidaremote.research

import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest
import java.util.Locale

data class WeaponDisplay(val ordinal: Int, val category: String, val name: String, val target: B1StudioTarget? = null)

/** Original in-game selection names only. Ordinals are display IDs, not commands. */
class WeaponLibrary private constructor(val entries: List<WeaponDisplay>) {
    val liveEnabled = false
    val categories = entries.groupingBy { it.category }.eachCount()
    fun search(query: String = "", category: String? = null): List<WeaponDisplay> {
        require(query.length <= 256)
        val words = query.trim().lowercase(Locale.ROOT).split(Regex("\\s+")).filter { it.isNotEmpty() }
        return entries.filter { item -> (category == null || item.category == category) &&
            words.all { it in (item.category + " " + item.name).lowercase(Locale.ROOT) } }
    }
    companion object {
        const val LOADER_HASH = "3739f6677fd591615389b91982ee83f8bdeed63f098465f0f405dda51fb9004c"
        fun importElf(stream: InputStream): WeaponLibrary {
            val (bytes, layout) = DisplayProfiles.read(stream)
            return parse(bytes, layout)
        }
        internal fun parse(bytes: ByteArray, layout: DisplayLayout): WeaponLibrary {
            val b = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
            fun u16(at: Int) = b.getShort(at).toInt() and 65535
            fun label(offset: Int): String {
                require(offset in 1 until layout.textSize && bytes[layout.text + offset - 1] == 0.toByte())
                val start = layout.text + offset
                var end = start
                while (end < layout.text + layout.textSize && bytes[end] != 0.toByte()) end++
                require(end < layout.text + layout.textSize && end > start)
                return String(bytes, start, end - start, Charsets.UTF_8).replace("&amp;", "&")
            }
            val rows = ArrayList<WeaponDisplay>(layout.weaponCount)
            for (category in 0 until 14) {
                val at = layout.classes + category * 12
                val first = u16(at); val count = u16(at + 2)
                require(first == rows.size && count in 1..(layout.weaponCount - first))
                val name = label(b.getInt(at + 4))
                for (i in first until first + count) {
                    val item = label(u16(layout.weapons + i * 28 + 22))
                    val target = if (SupportedRelease.acceptsHash(layout.hash))
                        B1StudioTarget(B1StudioKind.WEAPON, category, i-first, i, item, name) else null
                    rows.add(WeaponDisplay(i, name, item, target))
                }
            }
            require(rows.size == layout.weaponCount && rows.map { it.name }.distinct().size == layout.weaponCount && rows.map { it.category }.distinct().size == 14)
            return WeaponLibrary(rows.toList())
        }
    }
}
