package dev.leonidaremote

import dev.leonidaremote.compatibility.*
import dev.leonidaremote.loader.sha256Hex
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

class V05ResourcesTest {
    private fun rejected(block: () -> Unit) { assertTrue("Expected malformed resource rejection", runCatching(block).isFailure) }
    private fun data(): ByteArray = ByteArray(11 * 512).also { bytes ->
        "LDT1".toByteArray().copyInto(bytes)
        val b = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        b.putInt(4, bytes.size); b.putInt(12, 512); b.putInt(16, 10)
        repeat(10) { table -> b.putInt(20 + table * 8, table + 1); b.putInt(24 + table * 8, 1) }
        b.putShort(512, 1.toShort()); b.putInt(514, -123); b.putInt(518, 0x11223344)
        b.putShort(1024, 1.toShort()); b.putInt(1026, 456); b.putInt(1030, 2)
        "Synthetic outfit".toByteArray().copyInto(bytes, 1034)
        b.putShort(5120, 3.toShort())
        listOf(1, Int.MIN_VALUE, -1).forEachIndexed { index, id ->
            b.putInt(5122 + index * 6, id)
            bytes[5126 + index * 6] = ('A'.code + index).toByte()
        }
    }

    @Test fun tenthTableRequiresReviewedCapabilityAndUsesUnsignedIdentities() {
        assertTrue(UniversalCatalog.parse("LDT1", data()).none { it.category == "Vehicle parts" })
        val parts = UniversalCatalog.parse("LDT1", data(), includeVehicleParts = true).filter { it.category == "Vehicle parts" }
        assertEquals(listOf("part:00000001", "part:80000000", "part:ffffffff"), parts.map { it.id })
        assertEquals("part:ffffffff", VehiclePart(-1, "Synthetic").identity)
    }

    @Test fun changedOrCorruptVehiclePartRecordsAreRefused() {
        val corruptions: List<(ByteArray) -> Unit> = listOf(
            { ByteBuffer.wrap(it).order(ByteOrder.LITTLE_ENDIAN).putInt(5122, 0) },
            { ByteBuffer.wrap(it).order(ByteOrder.LITTLE_ENDIAN).putInt(5128, 1) },
            { ByteBuffer.wrap(it).order(ByteOrder.LITTLE_ENDIAN).putInt(5134, 1) },
            { ByteBuffer.wrap(it).order(ByteOrder.LITTLE_ENDIAN).putShort(5120, 103.toShort()) },
            { it[5126] = 0xff.toByte() },
            { it[5631] = 1 },
            { for (i in 5126 until 5632) it[i] = 65 },
        )
        corruptions.forEach { corrupt -> rejected { UniversalCatalog.parse("LDT1", data().also(corrupt), includeVehicleParts = true) } }
    }

    @Test fun wardrobePreservesOriginalHashMetadataAndLegacyFavoriteIds() {
        val rows = V05Resources.parseWardrobe(data())
        assertEquals(listOf("GARMENT:-123", "OUTFIT:456"), rows.map { it.identity })
        assertEquals(0x11223344, rows[0].variantMetadata)
        assertEquals("Garment 0xFFFFFF85", rows[0].label)
        assertEquals("Synthetic outfit", rows[1].label)
        assertEquals(sha256Hex(data().copyOfRange(514, 523)), rows[0].recordSha256)
        assertEquals(rows[0].identity, V05Resources.parseWardrobe(data().also {
            ByteBuffer.wrap(it).order(ByteOrder.LITTLE_ENDIAN).putInt(518, 99)
        })[0].identity)
        assertNotEquals(rows[0].recordSha256, V05Resources.parseWardrobe(data().also {
            ByteBuffer.wrap(it).order(ByteOrder.LITTLE_ENDIAN).putInt(518, 99)
        })[0].recordSha256)
        rejected { V05Resources.parseWardrobe(data().also { ByteBuffer.wrap(it).order(ByteOrder.LITTLE_ENDIAN).putInt(514, 0) }) }
    }

    @Test fun optionalOriginalsVerifyEveryVehiclePartAndWardrobeRecord() {
        val folder = System.getenv("LEONIDA_RESOURCES")?.let(::File)
        assumeTrue("Set LEONIDA_RESOURCES for private original checks", folder?.isDirectory == true)
        var previousWardrobe: Map<String, String>? = null
        for (version in listOf("v0.4b1", "v0.5b")) {
            val release = File(folder, "LeonidaMenu_$version.zip").inputStream().use { UniversalReleaseImporter.read(it) }
            val wardrobe = V05Resources.wardrobe(release)
            assertEquals(if (version == "v0.5b") 12352 else 12337, wardrobe.count { it.kind == WardrobeResourceKind.GARMENT })
            assertEquals(1404, wardrobe.count { it.kind == WardrobeResourceKind.OUTFIT })
            assertEquals(wardrobe.size, wardrobe.map { it.identity }.distinct().size)
            val fingerprints = V05Resources.favoriteCatalogs(release).filterKeys { it.startsWith("wardrobe:") }
            previousWardrobe?.let { old ->
                assertEquals(15, fingerprints.size - old.size)
                assertTrue(old.all { (identity, digest) -> fingerprints[identity] == digest })
            }
            previousWardrobe = fingerprints
            if (version == "v0.5b") {
                val parts = UniversalCatalog.parse("LDT1", release.resource("data"), includeVehicleParts = true).filter { it.category == "Vehicle parts" }
                assertEquals(3568, parts.size)
                assertEquals(3568, parts.map { it.id }.distinct().size)
            }
        }
    }
}
