package dev.leonidaremote

import dev.leonidaremote.community.*
import dev.leonidaremote.loader.sha256Hex
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test
import java.nio.file.Files

class CommunityXmlTest {
    private val storedJson = Json { encodeDefaults = true }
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
    @Test fun metadataEditKeepsASeparateOriginalAndBatchRejectsBadFiles() {
        val folder = Files.createTempDirectory("community-test").toFile()
        try {
            val store = CommunityStore(folder)
            val xml = "<Outfit version=\"1\" name=\"Old\" author=\"A\" model=\"0x1\"><Item hash=\"2\"/></Outfit>"
            val saved = store.import(xml.byteInputStream())
            val edited = store.saveMetadata(saved.hash, "New", "B")
            assertNotEquals(saved.hash, edited.hash)
            assertArrayEquals(xml.toByteArray(), store.preview(saved.hash).bytes)
            assertEquals("New", store.preview(edited.hash).name)
            assertTrue(store.preview(edited.hash).bytes.decodeToString().contains("<Item hash=\"2\"/>"))
            assertTrue(runCatching { CommunityXml.editedMetadata("<Favorites name=\"N\"><Model hash=\"1\"/></Favorites>".toByteArray(), "N", "A") }.isFailure)
            val oversized = ("<Favorites>" + " ".repeat(CommunityXml.MAX_BYTES) + "</Favorites>").byteInputStream()
            val batch = store.importBatch(listOf(
                "again.xml" to xml.byteInputStream(),
                "broken.xml" to "<Outfit/>".byteInputStream(),
                "huge.xml" to oversized,
            ))
            assertTrue(batch.single { it.source == "again.xml" }.duplicate)
            assertEquals(2, batch.count { it.error != null })
            assertEquals(2, store.records().size)
            assertArrayEquals(xml.toByteArray(), store.preview(saved.hash).bytes)
        } finally { folder.deleteRecursively() }
    }
    @Test fun foldersBackupAndLegacyIndexRoundTrip() {
        val folder = Files.createTempDirectory("community-test").toFile()
        val restored = Files.createTempDirectory("community-restore").toFile()
        try {
            val xml = "<Favorites name=\"Synthetic\" author=\"A\"><Model hash=\"1\"/></Favorites>"
            val store = CommunityStore(folder)
            val record = store.import(xml.byteInputStream())
            store.organize(record.hash, "Testing", true, "Garage")
            assertEquals("Garage", store.records().single().folder)
            val backup = java.io.ByteArrayOutputStream()
            store.backup(backup)
            assertTrue(backup.size() <= CommunityStore.MAX_COMPRESSED_BYTES)
            val target = CommunityStore(restored)
            val report = target.restore(backup.toByteArray().inputStream())
            assertEquals(1, report.added)
            assertEquals("Garage", target.records().single().folder)
            assertTrue(target.records().single().favorite)
            assertArrayEquals(xml.toByteArray(), target.preview(record.hash).bytes)
            val again = target.restore(backup.toByteArray().inputStream())
            assertEquals(0, again.added)
            assertEquals(1, again.duplicates)
            assertEquals(1, target.records().size)
            val hostile = java.util.zip.ZipOutputStream(java.io.ByteArrayOutputStream()).let { zipOut ->
                val bytes = java.io.ByteArrayOutputStream()
                java.util.zip.ZipOutputStream(bytes).use { zip ->
                    zip.putNextEntry(java.util.zip.ZipEntry("../index.json")); zip.write("{}".toByteArray()); zip.closeEntry()
                }
                bytes.toByteArray()
            }
            assertTrue(runCatching { target.restore(hostile.inputStream()) }.isFailure)
            assertEquals(1, target.records().size)
            val oldFolder = Files.createTempDirectory("community-old").toFile()
            try {
                oldFolder.resolve("${record.hash}.xml").writeBytes(xml.toByteArray())
                oldFolder.resolve("index.json").writeText("""{"schemaVersion":1,"records":[{"hash":"${record.hash}","kind":"MODELS","name":"Synthetic","author":"A","entries":1,"category":"Old","favorite":true}]}""")
                val old = CommunityStore(oldFolder).records().single()
                assertEquals("", old.folder)
                assertEquals(0L, old.addedAt)
                assertTrue(old.favorite)
                assertEquals("Old", old.category)
            } finally { oldFolder.deleteRecursively() }
        } finally { folder.deleteRecursively(); restored.deleteRecursively() }
    }

