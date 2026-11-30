package dev.leonidaremote.research

import java.nio.file.Files
import org.junit.Assert.*
import org.junit.Test

class CharacterPresetStoreTest {
    @Test fun persistentDraftsAndCorruptionChecks() {
        val dir = Files.createTempDirectory("lr-preset-test")
        try {
            val path = dir.resolve("drafts.bin")
            val hash = "a".repeat(64)
            val cat = ShapeCatalog(hash, listOf(ShapeGroup("Build", (0..38).map { ShapeItem("Shape $it", it < 37) })))
            val s = CharacterPresetStore(path, cat)
            val d = DemoPreset("Night drive", "adult-demo-a", hash, mapOf("Shape 0" to 4))
            assertTrue(s.list().isEmpty())
            val a = s.add(d); val b = s.add(d)
            assertNotEquals(a.id, b.id)
            assertEquals(listOf(a,b), CharacterPresetStore(path,cat).list())
            s.rename(a.id,"New look"); assertEquals("New look",s.list().first().draft.name)
            assertTrue(s.delete(b.id)); assertFalse(s.delete(b.id))
            assertTrue(runCatching { s.add(d.copy(loaderHash="b".repeat(64))) }.isFailure)
            assertTrue(runCatching { s.add(d.copy(choices=mapOf("Shape 38" to 0))) }.isFailure)
            assertTrue(runCatching { s.add(d.copy(choices=mapOf("Shape 0" to 32))) }.isFailure)
            assertTrue(runCatching { s.rename(a.id," ") }.isFailure)
            assertEquals(1,s.list().size)
            Files.write(path,byteArrayOf(1,2,3))
            assertTrue(runCatching { s.add(d) }.isFailure)
            assertArrayEquals(byteArrayOf(1,2,3), Files.readAllBytes(path))
        } finally { dir.toFile().deleteRecursively() }
    }
}
