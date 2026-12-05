package dev.leonidaremote

import dev.leonidaremote.community.*
import org.junit.Assert.*
import org.junit.Test
import java.nio.file.Files

class CommunityXmlTest {
    private fun read(xml: String) = CommunityXml.read(xml.byteInputStream())
    private fun rejected(xml: String) = assertTrue("Expected XML rejection", runCatching { read(xml) }.isFailure)
    @Test fun documentedSimpleFormatsKeepExactOriginalBytes() {
        val samples = mapOf("<Outfit version=\"1\" name=\"Synthetic\" model=\"0x1234\"><Item hash=\"0012\" variant=\"0\"/></Outfit>" to CommunityKind.OUTFIT,
            "<Vehicle model=\"18446744073709551615\" neon=\"10\"><Part hash=\"0xFEECF001\"/></Vehicle>" to CommunityKind.GARAGE,
            "<Favorites><Model hash=\"0x1234\"/></Favorites>" to CommunityKind.MODELS)
        samples.forEach { (xml, kind) -> val p = read(xml); assertEquals(kind, p.kind); assertEquals(1, p.entries); assertArrayEquals(xml.toByteArray(), p.bytes) }
    }
    @Test fun entitiesDtdCdataNamespacesAndMalformedXmlAreRefused() {
        listOf("<!DOCTYPE Favorites [<!ENTITY secret SYSTEM 'file:///private'>]><Favorites>&secret;</Favorites>",
            "<Favorites><![CDATA[unexpected]]></Favorites>", "<Favorites>", "<Favorites/><Favorites/>",
            "<Favorites xmlns=\"https://example.test\"/>", "<Teleport/>").forEach(::rejected)
    }
    @Test fun limitsAndBadHashesAreRefused() {
        listOf("<Favorites><Model hash=\"0\"/></Favorites>", "<Vehicle model=\"-1\"/>", "<Outfit model=\"1\"><Item hash=\"4294967296\"/></Outfit>",
            "<Favorites version=\"2\"/>", "<Vehicle model=\"1\" neon=\"11\"/>", "<Favorites>" + "<Model hash=\"1\"/>".repeat(256) + "</Favorites>").forEach(::rejected)
    }
    @Test fun teleportTemplateIsMetadataOnlyAndNeverInventsCoordinates() {
        val xml = "<Teleports version=\"2\"><Location name=\"Synthetic place\" author=\"Test\"><OpaqueOriginalRecord>unchanged</OpaqueOriginalRecord></Location></Teleports>"
        val preview = read(xml)
        assertEquals(CommunityKind.TELEPORT, preview.kind); assertEquals("Synthetic place", preview.name)
        assertArrayEquals(xml.toByteArray(), preview.bytes)
        assertTrue(preview.summary.last().contains("unverified"))
        rejected("<Teleports version=\"1\"><Location name=\"Synthetic\"/></Teleports>")
        rejected("<Teleports version=\"2\"/>")
    }
    private fun placement(handle: Int, parent: String? = null, x: String = "1"): String = """<Placement><ModelHash>0x1234</ModelHash><Type>3</Type><InitialHandle>$handle</InitialHandle><PositionRotation><X>$x</X><Y>1</Y><Z>1</Z><Pitch>0</Pitch><Roll>0</Roll><Yaw>0</Yaw></PositionRotation>${if (parent == null) "" else "<Attachment isAttached=\"true\"><AttachedTo>$parent</AttachedTo><X>0</X><Y>0</Y><Z>0</Z><Pitch>0</Pitch><Roll>0</Roll><Yaw>0</Yaw></Attachment>"}</Placement>"""
    @Test fun spoonerRejectsCyclesDanglingParentsNonfiniteCoordinatesAndCapacityOverflow() {
        assertEquals(CommunityKind.MAP, read("<SpoonerPlacements>${placement(1)}</SpoonerPlacements>").kind)
        rejected("<SpoonerPlacements><ReferenceCoords><X>NaN</X><Y>0</Y><Z>0</Z></ReferenceCoords>${placement(1)}</SpoonerPlacements>")
        listOf(placement(1, "2") + placement(2, "1"), placement(1, "9"), placement(1, x = "NaN"), placement(1, x = "12001"),
            placement(1) + placement(1), (1..33).joinToString("") { placement(it) }).forEach { rejected("<SpoonerPlacements>$it</SpoonerPlacements>") }
    }
    @Test fun validatedImportsAndOrganizationSurviveRestartAndCorruptionIsDetected() {
        val folder = Files.createTempDirectory("community-test").toFile()
        try {
            val store = CommunityStore(folder)
            val xml = "<Favorites name=\"Synthetic\"><Model hash=\"1\"/></Favorites>"
            val r = store.import(xml.byteInputStream()); store.organize(r.hash, "Testing", true)
            store.import(xml.byteInputStream()); assertEquals(1, store.records().size)
            val reopened = CommunityStore(folder)
            assertTrue(reopened.records().single().favorite); assertEquals("Testing", reopened.records().single().category)
            assertArrayEquals(xml.toByteArray(), reopened.preview(r.hash).bytes)
            assertTrue(runCatching { store.import("<Outfit/>".byteInputStream()) }.isFailure)
            assertEquals(1, store.records().size)
            folder.resolve("${r.hash}.xml").writeText("<Favorites/>")
            assertTrue(runCatching { reopened.preview(r.hash) }.isFailure)
        } finally { folder.deleteRecursively() }
    }
}
