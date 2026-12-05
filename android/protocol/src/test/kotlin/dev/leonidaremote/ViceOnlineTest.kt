package dev.leonidaremote

import dev.leonidaremote.vice.*
import org.junit.Assert.*
import org.junit.Test
import java.nio.file.Files

class ViceOnlineTest {
    private fun rejected(action: () -> Unit) = assertTrue(runCatching(action).isFailure)
    @Test fun privateLinksRoundTripWithoutPasswordsOrAddresses() {
        listOf("0", "1", "4294967295", "000123").forEach {
            val link = ViceInvitation.link(it)
            assertEquals(it.trimStart('0').ifEmpty { "0" }, ViceInvitation.parse(link))
            assertFalse(link.contains("password")); assertFalse(link.contains("host="))
        }
    }
    @Test fun malformedAndAmbiguousInvitationsAreRejected() {
        listOf("", "-1", "1.2", " 12", "12 ", "1e2", "4294967296", "١٢", "1\n").forEach { rejected { ViceInvitation.sessionId(it) } }
        val good = ViceInvitation.link("123")
        listOf("https://example.test/123", "$good&password=secret", "$good&id=4", "$good#fragment", good.replace("v=1", "v=2"),
            good.replace("123", "%31%32%33"), good.replace("vice/", "vice:80/"), good.replace("vice/", "user@vice/"), good + "\n").forEach {
            rejected { ViceInvitation.parse(it) }
        }
    }
    @Test fun offlineRecordsSurviveRestartAndNeverClaimPresence() {
        val folder = Files.createTempDirectory("vice-test").toFile()
        try {
            val file = folder.resolve("local.json"); val store = ViceLocalStore(file)
            store.addFriend("Synthetic friend"); store.recordPlayer("Synthetic friend"); store.saveSession("123", "Synthetic session", 42)
            val reloaded = ViceLocalStore(file).read()
            assertEquals(listOf(ViceFriend("Synthetic friend")), reloaded.friends)
            assertEquals(42L, reloaded.sessions.single().lastOpened)
            store.saveSession("123", "Updated note", 43); assertEquals(1, store.read().sessions.size)
            assertFalse(file.readText().contains("password"))
            store.removeSession("123"); store.removeFriend("Synthetic friend"); store.clearRecent()
            assertEquals(ViceLocalData(), store.read())
        } finally { folder.deleteRecursively() }
    }
    @Test fun damagedStorageAndControlCharactersAreRefused() {
        val folder = Files.createTempDirectory("vice-test").toFile()
        try {
            val file = folder.resolve("local.json"); val store = ViceLocalStore(file)
            rejected { store.addFriend("bad\nname") }; rejected { store.recordPlayer("\u202Ename") }
            file.writeText("{\"schemaVersion\":1,\"schemaVersion\":2}")
            rejected { store.read() }; rejected { store.saveSession("1", "Synthetic", 0) }
            assertTrue(file.readText().contains("schemaVersion\":2"))
        } finally { folder.deleteRecursively() }
    }
}
