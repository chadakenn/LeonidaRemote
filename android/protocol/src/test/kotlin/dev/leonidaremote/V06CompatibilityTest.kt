package dev.leonidaremote

import dev.leonidaremote.compatibility.*
import dev.leonidaremote.research.*
import dev.leonidaremote.loader.sha256Hex
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class V06CompatibilityTest {
    private val profile get() = CompatibilityProfiles.builtIn.single { it.release == "v0.6" }
    @Test fun profileExposesOnlyFirstReviewedSettingAndFitsImportBounds() {
        profile.validate(); assertEquals("1.9", profile.loaderVersion); assertEquals(15808504, profile.loaderSize)
        assertTrue(profile.loaderSize < CompatibilityProfile.MAX_LOADER_SIZE)
        assertEquals("v06-settings", profile.commandAdapter)
        listOf("command.player.no_ragdoll", "command.model", "command.wardrobe",
            "command.vehicle_spawn", "command.object", "command.animation").forEach {
            CapabilityRegistry(profile).requireCommand(it, profile.loaderSha256)
        }
        listOf("command.direct", "command.teleport", "command.weapon", "command.vehicle_customize",
            "command.player.infinite_health", "command.vehicle.god_mode", "command.vehicle.infinite_fuel").forEach {
            assertTrue(runCatching { CapabilityRegistry(profile).requireCommand(it, profile.loaderSha256) }.isFailure)
        }
        assertEquals("LeonidaLoader_v0.6.elf", ReleaseInstallation.filename(profile))
        assertNull(ReleaseInstallation.launchRefusal(profile.loaderSha256, null))
        assertNotNull(ReleaseInstallation.launchRefusal(profile.loaderSha256, "v0.5b"))
    }
    @Test fun fileLayoutsAreVersionBoundAndLegacyPathsArePreserved() {
        assertEquals("/data/leonida/config/config.json", ReleasePaths.config(profile))
        assertEquals("/data/leonida/lang", ReleasePaths.languageDirectory(profile))
        CompatibilityProfiles.builtIn.filter { it.release != "v0.6" }.forEach {
            assertEquals(ConfigTransfer.PATH, ReleasePaths.config(it)); assertEquals("/data/leonida", ReleasePaths.languageDirectory(it))
        }
    }
    @Test fun preparedPack4VerifiesAndDoesNotEnableV06Commands() {
        val root=generateSequence(File(System.getProperty("user.dir")).absoluteFile) { it.parentFile }.first { File(it,"compatibility/packs/v4/compatibility-pack.json").isFile }
        val pack=CompatibilityPackVerifier(CompatibilityPackKeys.trusted()).verify(File(root,"compatibility/packs/v4/compatibility-pack.json").readBytes())
        assertEquals(4,pack.version)
        assertEquals(CompatibilityProfiles.builtIn.filter { it.release != "v0.6" }.toSet(),
            pack.profiles.filter { it.release != "v0.6" }.toSet())
        val old = pack.profiles.single { it.release == "v0.6" }
        assertTrue(profile.revision > old.revision)
        assertEquals(profile, CompatibilityProfiles.merge(pack.profiles, CompatibilityProfiles.builtIn).single { it.release == "v0.6" })
        assertEquals("none",pack.profiles.single { it.release=="v0.6" }.commandAdapter)
    }
    @Test fun modernConfigBackupNeverTouchesLegacyFilesOrCrashMarkers() {
        val path=ReleasePaths.config(profile)
        val original="{\"godMode\":false}".toByteArray()
        val files=mutableMapOf(path to original, ConfigTransfer.PATH to "legacy".toByteArray())
        val touched=mutableListOf<String>()
        val remote=object: ConfigFiles {
            override fun read(path: String): ByteArray { touched.add(path); return files.getValue(path) }
            override fun store(path: String,bytes: ByteArray) { touched.add(path); files[path]=bytes }
            override fun rename(from: String,to: String) { touched.add(from); touched.add(to); files[to]=files.remove(from)!! }
        }
        assertArrayEquals(original,ConfigTransfer.read(remote,path))
        val backup=ConfigTransfer.replace(remote,original,SavedSettings.parse("{\"godMode\":true}"),path)
        assertArrayEquals(original,files.getValue(backup))
        assertEquals("legacy",files.getValue(ConfigTransfer.PATH).toString(Charsets.UTF_8))
        assertTrue(touched.all { it==path || it.startsWith("$path.leonidaremote-") })
        touched.clear()
        assertTrue(runCatching { ConfigTransfer.read(remote,"/data/leonida/config/config.applying") }.isFailure)
        assertTrue(touched.isEmpty())
    }

    @Test fun privateOriginalsImportCacheInstallAndFavoriteIdentityAcrossThreeVersions() {
        val dir = System.getenv("LEONIDA_RESOURCES")?.let(::File)
        assumeTrue("Set LEONIDA_RESOURCES for original archive checks", dir?.isDirectory == true)
        val root = Files.createTempDirectory("v06-originals").toFile()
        try {
            val store = OriginalReleaseStore(root)
            for (version in listOf("v0.4b1", "v0.5b", "v0.6")) {
                val file = File(dir, "LeonidaMenu_$version.zip")
                val selection = file.inputStream().use { store.import(it) }
                assertEquals(version, selection.release.profile.release)
                assertEquals(selection.release.profile.archiveSha256, sha256Hex(file.readBytes()))
                assertEquals(70119, UniversalCatalog.read(selection.release, "animations").size)
                assertEquals(13412, UniversalCatalog.read(selection.release, "objects").size)
                val pkg = file.inputStream().use { ReleaseZip.read(it) }; pkg.verify()
                assertEquals("LeonidaLoader_$version.elf", pkg.filename)
                assertTrue(pkg.exactOriginalArchive)
                val normalized = java.io.ByteArrayOutputStream().also { pkg.save(it) }.toByteArray()
                val cached = ReleaseZip.read(normalized.inputStream())
                assertEquals(pkg.profile, cached.profile); assertFalse(cached.exactOriginalArchive)
                if (version == "v0.6") {
                    LeonidaBuild.v06Signatures.forEach { window ->
                        assertTrue(selection.release.matchesWindow(5236176 + 4096 + window.offset, window.size, window.sha256))
                    }
                    assertEquals(3568, V05Resources.vehicleParts(selection.release).size)
                    assertEquals(12352, V05Resources.wardrobe(selection.release).count { it.kind == WardrobeResourceKind.GARMENT })
                    LeonidaPlayer.requireProfile(selection.release.profile)
                    val old = CompatibilityProfiles.builtIn.single { it.release == "v0.5b" }
                    assertEquals(old.resources.map { it.sha256 }, selection.release.profile.resources.map { it.sha256 })
                }
            }
            assertEquals("v0.6", OriginalReleaseStore(root).current()!!.release.profile.release)
            assertEquals("v0.4b1", store.selectDetectedVersion("v0.4b1")!!.release.profile.release)
            assertEquals("v0.6", store.selectDetectedVersion("v0.6")!!.release.profile.release)
            val bytes = File(dir, "LeonidaMenu_v0.6.zip").inputStream().use { ReleaseZip.read(it).loader }.also { it[it.lastIndex] = (it.last().toInt() xor 1).toByte() }
            assertTrue(runCatching { VerifiedRelease.read(bytes.inputStream()) }.isFailure)
        } finally { root.deleteRecursively() }
    }
}
