package dev.leonidaremote

import dev.leonidaremote.compatibility.*
import dev.leonidaremote.research.LeonidaBuild
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

class V05OriginalMenuTest {
    @Test fun malformedEmbeddedMenuIsRejected() {
        assertTrue(runCatching {V05OriginalMenu.parse(ByteArray(64))}.isFailure)
    }
    @Test fun optionalOriginalProvesDescriptorRangesFeatureMenusAndRuntimeIdentityBytes() {
        val folder=System.getenv("LEONIDA_RESOURCES")?.let(::File)
        assumeTrue(folder?.isDirectory==true)
        val release=File(folder,"LeonidaMenu_v0.5b.zip").inputStream().use {UniversalReleaseImporter.read(it)}
        val pages=V05OriginalMenu.read(release)
        assertEquals(225,pages.size)
        assertTrue(pages[0].controls.isNotEmpty())
        assertTrue(V05OriginalMenu.featurePages(pages,"patches").isNotEmpty())
        assertTrue(V05OriginalMenu.featurePages(pages,"weapons").isNotEmpty())
        assertTrue(V05OriginalMenu.featurePages(pages,"paired").isNotEmpty())
        LeonidaBuild.v05Signatures.forEach {window ->assertTrue(release.matchesWindow(0x8ebe0+0x1000+window.offset,window.size,window.sha256))}
    }
}
