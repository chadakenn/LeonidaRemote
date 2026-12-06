package dev.leonidaremote

import dev.leonidaremote.compatibility.*
import dev.leonidaremote.research.*
import dev.leonidaremote.loader.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class ReleaseInstallationTest {
    private val b1 get() = CompatibilityProfiles.builtIn.single { it.release == "v0.4b1" }
    private val v05 get() = CompatibilityProfiles.builtIn.single { it.release == "v0.5b" }
    private fun rejected(block: () -> Unit) = assertTrue("Expected rejection", runCatching(block).isFailure)
    private fun archive(vararg entries: Pair<String, ByteArray>): ByteArray = ByteArrayOutputStream().also { out ->
        ZipOutputStream(out).use { z -> entries.forEach { (name, bytes) -> z.putNextEntry(ZipEntry(name)); z.write(bytes); z.closeEntry() } }
    }.toByteArray()
    private fun original(version: String): ReleaseZip {
        val folder = System.getenv("LEONIDA_RESOURCES")
        assumeTrue("Set LEONIDA_RESOURCES for private archive checks", !folder.isNullOrBlank())
        return File(folder, "LeonidaMenu_$version.zip").inputStream().use { ReleaseZip.read(it) }
    }
    private fun payload(slot: String?, filename: String) = ManagedPayload(slot, null, null, filename, null, null, null, null)

    @Test fun malformedUnknownAndAmbiguousArchivesAreRejected() {
        val elf = byteArrayOf(0x7f, 0x45, 0x4c, 0x46, 1, 2)
        listOf(byteArrayOf(1, 2), archive("language.json" to "{}".toByteArray()),
            archive("loader.elf" to elf), archive("../loader.elf" to elf),
            archive("LOADER.ELF" to elf, "loader.elf" to elf),
            archive("a/loader.elf" to elf, "b/loader.elf" to elf),
            archive("a\\loader.elf" to elf), archive("/loader.elf" to elf),
            archive("C:loader.elf" to elf), archive(*Array(129) { "entry$it" to byteArrayOf(1) })
        ).forEach { rejected { ReleaseZip.read(it.inputStream()) } }
    }
    @Test fun corruptCrcAndExcessiveMemberSizesAreRejected() {
        val bytes = byteArrayOf(1,2,3,4)
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            val entry = ZipEntry("loader.elf").also {
                it.method = ZipEntry.STORED; it.size = bytes.size.toLong()
                it.crc = java.util.zip.CRC32().also { crc -> crc.update(bytes) }.value
            }
            zip.putNextEntry(entry); zip.write(bytes); zip.closeEntry()
        }
        val corrupt = out.toByteArray().also { it[14] = (it[14].toInt() xor 1).toByte() }
        val failure = runCatching { ReleaseZip.read(corrupt.inputStream()) }.exceptionOrNull()
        assertTrue(failure is java.util.zip.ZipException)
        rejected { ReleaseZip.read(archive("loader.elf" to ByteArray(CompatibilityProfile.MAX_LOADER_SIZE + 1)).inputStream()) }
    }
    @Test fun selectionUsesOnlyExactProfileAndPreservesOlderEntries() {
        val old = payload("old", ReleaseInstallation.filename(b1))
        val new = payload("new", ReleaseInstallation.filename(v05))
        val modified = payload("test", "LeonidaLoader_v0.5b-test.elf")
        val items = listOf(old, new, modified)
        assertEquals(old, ReleaseInstallation.select(b1, items, "new"))
        assertEquals(new, ReleaseInstallation.select(v05, items, "old"))
        assertEquals(listOf(new), ReleaseInstallation.choices(v05, items))
        assertNull(ReleaseInstallation.select(null, items, "new"))
        assertNull(ReleaseInstallation.select(v05, listOf(old), "old"))
        assertNull(ReleaseInstallation.select(v05, listOf(new, new.copy(slot="second")), "old"))
        assertNull(ReleaseInstallation.select(v05, listOf(new, new.copy(slot="second")), new.launchIdentity))
        assertNull(ReleaseInstallation.select(v05, listOf(new.copy(slot=null)), null))
        rejected { ReleaseInstallation.filename(v05.copy(loaderSha256="a".repeat(64))) }
        assertEquals(3, items.size)
    }
    @Test fun launchSupportDoesNotEnableUnverifiedCommandAdaptersOrDuplicateLaunches() {
        assertNull(ReleaseInstallation.launchRefusal(b1.loaderSha256, null))
        assertNull(ReleaseInstallation.launchRefusal(v05.loaderSha256, null))
        assertNotNull(ReleaseInstallation.launchRefusal(null, null))
        assertNotNull(ReleaseInstallation.launchRefusal("a".repeat(64), null))
        assertNotNull(ReleaseInstallation.launchRefusal(v05.loaderSha256, "v0.4b1"))
        assertNotNull(ReleaseInstallation.launchRefusal(v05.loaderSha256, "v0.5b"))
        rejected { CapabilityRegistry(v05).requireCommand("command.direct", v05.loaderSha256) }
    }
    @Test fun automaticStartupSelectsTheMatchingInstalledVersionOrRefusesSubstitution() {
        val items = listOf(payload("old", ReleaseInstallation.filename(b1)), payload("new", ReleaseInstallation.filename(v05)))
        for (profile in listOf(b1, v05)) {
            val choices = ReleaseInstallation.choices(profile, items)
            val input = StartupInput(false, "10.0.0.8", true, true, 42, LeonidaBuild.TITLE, LeonidaBuild.APP_VERSION,
                false, false, false, true, false, true, choices.size, false, null,
                ReleaseInstallation.launchRefusal(profile.loaderSha256, null) == null)
            assertEquals(StartupAction.LAUNCH, decideStartup(input).action)
            assertEquals(ReleaseInstallation.filename(profile), choices.single().filename)
            val otherOnly = items.filterNot { it in choices }
            assertEquals(StartupAction.NEED_ELF, decideStartup(input.copy(storedMatches = ReleaseInstallation.choices(profile, otherOnly).size)).action)
            assertEquals(StartupAction.WAIT_MENU, decideStartup(input.copy(menuIdentified = true)).action)
        }
    }
    @Test fun reviewedFutureProfilesUseTheSameStorageTransportWithoutEnablingCommands() {
        val future = b1.copy(id="leonida-future-test", release="v0.6b", loaderSha256="a".repeat(64),
            commandAdapter="none", resources=emptyList(), capabilities=emptyList())
        try {
            CompatibilityProfiles.useVerifiedPack(listOf(future))
            assertEquals("LeonidaLoader_v0.6b.elf", ReleaseInstallation.filename(future))
            assertNull(ReleaseInstallation.launchRefusal(future.loaderSha256, null))
            rejected { CapabilityRegistry(future).requireCommand("command.direct", future.loaderSha256) }
            rejected { ReleaseInstallation.filename(future.copy(release="../unsafe")) }
        } finally { CompatibilityProfiles.useVerifiedPack(emptyList()) }
    }
    @Test fun privateBothOriginalArchivesAndNormalizedCachesAreVerified() {
        for (profile in listOf(b1, v05)) {
            val pkg = original(profile.release)
            assertEquals(profile, pkg.profile)
            assertEquals("LeonidaLoader_${profile.release}.elf", pkg.filename)
            assertEquals(profile.loaderSize, pkg.loader.size)
            assertNotNull(pkg.language)
            assertTrue(pkg.ignored.any { it.endsWith("CHANGELOG.txt") })
            val out = ByteArrayOutputStream(); pkg.save(out)
            val restored = ReleaseZip.read(out.toByteArray().inputStream())
            assertEquals(profile, restored.profile); assertArrayEquals(pkg.loader, restored.loader)
            assertArrayEquals(pkg.language, restored.language)
            // Identification follows content, not an archive or member version label.
            val renamed = ReleaseZip.read(archive("renamed/original.elf" to pkg.loader).inputStream())
            assertEquals(pkg.profile, renamed.profile); assertNull(renamed.language)
        }
    }
    @Test fun privateModifiedLoaderLanguageAndMixedReleaseTemplatesAreRejected() {
        val old = original(b1.release); val new = original(v05.release)
        val damaged = new.loader.copyOf().also { it[it.lastIndex] = (it.last().toInt() xor 1).toByte() }
        rejected { ReleaseZip.read(archive(new.filename to damaged).inputStream()) }
        rejected { ReleaseZip.read(archive(new.filename to new.loader, "language.json" to old.language!!).inputStream()) }
        rejected { ReleaseZip.read(archive(new.filename to new.loader, "language.json" to byteArrayOf(1)).inputStream()) }
        rejected { ReleaseZip.read(archive(old.filename to old.loader, new.filename to new.loader).inputStream()) }
    }
    @Test fun privateInstallStoresCorrectVersionAndNeverOverwritesOrRetries() = runBlocking {
        for (profile in listOf(b1, v05)) {
            val pkg = original(profile.release)
            val older = payload("old", "older-version.elf")
            val old = PayloadInventory(null, listOf(older))
            val added = payload("new", pkg.filename)
            var uploads = 0
            val result = ReleaseInstallation.install(pkg, "old", { old }) { name, bytes, slots, replacement ->
                assertNull(replacement)
                uploads++; assertEquals(pkg.filename, name); assertEquals(setOf("old"), slots)
                assertArrayEquals(pkg.loader, bytes.openStream().use { it.readBytes() })
                LoaderOutcome.Uploaded("new", "stored") to old.copy(items = old.items + added)
            }
            assertTrue(result.uploaded); assertEquals(added, result.selected)
            assertEquals(listOf(older, added), result.inventory.items); assertEquals(1, uploads)
            val kept = ReleaseInstallation.install(pkg, "old", { result.inventory }) { _, _, _, _ -> error("Must not replace") }
            assertFalse(kept.uploaded); assertEquals(added, kept.selected)
            assertTrue(kept.detail.contains("filename match only"))
            val duplicate = result.inventory.copy(items = result.inventory.items + added.copy(slot = "second"))
            val blocked = runCatching {
                ReleaseInstallation.install(pkg, added.launchIdentity, { duplicate }) { _, _, _, _ -> error("Must not upload a duplicate") }
            }
            assertTrue(blocked.exceptionOrNull()?.message.orEmpty().contains("More than one stored"))
            assertTrue(blocked.exceptionOrNull()?.message.orEmpty().contains("Nothing was selected"))
            val failure = runCatching { ReleaseInstallation.install(pkg, null, { old }) { _, _, _, _ ->
                uploads++; LoaderOutcome.Uploaded(null, "accepted without confirmed slot") to old
            } }
            assertTrue(failure.isFailure); assertEquals(2, uploads)
        }
    }
    @Test fun privateMutatedInspectionCannotReachNetwork() = runBlocking {
        val pkg = original(v05.release)
        pkg.loader[pkg.loader.lastIndex] = (pkg.loader.last().toInt() xor 1).toByte()
        var requests = 0
        assertTrue(runCatching { ReleaseInstallation.install(pkg, null, { requests++; PayloadInventory(null, emptyList()) }) {
            _, _, _, _ -> requests++; error("No upload permitted")
        } }.isFailure)
        assertEquals(0, requests)
    }
}
