package dev.leonidaremote

import dev.leonidaremote.research.ReleaseZip
import dev.leonidaremote.research.SupportedRelease
import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class ReleaseZipTest {
    private val elf = byteArrayOf(0x7f, 0x45, 0x4c, 0x46, 1, 2)
    private val language = "{}".toByteArray()
    private fun archive(vararg entries: Pair<String, ByteArray>): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { z -> entries.forEach { (name, bytes) ->
            z.putNextEntry(ZipEntry(name)); z.write(bytes); z.closeEntry()
        } }
        return out.toByteArray()
    }
    private fun parse(vararg entries: Pair<String, ByteArray>) =
        ReleaseZip.parse(archive(*entries).inputStream(), ReleaseZip.digest(elf), ReleaseZip.digest(language))

    @Test fun acceptsWrappedReleaseAndIgnoresExtras() {
        val result = parse("release/${SupportedRelease.filename}" to elf, "release/language.json" to language,
            "CONFIG.md" to byteArrayOf(0), "other.elf" to byteArrayOf(1))
        assertArrayEquals(elf, result.loader)
        assertArrayEquals(language, result.language)
        assertEquals(listOf("CONFIG.md", "other.elf"), result.ignored)
    }
    @Test fun languageOptional() { assertNull(parse(SupportedRelease.filename to elf).language) }
    @Test fun traversalRefused() { assertTrue(runCatching { parse("../${SupportedRelease.filename}" to elf) }.isFailure) }
    @Test fun duplicatedLoaderRefused() { assertTrue(runCatching {
        parse("one/${SupportedRelease.filename}" to elf, "two/${SupportedRelease.filename}" to elf)
    }.isFailure) }
    @Test fun wrongDigestRefused() { assertTrue(runCatching {
        ReleaseZip.read(archive(SupportedRelease.filename to elf).inputStream())
    }.isFailure) }
    @Test fun missingLoaderRefused() { assertTrue(runCatching { parse("language.json" to language) }.isFailure) }
    @Test fun changedLanguageRefused() { assertTrue(runCatching {
        parse(SupportedRelease.filename to elf, "language.json" to byteArrayOf(1))
    }.isFailure) }
}
