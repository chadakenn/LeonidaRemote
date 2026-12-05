package dev.leonidaremote.compatibility

import dev.leonidaremote.loader.sha256Hex
import dev.leonidaremote.research.LeonidaBuild
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.CodingErrorAction

data class IplBrowseCatalog(
    val entries: List<UniversalCatalogEntry>,
    val groupNames: List<String>,
    val storedRows: Int,
    val distinctRecords: Int,
    val repeatedRecords: Int,
)

/** Display-only group/row labels in the exact original LHM1 block. Opaque fields and links are never commands. */
object V06IplCatalog {
    const val OFFSET = 14442064
    const val SIZE = 131280
    const val SHA256 = "b71213927036426ce619e41551cbfbe2ef182213879b2afbbb876a0cbac613ad"
    private val cache = object : java.util.LinkedHashMap<String, IplBrowseCatalog>(4, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, IplBrowseCatalog>?) = size > 2
    }
    fun read(release: VerifiedRelease): List<UniversalCatalogEntry> = describe(release).entries
    fun describe(release: VerifiedRelease): IplBrowseCatalog {
        require(release.profile.reviewed && release.profile.loaderSha256 == LeonidaBuild.V06_LOADER_SHA256)
        val key = release.profile.loaderSha256
        synchronized(cache) { cache[key]?.let { return it } }
        val bytes = release.slice(OFFSET, SIZE)
        require(sha256Hex(bytes) == SHA256) { "IPL resource changed" }
        val parsed = parseCatalog(bytes)
        synchronized(cache) { cache[key] = parsed }
        return parsed
    }
    internal fun parse(bytes: ByteArray): List<UniversalCatalogEntry> = parseCatalog(bytes).entries
    internal fun parseCatalog(bytes: ByteArray): IplBrowseCatalog {
        require(bytes.size in 64..2*1024*1024 && bytes.copyOfRange(0,4).toString(Charsets.US_ASCII) == "LHM1")
        val b = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        val groups = b.getInt(16); val groupOffset = b.getInt(20); val rows = b.getInt(24); val rowOffset = b.getInt(28)
        val stride = b.getInt(32); val links = b.getInt(36); val linkOffset = b.getInt(40)
        require(b.getInt(4) == 1 && b.getInt(8) == bytes.size && (44 until 64).all { bytes[it] == 0.toByte() })
        require(groups in 1..32 && rows in 1..10000 && links in 0..100000 && stride == 64 && groupOffset == 64 &&
            rowOffset.toLong() == 64L + groups*32L && linkOffset.toLong() == rowOffset.toLong()+rows*64L &&
            linkOffset.toLong()+links*8L == bytes.size.toLong()) { "Invalid IPL table ranges" }
        fun label(start: Int, end: Int): String {
            val stop = (start until end).firstOrNull { bytes[it] == 0.toByte() } ?: error("Unterminated IPL label")
            return Charsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT).onUnmappableCharacter(CodingErrorAction.REPORT)
                .decode(ByteBuffer.wrap(bytes,start,stop-start)).toString().also {
                    require(it.isNotBlank() && it.none { c -> c.isISOControl() || Character.getType(c) == Character.FORMAT.toInt() })
                }
        }
        val groupNames = ArrayList<String>(groups)
        val spans = ArrayList<Pair<Int, Int>>(groups)
        repeat(groups) { group ->
            val at = groupOffset + group*32
            val first = b.getInt(at); val count = b.getInt(at+4)
            require(count > 0 && first >= 0 && first.toLong()+count <= rows)
            require(if (spans.isEmpty()) first == 0 else first == spans.last().let { it.first + it.second })
            spans.add(first to count)
            groupNames.add(label(at+8, at+32))
        }
        val hashes = ArrayList<String>(rows)
        val labels = ArrayList<String>(rows)
        repeat(rows) { index ->
            val row = rowOffset + index*64
            hashes.add(sha256Hex(bytes.copyOfRange(row, row+64)))
            labels.add(label(row+32, row+64))
        }
        val owners = HashMap<String, MutableList<Int>>()
        hashes.forEachIndexed { index, hash -> owners.getOrPut(hash) { mutableListOf() }.add(index) }
        val repeatedRecords = owners.values.sumOf { (it.size - 1).coerceAtLeast(0) }
        val result = ArrayList<UniversalCatalogEntry>(rows)
        hashes.forEachIndexed { index, hash ->
            val siblings = owners.getValue(hash)
            val category = groupNames[spans.indexOfFirst { index >= it.first && index < it.first + it.second }]
            val detail = if (siblings.size == 1) {
                "Unique stored record in this group. Undecoded fields are not coordinates or load commands. Record SHA-256: $hash."
            } else {
                val others = siblings.filter { it != index }.joinToString(", ") { other ->
                    val otherGroup = groupNames[spans.indexOfFirst { other >= it.first && other < it.first + it.second }]
                    "ipl:$other in $otherGroup"
                }
                "Repeated record. Also listed as $others. Group membership kept. Undecoded fields are not coordinates or load commands. Record SHA-256: $hash."
            }
            result.add(UniversalCatalogEntry("ipl:$index", labels[index], category, detail))
        }
        require(result.size == rows && result.map { it.id }.distinct().size == rows)
        return IplBrowseCatalog(result, groupNames, rows, owners.size, repeatedRecords)
    }
}
