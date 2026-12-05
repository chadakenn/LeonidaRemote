package dev.leonidaremote

import dev.leonidaremote.vice.*
import kotlinx.coroutines.test.runTest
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
    @Test fun nicknamesFavoritesAndRepeatedInvitationsSurviveRestart() {
        val folder = Files.createTempDirectory("vice-test").toFile()
        try {
            val file = folder.resolve("local.json")
            file.parentFile.mkdirs()
            file.writeText("""{"schemaVersion":1,"friends":[{"name":"Synthetic friend"}],"recentPlayers":["Synthetic friend"],"sessions":[{"id":"7","label":"Old note","lastOpened":1}]}""")
            val store = ViceLocalStore(file)
            val legacy = store.read()
            assertEquals("", legacy.friends.single().nickname)
            assertFalse(legacy.friends.single().favorite)
            store.setFriendNickname("Synthetic friend", "Synth")
            store.setFriendFavorite("Synthetic friend", true)
            store.saveSession("000123", "First invite", 10)
            store.saveSession("123", "Repeated invite", 11)
            store.setSessionFavorite("123", true)
            store.saveSession("123", "Repeated invite", 12)
            val reloaded = ViceLocalStore(file).read()
            assertEquals("Synth", reloaded.friends.single().nickname)
            assertTrue(reloaded.organizedFriends().first().favorite)
            assertEquals(1, reloaded.sessions.count { it.id == "123" })
            assertEquals("Repeated invite", reloaded.sessions.single { it.id == "123" }.label)
            assertTrue(reloaded.sessions.single { it.id == "123" }.favorite)
            assertEquals(12L, reloaded.organizedSessions().first().lastOpened)
            assertEquals(listOf("123", "7"), reloaded.organizedSessions().map { it.id })
            assertFalse(file.readText().contains("password"))
            assertTrue(ViceManualGuide.MANUAL.contains("does not host"))
            assertFalse(ViceManualGuide.NAT.contains("connected successfully"))
        } finally { folder.deleteRecursively() }
    }
    @Test fun shippedConsoleAdapterNeverReportsAConnection() = runTest {
        val console = UnavailableViceConsole
        assertFalse(console.enabled)
        val requested = mutableListOf<ViceConsoleOperation>()
        val mock = object : ViceConsoleIntegration {
            override val enabled = false
            override suspend fun host(sessionLabel: String): ViceOperationResult { requested += ViceConsoleOperation.HOST; return ViceOperationResult.Unavailable }
            override suspend fun join(sessionId: String): ViceOperationResult { requested += ViceConsoleOperation.JOIN; ViceInvitation.sessionId(sessionId); return ViceOperationResult.Unavailable }
            override suspend fun leave(): ViceOperationResult { requested += ViceConsoleOperation.LEAVE; return ViceOperationResult.Unavailable }
            override suspend fun status(): ViceConnectionStatus { requested += ViceConsoleOperation.STATUS; return ViceConnectionStatus.Unavailable }
            override suspend fun sendChat(text: String): ViceOperationResult { requested += ViceConsoleOperation.CHAT; return ViceOperationResult.Unavailable }
        }
        assertEquals(ViceOperationResult.Unavailable, console.host("Synthetic"))
        assertEquals(ViceOperationResult.Unavailable, console.join("123"))
        assertEquals(ViceOperationResult.Unavailable, console.leave())
        assertEquals(ViceConnectionStatus.Unavailable, console.status())
        assertEquals(ViceOperationResult.Unavailable, console.sendChat("hello"))
        assertTrue(console.status() !is ViceConnectionStatus.Verified)
        listOf(ViceConsoleOperation.HOST, ViceConsoleOperation.JOIN, ViceConsoleOperation.LEAVE, ViceConsoleOperation.STATUS, ViceConsoleOperation.CHAT).forEach { operation ->
            when (operation) {
                ViceConsoleOperation.HOST -> mock.host("Synthetic")
                ViceConsoleOperation.JOIN -> mock.join("123")
                ViceConsoleOperation.LEAVE -> mock.leave()
                ViceConsoleOperation.STATUS -> mock.status()
                ViceConsoleOperation.CHAT -> mock.sendChat("hello")
            }
        }
        assertEquals(ViceConsoleOperation.values().toList(), requested)
        assertTrue(mock.host("Synthetic") is ViceOperationResult.Unavailable)
        var rejectedId = false
        try { console.join("not-an-id") } catch (_: IllegalArgumentException) { rejectedId = true }
        assertTrue(rejectedId)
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
