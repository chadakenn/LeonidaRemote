package dev.leonidaremote.compatibility

import java.nio.ByteBuffer
import java.nio.ByteOrder
import dev.leonidaremote.loader.sha256Hex

/** Resource identities are display selections, never raw command or mailbox values. */
data class VehiclePart(val hash: Int, val label: String) {
    val identity: String get() = "part:${(hash.toLong() and 0xffffffffL).toString(16).padStart(8, '0')}"
}

enum class WardrobeResourceKind { GARMENT, OUTFIT }
data class WardrobeResource(val kind: WardrobeResourceKind, val hash: Int, val label: String, val variantMetadata: Int,
                            val recordSha256: String) {
    // Matches existing favorites; opaque variant metadata is never treated as a command.
    val identity: String get() = "${kind.name}:$hash"
}

object V05Resources {
    /** Calculated on-device from the user's verified original; no record digest arrays are bundled. */
    fun favoriteCatalogs(release: VerifiedRelease): Map<String, String> {
        val result = release.profile.resources.associate { it.id to it.sha256 }.toMutableMap()
        if (CapabilityRegistry(release.profile).canBrowse("catalog.data")) {
            wardrobe(release).forEach { result["wardrobe:${it.identity}"] = it.recordSha256 }
        }
        return result
    }
    fun vehicleParts(release: VerifiedRelease): List<VehiclePart> {
        require(CapabilityRegistry(release.profile).canBrowse("catalog.vehicle_parts")) { "Vehicle-part format is not reviewed for this release" }
        return UniversalCatalog.read(release, "data").filter { it.category == "Vehicle parts" }.map {
            VehiclePart(it.id.removePrefix("part:").toLong(16).toInt(), it.label)
        }
    }

    fun wardrobe(release: VerifiedRelease): List<WardrobeResource> {
        require(CapabilityRegistry(release.profile).canBrowse("catalog.data"))
        return parseWardrobe(release.resource("data"))
    }

    internal fun parseWardrobe(bytes: ByteArray): List<WardrobeResource> {
        // Reuse the complete format validator before retaining any typed selections.
        val display = UniversalCatalog.parse("LDT1", bytes).associateBy { it.id }
        val b = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        return (0..1).flatMap { table ->
            val kind = if (table == 0) WardrobeResourceKind.GARMENT else WardrobeResourceKind.OUTFIT
            val first = b.getInt(20 + table * 8); val pages = b.getInt(24 + table * 8)
            val result = ArrayList<WardrobeResource>()
            repeat(pages) { page ->
                var pos = (first + page) * 512
                val end = pos + 512
                val count = b.getShort(pos).toInt() and 65535
                pos += 2
                repeat(count) {
                    val recordStart = pos
                    val hash = b.getInt(pos); val metadata = b.getInt(pos + 4)
                    pos += 8
                    val stop = (pos until end).first { bytes[it] == 0.toByte() }
                    val label = display.getValue("${kind.name}:$hash").label
                    result.add(WardrobeResource(kind, hash, label, metadata, sha256Hex(bytes.copyOfRange(recordStart, stop + 1))))
                    pos = stop + 1
                }
            }
            result
        }
    }
}
