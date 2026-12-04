package dev.leonidaremote

import dev.leonidaremote.compatibility.*
import dev.leonidaremote.loader.sha256Hex
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class UniversalCompatibilityTest {
    private fun rejected(block: () -> Unit) { assertTrue("Expected rejection", runCatching(block).isFailure) }
    private fun synthetic() = CompatibilityProfile(id="synthetic",release="test",loaderSha256="a".repeat(64),loaderSize=1024,
        loaderVersion="1.0",archiveSha256="b".repeat(64),languageSha256="c".repeat(64),reviewed=true)

    @Test fun builtinsPreserveB1AndDoNotEnableV05Commands() {
        val old = CompatibilityProfiles.builtIn.single { it.release == "v0.4b1" }
        val new = CompatibilityProfiles.builtIn.single { it.release == "v0.5b" }
        CapabilityRegistry(old).requireCommand("command.direct", old.loaderSha256)
        rejected { CapabilityRegistry(new).requireCommand("command.direct", new.loaderSha256) }
        rejected { CapabilityRegistry(old).requireCommand("command.direct", new.loaderSha256) }
        rejected { CapabilityRegistry(null).requireCommand("command.direct", old.loaderSha256) }
        rejected { CapabilityRegistry(old.copy(reviewed=false)).requireCommand("command.direct", old.loaderSha256) }
        assertEquals("unsupported", CapabilityRegistry(old).feature("invented.action").status)
        rejected { new.copy(commandAdapter = "v04b1").validate() }
        val announced = listOf("command.direct", "vehicle.stance", "weapon.aimbot", "animation.paired",
            "wardrobe.worn_items", "radio.player", "patches.vi", "catalog.vehicle_parts")
        announced.forEach { rejected { CapabilityRegistry(new).requireCommand(it, new.loaderSha256) } }
        val displayOnly = new.copy(capabilities = listOf(Capability("vehicle.stance", "verified", "display status is not a command")))
        rejected { CapabilityRegistry(displayOnly).requireCommand("vehicle.stance", new.loaderSha256) }
        assertEquals(old.resources.single { it.id=="animations" }.sha256, new.resources.single { it.id=="animations" }.sha256)
        assertEquals(old.resources.single { it.id=="objects" }.sha256, new.resources.single { it.id=="objects" }.sha256)
    }

    @Test fun profilesRejectOverflowsUnknownMappingsDuplicateIdsAndCode() {
        rejected { synthetic().copy(schemaVersion=2).validate() }
        rejected { synthetic().copy(commandAdapter="v04b1").validate() }
        rejected { synthetic().copy(commandAdapter="python").validate() }
        val resource = ResourceSpec("objects","LSP1",Int.MAX_VALUE,100,"a".repeat(64))
        rejected { synthetic().copy(resources=listOf(resource)).validate() }
        rejected { synthetic().copy(resources=listOf(resource.copy(offset=0),resource.copy(offset=128))).validate() }
        rejected { synthetic().copy(capabilities=listOf(Capability("command.direct","verified"))).validate() }
        rejected { CompatibilityProfiles.parse("{\"schemaVersion\":1,\"code\":\"execute\"}") }
        rejected { CompatibilityProfiles.parse("{\"id\":\"a\",\"id\":\"b\"}") }
        rejected { ByteArray(1025).inputStream().readBytesBounded(1024) }
        rejected { VerifiedRelease.read(ByteArray(64).inputStream()) }
    }

    private fun zip(vararg entries: Pair<String,ByteArray>): ByteArray {
        val output = java.io.ByteArrayOutputStream()
        ZipOutputStream(output).use { z -> entries.forEach { (name,bytes) -> z.putNextEntry(ZipEntry(name)); z.write(bytes); z.closeEntry() } }
        return output.toByteArray()
    }
    @Test fun malformedAndUnverifiedArchivesAreRejected() {
        rejected { UniversalReleaseImporter.read(byteArrayOf(1,2).inputStream()) }
        rejected { UniversalReleaseImporter.read(zip("../loader.elf" to byteArrayOf(1)).inputStream()) }
        rejected { UniversalReleaseImporter.read(zip("loader.elf" to byteArrayOf(1),"dir/loader.elf" to byteArrayOf(1)).inputStream()) }
        rejected { UniversalReleaseImporter.read(zip("LOADER.ELF" to byteArrayOf(1),"loader.elf" to byteArrayOf(1)).inputStream()) }
        rejected { UniversalReleaseImporter.read(zip("loader.elf" to byteArrayOf(0x7f,0x45,0x4c,0x46)).inputStream()) }
        rejected { UniversalReleaseImporter.read(zip("notes.txt" to byteArrayOf(1)).inputStream()) }
    }

    private fun objects(): ByteArray = ByteArray(144).also { bytes ->
        "LSP1".toByteArray().copyInto(bytes)
        val b=ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        b.putInt(4,1);b.putInt(8,144);b.putInt(16,1);b.putInt(20,64);b.putInt(24,1);b.putInt(28,96);b.putInt(32,48)
        b.putInt(64,0);b.putInt(68,1)
        "category".toByteArray().copyInto(bytes,72);"item".toByteArray().copyInto(bytes,104)
    }
    @Test fun objectReaderChecksAllRangesAndUtf8() {
        val bytes=objects()
        val row = UniversalCatalog.parse("LSP1", bytes).single()
        assertEquals("catalog:0:0", row.id)
        assertTrue(row.matchesQuery("ITEM"))
        assertFalse(row.matchesQuery("missing"))
        val catalog = List(20000) { UniversalCatalogEntry("id:$it", "Clip_$it", "Dance", "detail") }
        val started = System.nanoTime()
        val found = catalog.filter { it.matchesQuery("clip_12345") }
        val elapsedMs = (System.nanoTime() - started) / 1_000_000
        assertEquals(listOf("id:12345"), found.map { it.id })
        assertTrue("Indexed search took ${elapsedMs}ms", elapsedMs < 500)
        rejected { UniversalCatalog.parse("LSP1",bytes.copyOf(143)) }
        rejected { UniversalCatalog.parse("LSP1",bytes.copyOf().also { ByteBuffer.wrap(it).order(ByteOrder.LITTLE_ENDIAN).putInt(68,Int.MAX_VALUE) }) }
        rejected { UniversalCatalog.parse("LSP1",bytes.copyOf().also { it[104]=0xff.toByte() }) }
        rejected { UniversalCatalog.parse("EXEC",bytes) }
    }

    @Test fun repeatedCatalogReadReusesParsedRows() {
        val resource = objects()
        val elf = ByteArray(64 + resource.size)
        elf[0] = 0x7f; elf[1] = 0x45; elf[2] = 0x4c; elf[3] = 0x46
        resource.copyInto(elf, 64)
        val profile = synthetic().copy(
            id = "leonida-cache-test",
            release = "v9.9",
            loaderSha256 = sha256Hex(elf),
            loaderSize = elf.size,
            resources = listOf(ResourceSpec("objects", "LSP1", 64, resource.size, sha256Hex(resource))),
            capabilities = listOf(Capability("catalog.objects", "verified", "cache test")),
        )
        try {
            CompatibilityProfiles.useVerifiedPack(listOf(profile))
            val release = VerifiedRelease.read(elf.inputStream())
            val first = UniversalCatalog.read(release, "objects")
            val second = UniversalCatalog.read(release, "objects")
            assertSame(first, second)
            assertEquals("item", first.single().label)
        } finally { CompatibilityProfiles.useVerifiedPack(emptyList()) }
    }

    @Test fun dataReaderDoesNotInterpretUnreviewedTablesAndRejectsBrokenPages() {
        val bytes=ByteArray(11*512)
        "LDT1".toByteArray().copyInto(bytes)
        val b=ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        b.putInt(4,bytes.size);b.putInt(12,512);b.putInt(16,10)
        repeat(10) { b.putInt(20+it*8,it+1);b.putInt(24+it*8,1) }
        bytes[10*512]=0xff.toByte() // Unknown table is never interpreted as controls or labels.
        assertTrue(UniversalCatalog.parse("LDT1",bytes).isEmpty())
        rejected { UniversalCatalog.parse("LDT1",bytes.copyOf().also { it[512]=0xff.toByte();it[513]=0x7f }) }
        rejected { UniversalCatalog.parse("LDT1",bytes.copyOf().also { it[1023]=1 }) }
    }

    @Test fun animationReaderRejectsCyclesAndUnreachableRecords() {
        val bytes=ByteArray(64+14*32+8+2)
        "LAN1".toByteArray().copyInto(bytes)
        val b=ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        b.putInt(4,1);b.putInt(8,14);b.putInt(12,64);b.putInt(16,1);b.putInt(20,512);b.putInt(24,520);b.putInt(28,bytes.size)
        repeat(14) { i -> b.putInt(64+i*32,i+100);"entry$i".toByteArray().copyInto(bytes,72+i*32) }
        b.putInt(512,100);b.putInt(516,0);bytes[520]=65
        assertEquals(14,UniversalCatalog.parse("LAN1",bytes).size)
        rejected { UniversalCatalog.parse("LAN1",bytes.copyOf().also { ByteBuffer.wrap(it).order(ByteOrder.LITTLE_ENDIAN).putInt(64,0).putInt(68,1) }) }
        rejected { UniversalCatalog.parse("LAN1",bytes.copyOf().also { it[521]=1 }) }
    }

    @Test fun optionalUserOwnedOriginalsValidateEndToEndWithoutRedistribution() {
        val directory=System.getenv("LEONIDA_RESOURCES")?.let(::File)
        assumeTrue("Set LEONIDA_RESOURCES for private original-file checks",directory?.isDirectory==true)
        listOf("v0.4b1","v0.5b").forEach { version ->
            val file=File(directory,"LeonidaMenu_$version.zip")
            val release=file.inputStream().use { UniversalReleaseImporter.read(it) }
            assertEquals(version,release.profile.release)
            assertEquals(release.profile.archiveSha256,sha256Hex(file.readBytes()))
            assertEquals(70119,UniversalCatalog.read(release,"animations").size)
            assertEquals(13412,UniversalCatalog.read(release,"objects").size)
            val data=UniversalCatalog.read(release,"data")
            assertEquals(1664,data.count { it.category=="Characters" })
            assertEquals(if(version=="v0.5b")12352 else 12337,data.count { it.category=="Garments" })
            assertEquals(2129,data.count { it.category=="Places" || it.category=="Secrets" })
            assertEquals(0, data.count { it.id.startsWith("table:9:") })
        }
    }
}
