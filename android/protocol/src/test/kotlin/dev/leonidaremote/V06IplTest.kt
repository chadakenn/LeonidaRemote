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
        assertTrue(row.detail.contains("not decoded"))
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
        val rows = V06IplCatalog.read(release)
        assertEquals(1729,rows.size); assertEquals(11,rows.map { it.category }.distinct().size)
        assertEquals(1729,rows.map { it.id }.distinct().size)
        val favorite = FavoriteIdentities.create("IPL", rows.first().id, "v0.6", emptyMap())
        assertTrue(favorite.availableIn("v0.6",emptyMap())); assertFalse(favorite.availableIn("v0.5b",emptyMap()))
    }
}
