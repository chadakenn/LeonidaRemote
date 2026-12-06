package dev.leonidaremote

import dev.leonidaremote.compatibility.*
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

class V06IplTest {
    private fun fixture(): ByteArray {
        val bytes = ByteArray(160)
        "LHM1".toByteArray().copyInto(bytes)
        val b = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        b.putInt(4,1); b.putInt(8,160); b.putInt(16,1); b.putInt(20,64); b.putInt(24,1); b.putInt(28,96)
        b.putInt(32,64); b.putInt(36,0); b.putInt(40,160); b.putInt(64,0); b.putInt(68,1)
        "Synthetic group".toByteArray().copyInto(bytes,72); "Synthetic label".toByteArray().copyInto(bytes,128)
        return bytes
    }
    @Test fun labelsAreBoundedAndDoNotExposeOpaqueRuntimeFieldsAsActions() {
        val row = V06IplCatalog.parse(fixture()).single()
        assertEquals("Synthetic label",row.label); assertEquals("Synthetic group",row.category); assertEquals("ipl:0",row.id)
        assertTrue(row.detail.contains("not coordinates"))
        assertEquals(0, V06IplCatalog.parseCatalog(fixture()).repeatedRecords)
    }
    @Test fun repeatedRowsStayInEveryGroup() {
        val bytes = ByteArray(256)
        "LHM1".toByteArray().copyInto(bytes)
        val b = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        b.putInt(4, 1); b.putInt(8, 256); b.putInt(16, 2); b.putInt(20, 64); b.putInt(24, 2); b.putInt(28, 128)
        b.putInt(32, 64); b.putInt(36, 0); b.putInt(40, 256)
        b.putInt(64, 0); b.putInt(68, 1); "Alpha".toByteArray().copyInto(bytes, 72)
        b.putInt(96, 1); b.putInt(100, 1); "Beta".toByteArray().copyInto(bytes, 104)
        "Same place".toByteArray().copyInto(bytes, 160)
        bytes.copyOfRange(128, 192).copyInto(bytes, 192)
        val catalog = V06IplCatalog.parseCatalog(bytes)
        assertEquals(listOf("ipl:0", "ipl:1"), catalog.entries.map { it.id })
        assertEquals(listOf("Alpha", "Beta"), catalog.entries.map { it.category })
        assertEquals(1, catalog.repeatedRecords)
        assertEquals(1, catalog.distinctRecords)
        assertTrue(catalog.entries.all { it.detail.contains("Group membership kept") })
        assertTrue(catalog.entries[0].detail.contains("ipl:1 in Beta"))
        assertFalse(catalog.entries[0].detail.contains("coordinate:") || catalog.entries[0].detail.contains("X="))
    }
    @Test fun changedRangesAndInvalidLabelsAreRefused() {
        for (offset in listOf(8,20,24,28,32,36,40,64,68)) {
            val bytes = fixture(); ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).putInt(offset,Int.MAX_VALUE)
            assertTrue(runCatching { V06IplCatalog.parse(bytes) }.isFailure)
        }
        val bytes = fixture(); bytes[128] = 0xff.toByte()
        assertTrue(runCatching { V06IplCatalog.parse(bytes) }.isFailure)
    }
    @Test fun privateOriginalLabelsAndGroupsMatchIndependentlyReviewedCounts() {
        val folder = System.getenv("LEONIDA_RESOURCES")?.let(::File)
        assumeTrue(folder?.isDirectory == true)
        val release = File(folder,"LeonidaMenu_v0.6.zip").inputStream().use { UniversalReleaseImporter.read(it) }
        val catalog = V06IplCatalog.describe(release)
        val rows = catalog.entries
        assertEquals(1729, rows.size); assertEquals(11, catalog.groupNames.size)
        assertEquals(1689, catalog.distinctRecords); assertEquals(40, catalog.repeatedRecords)
        assertEquals(1729, rows.map { it.id }.distinct().size)
        assertEquals(80, rows.count { it.detail.contains("Group membership kept") })
        assertSame(catalog, V06IplCatalog.describe(release))
        val favorite = FavoriteIdentities.create("IPL", rows.first().id, "v0.6", emptyMap())
        assertTrue(favorite.availableIn("v0.6",emptyMap())); assertFalse(favorite.availableIn("v0.5b",emptyMap()))
    }
}
