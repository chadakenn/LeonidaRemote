package dev.leonidaremote

import dev.leonidaremote.research.*
import org.junit.Assert.*
import org.junit.Test

class ConfigTransferTest {
    private class Fake(source: String) : ConfigFiles {
        val files = mutableMapOf(ConfigTransfer.PATH to source.toByteArray())
        var renamed = false
        var corruptStage = false
        override fun read(path: String) = files.getValue(path).copyOf()
        override fun store(path: String, bytes: ByteArray) {
            files[path] = if (corruptStage && path.endsWith(".tmp")) byteArrayOf(0) else bytes.copyOf()
        }
        override fun rename(from: String, to: String) { renamed = true; files[to] = files.remove(from)!! }
    }

    @Test fun backupAndUnknownFieldsSurvive() {
        val fake = Fake("""{"godMode":false,"future":4}""")
        val before = ConfigTransfer.read(fake)
        val preset = SavedSettings.empty().withChoice("godMode", SavedChoice.ON)
        val backup = ConfigTransfer.replace(fake, before, preset)
        assertArrayEquals(before, fake.read(backup))
        val after = ConfigTransfer.decode(fake.read(ConfigTransfer.PATH))
        assertEquals(SavedChoice.ON, after.choice("godMode"))
        assertEquals(1, after.unknownCount)
        assertTrue(fake.renamed)
    }

    @Test fun staleBaselineDoesNotWrite() {
        val fake = Fake("{}")
        val before = ConfigTransfer.read(fake)
        fake.files[ConfigTransfer.PATH] = """{"godMode":true}""".toByteArray()
        assertTrue(runCatching { ConfigTransfer.replace(fake, before, SavedSettings.empty()) }.isFailure)
        assertEquals(1, fake.files.size)
        assertFalse(fake.renamed)
    }

    @Test fun corruptStageNeverReplacesOriginal() {
        val fake = Fake("{}")
        val before = ConfigTransfer.read(fake)
        fake.corruptStage = true
        assertTrue(runCatching { ConfigTransfer.replace(fake, before, SavedSettings.empty()) }.isFailure)
        assertFalse(fake.renamed)
        assertArrayEquals(before, fake.read(ConfigTransfer.PATH))
    }

    @Test fun invalidRemoteConfigRefused() {
        val fake = Fake("""{"godMode":"true"}""")
        assertTrue(runCatching { ConfigTransfer.read(fake) }.isFailure)
    }
}
