package dev.leonidaremote

import dev.leonidaremote.research.ViceInvite
import org.junit.Assert.*
import org.junit.Test

class ViceInviteTest {
    private fun rejected(block: () -> Unit) {
        val error = runCatching(block).exceptionOrNull()
        assertTrue("Expected IllegalArgumentException but got $error", error is IllegalArgumentException)
    }

    @Test fun canonicalSessionIdsRoundTripAtBothEndsOfTheRange() {
        listOf(0L, 1L, 42L, 4294967295L).forEach { id ->
            val link = ViceInvite.encode(id)
            assertEquals("leonidaremote://vice/join?v=1&id=$id", link)
            assertEquals(id, ViceInvite.parse(link).sessionId)
            assertFalse(link.contains("#"))
            assertFalse(link.contains("password"))
            assertFalse(link.contains("pw="))
            assertFalse(ViceInvite.parse(link).toString().contains("password"))
        }
        assertEquals("123", ViceInvite.sessionId("000123"))
        assertEquals("leonidaremote://vice/join?v=1&id=123", ViceInvite.link("000123"))
        assertEquals(2, ViceInvite.PLAYER_LIMIT)
    }

    @Test fun nonCanonicalAndOutOfRangeIdsAreRejected() {
        listOf("", "-1", "+1", "0x10", "1.5", " 1", "1 ", "1e2", "4294967296", "10000000000", "١٢", "1\n").forEach {
            rejected { ViceInvite.sessionId(it) }
        }
        listOf("01", "00", "000123").forEach {
            assertEquals(it.trimStart('0').ifEmpty { "0" }, ViceInvite.sessionId(it))
            rejected { ViceInvite.parse("leonidaremote://vice/join?v=1&id=$it") }
        }
        rejected { ViceInvite.encode(-1) }
        rejected { ViceInvite.encode(4294967296L) }
    }

    @Test fun passwordsLabelsFragmentsAndOtherSchemesAreRejected() {
        val good = ViceInvite.link("123456")
        listOf(
            "$good&password=secret",
            "$good&label=Beach",
            "$good#pw=secret",
            "$good#fragment",
            good.replace("v=1", "v=2"),
            good.replace("123456", "%31%32%33"),
            good.replace("vice/", "user@vice/"),
            good.replace("vice/", "vice:80/"),
            "leonida://vice/join?v=1&id=123456",
            "leonida://vice/join?v=1&id=123456#pw=secret",
            "leonidaremote://vice/join?id=123456&v=1",
            "leonidaremote://Vice/join?v=1&id=123456",
            "https://example/join?v=1&id=1",
            "$good\n",
            "leonidaremote://vice/join?v=1&id=1 ",
            ""
        ).forEach { rejected { ViceInvite.parse(it) } }
        rejected { ViceInvite.parse("x".repeat(ViceInvite.MAX_TEXT + 1)) }
    }
}
