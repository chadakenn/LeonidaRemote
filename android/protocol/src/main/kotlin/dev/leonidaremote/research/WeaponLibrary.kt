package dev.leonidaremote.research

import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest
import java.util.Locale

data class WeaponDisplay(val ordinal: Int, val category: String, val name: String)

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
        private const val SIZE = 8568568
        private const val MENU_FILE_START = 0x19720
        private const val CLASS_FILE = MENU_FILE_START + 0x1000 + 0x70fb0
        private const val WEAPON_FILE = MENU_FILE_START + 0x1000 + 0x6e5c0
        private const val TEXT_FILE = MENU_FILE_START + 0x1000 + 0x708d0
        private const val TEXT_SIZE = 1601
        fun importElf(stream: InputStream): WeaponLibrary {
            val bytes = ByteArray(SIZE)
            var position = 0
            while (position < SIZE) {
                val count = stream.read(bytes, position, SIZE - position)
                require(count > 0) { "Incomplete ELF" }
                position += count
            }
            require(stream.read() == -1) { "Unexpected ELF size" }
            val hash = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it.toInt() and 255) }
            require(hash == LOADER_HASH) { "Unsupported Leonida release" }
            val b = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
            fun u16(at: Int) = b.getShort(at).toInt() and 65535
            fun label(offset: Int): String {
                require(offset in 1 until TEXT_SIZE && bytes[TEXT_FILE + offset - 1] == 0.toByte())
                val start = TEXT_FILE + offset
                var end = start
                while (end < TEXT_FILE + TEXT_SIZE && bytes[end] != 0.toByte()) end++
                require(end < TEXT_FILE + TEXT_SIZE && end > start)
                return String(bytes, start, end - start, Charsets.UTF_8).replace("&amp;", "&")
            }
            val rows = ArrayList<WeaponDisplay>(106)
            for (category in 0 until 14) {
                val at = CLASS_FILE + category * 12
                val first = u16(at); val count = u16(at + 2)
                require(first == rows.size && count in 1..(106 - first))
                val name = label(b.getInt(at + 4))
                for (i in first until first + count) {
                    rows.add(WeaponDisplay(i, name, label(u16(WEAPON_FILE + i * 28 + 22))))
                }
            }
            require(rows.size == 106 && rows.map { it.name }.distinct().size == 106 && rows.map { it.category }.distinct().size == 14)
            return WeaponLibrary(rows.toList())
        }
    }
}