    @Test fun restoreChecksHashAndIndexBeforeImportAndKeepsLocalMetadata() {
        val source = Files.createTempDirectory("community-source").toFile()
        val library = Files.createTempDirectory("community-library").toFile()
        val fresh = Files.createTempDirectory("community-fresh").toFile()
        val metaDir = Files.createTempDirectory("community-meta").toFile()
        try {
            val xml = "<Favorites name=\"Synthetic\" author=\"A\"><Model hash=\"1\"/></Favorites>"
            val other = "<Favorites name=\"Other\" author=\"B\"><Model hash=\"2\"/></Favorites>"
            val store = CommunityStore(source)
            val record = store.import(xml.byteInputStream())
            store.organize(record.hash, "Testing", true, "Garage")
            val addedAt = store.records().single().addedAt
            val backup = java.io.ByteArrayOutputStream().also { store.backup(it) }.toByteArray()
            assertTrue(backup.size <= CommunityStore.MAX_COMPRESSED_BYTES)
            val target = CommunityStore(library)
            val keeper = target.import(other.byteInputStream())
            target.organize(keeper.hash, "Kept", false, "Phone")
            val before = target.records().single()
            val good = xml.toByteArray()
            val goodHash = sha256Hex(good)
            assertTrue(runCatching { target.restore(zipOf(listOf(
                "$goodHash.xml" to "not-xml".toByteArray(),
                "index.json" to indexJson(listOf(indexRecord(goodHash, addedAt))),
            )).inputStream()) }.isFailure)
            assertTrue(runCatching { target.restore(zipOf(listOf(
                "index.json" to indexJson(listOf(indexRecord(goodHash, addedAt)), schemaVersion = 2),
                "$goodHash.xml" to good,
            )).inputStream()) }.isFailure)
            assertTrue(runCatching { target.restore(zipOf(listOf(
                "index.json" to """{"schemaVersion":1,"schemaVersion":1,"records":[]}""".toByteArray(),
            )).inputStream()) }.isFailure)
            assertTrue(runCatching { target.restore(zipOf(listOf(
                "index.json" to indexJson(emptyList()),
                "$goodHash.xml" to good,
            )).inputStream()) }.isFailure)
            assertTrue(runCatching { target.restore(zipOf(listOf(
                "index.json" to indexJson(listOf(indexRecord(goodHash, addedAt, folder = "a/b"))),
                "$goodHash.xml" to good,
            )).inputStream()) }.isFailure)
            assertTrue(runCatching { target.restore(zipOf(listOf("$goodHash.xml" to good)).inputStream()) }.isFailure)
            assertEquals(before, target.records().single())
            val malformed = ByteArray(24) { it.toByte() }
            val malformedHash = sha256Hex(malformed)
            val partial = CommunityStore(fresh).restore(zipOf(listOf(
                "index.json" to indexJson(listOf(indexRecord(goodHash, addedAt), indexRecord(malformedHash, 6, entries = 0, name = "Bad"))),
                "$goodHash.xml" to good,
                "$malformedHash.xml" to malformed,
            )).inputStream())
            assertEquals(1, partial.added)
            assertEquals(1, partial.rejected)
            assertEquals("Garage", CommunityStore(fresh).records().single().folder)
            val meta = CommunityStore(metaDir)
            val first = meta.restore(backup.inputStream())
            assertEquals(1, first.added)
            assertEquals(addedAt, meta.records().single().addedAt)
            meta.organize(goodHash, "Local", false, "Phone")
            val indexFile = java.io.File(metaDir, "index.json")
            indexFile.writeText(indexFile.readText().replace("\"addedAt\":$addedAt", "\"addedAt\":42"))
            val reopened = CommunityStore(metaDir)
            assertEquals(42L, reopened.records().single().addedAt)
            val again = reopened.restore(backup.inputStream())
            assertEquals(0, again.added)
            assertEquals(1, again.duplicates)
            val saved = reopened.records().single()
            assertEquals("Local", saved.category)
            assertEquals("Phone", saved.folder)
            assertFalse(saved.favorite)
            assertEquals(42L, saved.addedAt)
            assertArrayEquals(good, reopened.preview(goodHash).bytes)
            val merged = target.restore(backup.inputStream())
            assertEquals(1, merged.added)
            assertEquals(0, merged.duplicates)
            assertEquals(2, target.records().size)
            assertEquals(before, target.records().single { it.hash == keeper.hash })
            assertEquals("Garage", target.records().single { it.hash == goodHash }.folder)
        } finally {
            source.deleteRecursively(); library.deleteRecursively(); fresh.deleteRecursively(); metaDir.deleteRecursively()
        }
    }

