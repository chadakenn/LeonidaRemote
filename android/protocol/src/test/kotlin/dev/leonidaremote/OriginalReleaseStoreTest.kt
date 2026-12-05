package dev.leonidaremote

import dev.leonidaremote.compatibility.*
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class OriginalReleaseStoreTest {
    @Test fun invalidSelectionNeverResolvesAnExternalPathOrGuessesVersion() {
        val root=Files.createTempDirectory("original-store-test").toFile()
        try {
            val store=OriginalReleaseStore(root)
            assertNull(store.current());assertNull(store.selectDetectedVersion("unknown"))
            File(root,"selected.sha256").writeText("../outside".padEnd(64,'x'))
            assertTrue(runCatching { store.current() }.isFailure)
            val before=File(root,"selected.sha256").readBytes()
            assertTrue(runCatching { store.import(byteArrayOf(1,2,3,4).inputStream()) }.isFailure)
            assertArrayEquals(before,File(root,"selected.sha256").readBytes())
        } finally {root.deleteRecursively()}
    }

    @Test fun olderSignedProfileCannotShadowNewerBundledRevision() {
        val current=CompatibilityProfiles.builtIn.single {it.release=="v0.5b"}
        assertTrue(current.revision>=2)
        val old=current.copy(revision=1,capabilities=emptyList())
        val merged=CompatibilityProfiles.merge(listOf(old),listOf(current)).single()
        assertTrue(CapabilityRegistry(merged).canBrowse("catalog.vehicle_parts"))
        assertEquals(current.revision,merged.revision)
        assertEquals(current.revision+1,CompatibilityProfiles.merge(listOf(current.copy(revision=current.revision+1)),listOf(current)).single().revision)
    }

    @Test fun optionalOriginalImportsSelectByFingerprintAndPreservePreviousAfterRejection() {
        val folder=System.getenv("LEONIDA_RESOURCES")?.let(::File)
        assumeTrue(folder?.isDirectory==true)
        val root=Files.createTempDirectory("original-selection-test").toFile()
        try {
            val store=OriginalReleaseStore(root)
            for(version in listOf("v0.4b1","v0.5b")) {
                val selected=File(folder,"LeonidaMenu_$version.zip").inputStream().use { store.import(it) }
                assertEquals(version,selected.release.profile.release)
                assertEquals(version,OriginalReleaseStore(root).current()?.release?.profile?.release)
            }
            assertTrue(runCatching {store.import("corrupt".byteInputStream())}.isFailure)
            assertEquals("v0.5b",store.current()?.release?.profile?.release)
            assertEquals("v0.4b1",store.selectDetectedVersion("v0.4b1")?.release?.profile?.release)
            assertEquals("v0.5b",store.selectDetectedVersion("v0.5b")?.release?.profile?.release)
            assertNull(store.selectDetectedVersion("v9"))
            val selected=requireNotNull(store.current())
            selected.source.writeBytes(byteArrayOf(1,2,3,4))
            assertTrue(runCatching {store.current()}.isFailure)
        } finally {root.deleteRecursively()}
    }

    @Test fun phoneLoaderDoesNotReplaceASavedArchiveUnlessItIsLegacyV04b1() {
        val folder=System.getenv("LEONIDA_RESOURCES")?.let(::File)
        assumeTrue(folder?.isDirectory==true)
        val root=Files.createTempDirectory("legacy-retain").toFile()
        try {
            val store=OriginalReleaseStore(root)
            val zip=File(folder,"LeonidaMenu_v0.5b.zip")
            val selected=zip.inputStream().use { store.import(it) }
            val before=selected.source.readBytes()
            val loader=zip.inputStream().use { UniversalReleaseImporter.readArchive(it).loader }
            val kept=loader.inputStream().use { store.retainLegacyFavoriteSource(it,"v0.5b") }
            assertEquals("v0.5b",kept?.release?.profile?.release)
            assertArrayEquals(before,selected.source.readBytes())
            val legacy=File(folder,"LeonidaMenu_v0.4b1.zip")
            val after=legacy.inputStream().use { store.retainLegacyFavoriteSource(it,"v0.5b") }
            assertEquals("v0.5b",after?.release?.profile?.release)
            assertArrayEquals(before,File(root,"${selected.release.profile.loaderSha256}.original").readBytes())
            assertEquals("v0.4b1",store.cachedVersion("v0.4b1")?.release?.profile?.release)
            legacy.inputStream().use { store.retainLegacyFavoriteSource(it,"v0.5b") }
            assertArrayEquals(before,File(root,"${selected.release.profile.loaderSha256}.original").readBytes())
        } finally {root.deleteRecursively()}
    }
}
