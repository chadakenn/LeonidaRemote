package dev.leonidaremote.research

import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest
import java.util.Locale

data class AnimationEntry(val id: Int, val category: String, val path: String, val label: String, val route: List<B1AnimationNode> = emptyList()) {
    val truncated: Boolean get() = label.endsWith("~")
}
data class AnimationPage(val rows: List<AnimationEntry>, val total: Int)

/** Local display data only. IDs are tree node ordinals, never game command values. */
class AnimationLibrary private constructor(val fingerprint: String, private val entries: List<AnimationEntry>) {
    private fun norm(s: String) = s.lowercase(Locale.ROOT)
    private val index = entries.map { it to norm(it.path).replace('_', ' ') }
    private val byId = entries.associateBy { it.id }
    val categories = entries.groupingBy { it.category }.eachCount()
    val size = entries.size
    val liveEnabled = false
    fun contains(id: Int) = id in byId
    fun recent(ids: List<Int>, query: String = "", offset: Int = 0, limit: Int = 40): AnimationPage {
        require(query.length <= 256 && offset >= 0 && limit in 1..200)
        val terms = norm(query).replace('_', ' ').trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        val rows = ids.distinct().mapNotNull { byId[it] }.filter { entry -> terms.all { it in norm(entry.path).replace('_', ' ') } }
        return AnimationPage(rows.drop(offset).take(limit), rows.size)
    }
    fun search(query: String = "", category: String? = null, favorites: Set<Int>? = null,
               offset: Int = 0, limit: Int = 50): AnimationPage {
        require(query.length <= 256 && offset >= 0 && limit in 1..200)
        val terms = norm(query).replace('_', ' ').trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        val rows = ArrayList<AnimationEntry>(); var total = 0
        for ((entry, text) in index) {
            if (category != null && entry.category != category) continue
            if (favorites != null && entry.id !in favorites) continue
            if (!terms.all { it in text }) continue
            if (total >= offset && rows.size < limit) rows.add(entry)
            total++
        }
        return AnimationPage(rows, total)
    }
    companion object {
        const val HASH = "3739f6677fd591615389b91982ee83f8bdeed63f098465f0f405dda51fb9004c"
        fun importElf(stream: InputStream): AnimationLibrary {
            val (data, layout) = DisplayProfiles.read(stream)
            return parse(data, layout)
        }
        internal fun parse(data: ByteArray, layout: DisplayLayout): AnimationLibrary {
            val start = layout.animation
            val length = 0x70db85 - 0xacc10
            val hash = layout.hash
            val b = ByteBuffer.wrap(data, start, length).slice().order(ByteOrder.LITTLE_ENDIAN)
            require(b.getInt(0) == 0x314e414c && b.getInt(4) == 1)
            val n = b.getInt(8); val off = b.getInt(12)
            require(n == 108114 && off == 64 && off+n*32 == b.getInt(20))
            val visited = BooleanArray(n); val entries = ArrayList<AnimationEntry>(70119)
            fun label(i: Int): String {
                val at = off+i*32+8
                var len = 0
                while (len < 24 && b.get(at+len).toInt() != 0) len++
                return String(data, start+at, len, Charsets.UTF_8).also { require(it.isNotEmpty()) }
            }
            fun walk(i: Int, category: String, parent: String, depth: Int, route: List<B1AnimationNode>) {
                require(i in 0 until n && !visited[i] && depth < 64)
                visited[i] = true
                val name = label(i); val path = if (parent.isEmpty()) name else "$parent / $name"
                val x = b.getInt(off+i*32); val count = b.getInt(off+i*32+4)
                val next = route + B1AnimationNode(i, x, count, name)
                if (count == 0) entries.add(AnimationEntry(i, category, path, name, next))
                else {
                    require(x > i && x < n && count in 1..(n-x))
                    for (child in x until x+count) walk(child, category, path, depth+1, next)
                }
            }
            for (root in 0 until 14) walk(root, label(root), "", 0, emptyList())
            require(visited.all { it } && entries.size == 70119)
            return AnimationLibrary(hash, entries)
        }
    }
}