    @Test fun restoreEnforcesAggregateSizeLimits() {
        assertEquals(1201, CommunityStore.MAX_ENTRIES)
        assertEquals(512 * 1024, CommunityStore.MAX_INDEX_BYTES)
        assertEquals(512L * 1024 + 1200L * CommunityXml.MAX_BYTES, CommunityStore.MAX_DECOMPRESSED_BYTES)
        assertEquals(CommunityStore.MAX_DECOMPRESSED_BYTES + 1024L * 1024, CommunityStore.MAX_COMPRESSED_BYTES)
        val source = Files.createTempDirectory("community-limit-source").toFile()
        val library = Files.createTempDirectory("community-limit-library").toFile()
        val accepted = Files.createTempDirectory("community-limit-ok").toFile()
        val productionDir = Files.createTempDirectory("community-limit-prod").toFile()
        try {
            val xml = "<Favorites name=\"Synthetic\" author=\"A\"><Model hash=\"1\"/></Favorites>"
            val store = CommunityStore(source)
            val record = store.import(xml.byteInputStream())
            store.organize(record.hash, "Testing", true, "Garage")
            val backup = java.io.ByteArrayOutputStream().also { store.backup(it) }.toByteArray()
            val inflated = java.io.File(source, "index.json").length() + java.io.File(source, "${record.hash}.xml").length()
            val target = CommunityStore(library)
            val keeper = target.import("<Favorites name=\"Keeper\" author=\"K\"><Model hash=\"9\"/></Favorites>".byteInputStream())
            val before = target.records().single()
            assertTrue(runCatching { target.restoreLimited(backup.inputStream(), backup.size.toLong() - 1, CommunityStore.MAX_DECOMPRESSED_BYTES) }.isFailure)
            assertEquals(before, target.records().single())
            assertTrue(runCatching { target.restoreLimited(backup.inputStream(), CommunityStore.MAX_COMPRESSED_BYTES, inflated - 1) }.isFailure)
            assertEquals(before, target.records().single())
            assertArrayEquals("<Favorites name=\"Keeper\" author=\"K\"><Model hash=\"9\"/></Favorites>".toByteArray(), target.preview(keeper.hash).bytes)
            val report = CommunityStore(accepted).restoreLimited(backup.inputStream(), backup.size.toLong(), inflated)
            assertEquals(1, report.added)
            assertEquals("Garage", CommunityStore(accepted).records().single().folder)
            assertTrue(CommunityStore(accepted).records().single().favorite)
            assertArrayEquals(xml.toByteArray(), CommunityStore(accepted).preview(record.hash).bytes)
            val production = CommunityStore(productionDir)
            assertEquals(1, production.restore(backup.inputStream()).added)
            assertEquals(record.hash, production.records().single().hash)
        } finally {
            source.deleteRecursively(); library.deleteRecursively(); accepted.deleteRecursively(); productionDir.deleteRecursively()
        }
    }

