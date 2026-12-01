package dev.leonidaremote

import dev.leonidaremote.research.*
import org.junit.Assert.*
import org.junit.Test

class SavedSettingsTest {
    @Test fun documentedKeysAndDefaults() {
        val keys = SavedSettingsSchema.rows.map { it.key }
        assertEquals(26, keys.size)
        assertEquals(keys.size, keys.toSet().size)
        assertTrue(keys.all { SavedSettings.empty().choice(it) == SavedChoice.DEFAULT })
        assertEquals("{}", SavedSettings.empty().export().trim())
    }
    @Test fun choiceRoundTrip() {
        val config = SavedSettings.empty()
            .withChoice("godMode", SavedChoice.ON)
            .withChoice("infiniteAmmo", SavedChoice.OFF)
        val read = SavedSettings.parse(config.export())
        assertEquals(SavedChoice.ON, read.choice("godMode"))
        assertEquals(SavedChoice.OFF, read.choice("infiniteAmmo"))
        assertEquals(SavedChoice.DEFAULT, read.withChoice("godMode", SavedChoice.DEFAULT).choice("godMode"))
    }
    @Test fun unknownKeysPreserved() {
        val config = SavedSettings.parse("""{"loadOnStart":true,"future":{"level":4},"godMode":false}""")
        val edited = config.withChoice("godMode", SavedChoice.ON).export()
        assertEquals(1, SavedSettings.parse(edited).unknownCount)
        assertTrue(edited.contains("\"future\""))
        assertTrue(edited.contains("\"level\""))
        assertEquals(SavedChoice.ON, SavedSettings.parse(edited).choice("loadOnStart"))
    }
    @Test fun invalidFilesRejected() {
        listOf("[]", "{", """{"godMode":"true"}""", """{"godMode":1}""", """{"godMode":null}""").forEach {
            assertTrue(runCatching { SavedSettings.parse(it) }.isFailure)
        }
    }
    @Test fun unknownKeyCannotBeEdited() {
        assertTrue(runCatching { SavedSettings.empty().withChoice("spawnPed", SavedChoice.ON) }.isFailure)
    }
}
