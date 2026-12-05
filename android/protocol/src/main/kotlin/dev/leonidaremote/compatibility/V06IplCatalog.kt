package dev.leonidaremote.compatibility

import dev.leonidaremote.loader.sha256Hex
import dev.leonidaremote.research.LeonidaBuild
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.CodingErrorAction

/** Display-only group/row labels in the exact original LHM1 block. Opaque fields and links are never commands. */
object V06IplCatalog {
    const val OFFSET = 14442064
    const val SIZE = 131280
    const val SHA256 = "b71213927036426ce619e41551cbfbe2ef182213879b2afbbb876a0cbac613ad"
    fun read(release: VerifiedRelease): List<UniversalCatalogEntry> {
        require(release.profile.reviewed && release.profile.loaderSha256 == LeonidaBuild.V06_LOADER_SHA256)
        require(release.matchesWindow(OFFSET, SIZE, SHA256)) { "IPL resource changed" }
        val out = java.io.ByteArrayOutputStream(release.profile.loaderSize)
        release.copyLoaderTo(out)
        return parse(out.toByteArray().copyOfRange(OFFSET, OFFSET + SIZE))
    }
    internal fun parse(bytes: ByteArray): List<UniversalCatalogEntry> {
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
        val result = ArrayList<UniversalCatalogEntry>(rows)
        repeat(groups) { group ->
            val at = groupOffset + group*32
            val first = b.getInt(at); val count = b.getInt(at+4)
            require(first == result.size && count > 0 && first.toLong()+count <= rows)
            val category = label(at+8,at+32)
            repeat(count) { i ->
                val index = first+i; val row = rowOffset+index*64
                result.add(UniversalCatalogEntry("ipl:$index",label(row+32,row+64),category,
                    "Original record SHA-256: ${sha256Hex(bytes.copyOfRange(row,row+64))}. Load from the original IPL Menu; runtime fields are not decoded."))
            }
        }
        require(result.size == rows)
        return result
    }
}