    @Test fun legalOrganizationMustNotPublishAnUnreadableIndex() {
        val root = Files.createTempDirectory("release-review-index-").toFile()
        val copy = Files.createTempDirectory("release-review-restore-").toFile()
        try {
            val name = "n".repeat(31); val author = "a".repeat(31)
            val position = "<PositionRotation><X>0</X><Y>0</Y><Z>0</Z><Pitch>0</Pitch><Roll>0</Roll><Yaw>0</Yaw></PositionRotation>"
            val placement = "<Placement><ModelHash>1</ModelHash><Type>3</Type>$position</Placement>"
            val templates = listOf(
                "<Outfit name=\"$name\" author=\"$author\" model=\"1\"/>",
                "<Vehicle name=\"$name\" author=\"$author\" model=\"1\"/>",
                "<Favorites name=\"$name\" author=\"$author\"><Model hash=\"1\"/></Favorites>",
                "<SpoonerPlacements name=\"$name\" author=\"$author\">$placement</SpoonerPlacements>",
                "<Vehicle name=\"$name\" author=\"$author\"><ModelHash>1</ModelHash><Type>2</Type></Vehicle>",
                "<Teleports version=\"2\"><Location name=\"$name\" author=\"$author\"/></Teleports>",
            )
            val previews = templates.map { CommunityXml.read(it.byteInputStream()) }
            val wide = "\u754c".repeat(40)
            val records = (0 until 1200).map { i ->
                val preview = previews[i % 6]
                val bytes = (templates[i % 6] + "<!--$i-->").toByteArray()
                val hash = sha256Hex(bytes)
                root.resolve("$hash.xml").writeBytes(bytes)
                CommunityRecord(hash, preview.kind.name, preview.name, preview.author, preview.entries, category = wide, favorite = true, addedAt = 1)
            }
            val index = root.resolve("index.json")
            index.writeText("{\"schemaVersion\":1,\"records\":" + storedJson.encodeToString(records) + "}")
            assertTrue(index.length() <= 512 * 1024)
            val store = CommunityStore(root)
            assertEquals(1200, store.records().size)
            records.forEachIndexed { i, record ->
                store.organize(record.hash, record.category, record.favorite, wide)
                if (index.length() > 512 * 1024) {
                    val reopen = runCatching { CommunityStore(root).records() }.exceptionOrNull()
                    throw AssertionError("Legal organization $i published ${index.length()} bytes; reopening library: ${reopen?.message}")
                }
                assertEquals(1200, CommunityStore(root).records().size)
            }
            val saved = CommunityStore(root).records()
            assertEquals(1200, saved.size)
            assertTrue(saved.all { it.folder == wide && it.category == wide && it.favorite })
            assertTrue(index.length() <= CommunityStore.MAX_INDEX_BYTES)
            val backup = java.io.ByteArrayOutputStream().also { CommunityStore(root).backup(it) }.toByteArray()
            val report = CommunityStore(copy).restore(backup.inputStream())
            assertEquals(1200, report.added)
            assertEquals(saved, CommunityStore(copy).records())
            assertEquals(1200, CommunityStore(copy).records().size)
        } finally { root.deleteRecursively(); copy.deleteRecursively() }
    }

