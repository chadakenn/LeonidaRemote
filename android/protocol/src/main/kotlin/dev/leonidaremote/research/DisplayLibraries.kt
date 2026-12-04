package dev.leonidaremote.research

import java.io.InputStream
import java.security.MessageDigest
import java.io.ByteArrayOutputStream

internal data class DisplayLayout(
    val hash: String, val size: Int, val classes: Int, val weapons: Int,
    val text: Int, val textSize: Int, val weaponCount: Int, val animation: Int,
)
internal object DisplayProfiles {
    val layouts = listOf(
        DisplayLayout(WeaponLibrary.LOADER_HASH, 8568568, 0x8b6d0, 0x88ce0, 0x8aff0, 1601, 106, 0xacc10),
        DisplayLayout(LeonidaBuild.V04B_LOADER_SHA256, 8781776, 0xb8300, 0xaf4c0, 0xb2a50, 1696, 111, 0xbfa70),
        DisplayLayout(LeonidaBuild.V04B1_LOADER_SHA256, 8952896, 0xd5360, 0xcc330, 0xcf7c0, 1696, 111, 0xdefb0),
    )
    fun read(stream: InputStream): Pair<ByteArray, DisplayLayout> {
        val max = layouts.maxOf { it.size }
        val out = ByteArrayOutputStream()
        val buf = ByteArray(65536)
        while (true) {
            val n = stream.read(buf)
            if (n < 0) break
            require(n > 0 && out.size() + n <= max) { "Unexpected ELF size. Select an extracted original Leonida ELF, not the ZIP." }
            out.write(buf, 0, n)
        }
        val bytes = out.toByteArray()
        require(layouts.any { it.size == bytes.size }) { "Unsupported ELF size" }
        val hash = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it.toInt() and 255) }
        val layout = layouts.singleOrNull { it.size == bytes.size && it.hash == hash }
            ?: throw IllegalArgumentException("Unsupported Leonida release or modified ELF")
        return bytes to layout
    }
}

/** Original display lists; neither list can run a command. */
class DisplayLibraries(val weapons: WeaponLibrary, val animations: AnimationLibrary) {
    val liveEnabled = false
}
fun importDisplayLibraries(stream: InputStream): DisplayLibraries {
    val (bytes, layout) = DisplayProfiles.read(stream)
    require(SupportedRelease.acceptsHash(layout.hash)) { "Only Leonida v0.4b1 is supported in the app." }
    return DisplayLibraries(WeaponLibrary.parse(bytes, layout), AnimationLibrary.parse(bytes, layout))
}