    @Test fun maximumLibraryRemainsReadableAfterRestart() {
        assertEquals(listOf(CommunityKind.OUTFIT, CommunityKind.GARAGE, CommunityKind.MODELS, CommunityKind.MAP,
            CommunityKind.BUILD, CommunityKind.TELEPORT), CommunityKind.entries)
        val wide = "\u754c".repeat(40)
        val worst = (0 until 1200).map { index ->
            CommunityRecord("%064x".format(index), CommunityKind.TELEPORT.name, "\"".repeat(31), "\\".repeat(31), 255,
                wide, favorite = false, folder = wide, addedAt = Long.MAX_VALUE)
        }
        val legacy = ("{\"schemaVersion\":1,\"records\":" + storedJson.encodeToString(worst) + "}").toByteArray()
        assertTrue(legacy.size > CommunityStore.MAX_INDEX_BYTES)
        assertTrue(legacy.size <= CommunityStore.LEGACY_INDEX_BYTES)
        val encoded = encodeCommunityIndex(worst, CommunityStore.MAX_INDEX_BYTES)
        assertTrue(encoded.size <= CommunityStore.MAX_INDEX_BYTES)
        assertEquals(worst, decodeCommunityIndex(encoded))
        val root = Files.createTempDirectory("community-max-index").toFile()
        try {
            val index = root.resolve("index.json")
            index.writeBytes(legacy)
            assertEquals(worst, CommunityStore(root).records())
            assertTrue(index.length() <= CommunityStore.MAX_INDEX_BYTES)
            val rewritten = index.readBytes()
            assertEquals(worst, CommunityStore(root).records())
            assertArrayEquals(rewritten, index.readBytes())
        } finally { root.deleteRecursively() }
    }

    @Test fun failedIndexWritePreservesThePreviousLibrary() {
        val root = Files.createTempDirectory("community-index-refuse").toFile()
        try {
            val xml = "<Favorites name=\"Synthetic\" author=\"A\"><Model hash=\"1\"/></Favorites>"
            val store = CommunityStore(root)
            val record = store.import(xml.byteInputStream())
            store.organize(record.hash, "Testing", true, "Garage")
            val before = root.resolve("index.json").readBytes()
            val names = root.list()!!.sorted()
            val tight = CommunityStore(root, 32)
            val wide = "\u754c".repeat(40)
            val refused = runCatching { tight.organize(record.hash, wide, true, wide) }.exceptionOrNull()
            assertTrue(refused?.message?.contains("exceeds its limit") == true)
            assertTrue(runCatching { tight.import("<Favorites name=\"Other\" author=\"B\"><Model hash=\"2\"/></Favorites>".byteInputStream()) }.isFailure)
            assertTrue(runCatching { tight.saveMetadata(record.hash, "New", "B") }.isFailure)
            val outfit = "<Outfit name=\"Synthetic\" author=\"A\" model=\"1\"/>".toByteArray()
            val outfitHash = sha256Hex(outfit)
            val report = tight.restore(zipOf(listOf(
                "index.json" to indexJson(listOf(indexRecord(outfitHash, 5, name = "Synthetic"))),
                "$outfitHash.xml" to outfit,
            )).inputStream())
            assertEquals(0, report.added)
            assertEquals(1, report.rejected)
            assertArrayEquals(before, root.resolve("index.json").readBytes())
            assertEquals(names, root.list()!!.sorted())
            val reopened = CommunityStore(root).records().single()
            assertEquals(record.hash, reopened.hash)
            assertEquals("Garage", reopened.folder)
            assertEquals("Testing", reopened.category)
            assertTrue(reopened.favorite)
        } finally { root.deleteRecursively() }
    }

    private fun zipOf(entries: List<Pair<String, ByteArray>>): ByteArray {
        val bytes = java.io.ByteArrayOutputStream()
        java.util.zip.ZipOutputStream(bytes).use { zip ->
            entries.forEach { (name, payload) ->
                zip.putNextEntry(java.util.zip.ZipEntry(name))
                zip.write(payload)
                zip.closeEntry()
            }
        }
        return bytes.toByteArray()
    }

    private fun indexRecord(hash: String, addedAt: Long, entries: Int = 1, name: String = "Synthetic", folder: String = "Garage"): String =
        """{"hash":"$hash","kind":"MODELS","name":"$name","author":"A","entries":$entries,"category":"Testing","favorite":true,"folder":"$folder","addedAt":$addedAt}"""

    private fun indexJson(records: List<String>, schemaVersion: Int = 1): ByteArray =
        """{"schemaVersion":$schemaVersion,"records":[${records.joinToString(",")}]}""".toByteArray()
}
