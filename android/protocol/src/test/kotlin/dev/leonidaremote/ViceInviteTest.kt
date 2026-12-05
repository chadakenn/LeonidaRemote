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
            assertEquals(id, ViceInvite.parseSessionId(id.toString()))
            val invite = ViceInvite.parse(ViceInvite.encode(id))
            assertEquals(id, invite.sessionId)
            assertNull(invite.label)
            assertNull(invite.password)
            assertFalse(invite.passwordIncluded)
            assertTrue(invite.toString().contains("password=absent"))
        }
        assertEquals("leonida://vice/join?v=1&id=0", ViceInvite.encode(0))
        assertEquals("leonida://vice/join?v=1&id=4294967295", ViceInvite.encode(4294967295L))
    }

    @Test fun nonCanonicalAndOutOfRangeIdsAreRejected() {
        listOf("01", "-1", "+1", "0x10", "1.5", " 1", "1 ", "4294967296", "10000000000", "", "00").forEach {
            rejected { ViceInvite.parseSessionId(it) }
            rejected { ViceInvite.parse("leonida://vice/join?v=1&id=$it") }
        }
        rejected { ViceInvite.encode(-1) }
        rejected { ViceInvite.encode(4294967296L) }
    }

    @Test fun passwordStaysInTheFragmentAndOutOfLogs() {
        val uri = ViceInvite.encode(123456789L, "Beach day", "s3cret")
        assertEquals("leonida://vice/join?v=1&id=123456789&label=Beach%20day#pw=s3cret", uri)
        assertFalse(uri.substringBefore('#').contains("s3cret"))
        assertFalse(uri.contains("password="))
        val invite = ViceInvite.parse(uri)
        assertEquals(123456789L, invite.sessionId)
        assertEquals("Beach day", invite.label)
        assertEquals("s3cret", invite.password)
        assertTrue(invite.passwordIncluded)
        assertFalse(invite.toString().contains("s3cret"))
        assertTrue(invite.toString().contains("password=redacted"))
        val reordered = ViceInvite.parse("leonida://vice/join?id=15&label=Pier&v=1#pw=room")
        assertEquals(15L, reordered.sessionId)
        assertEquals("Pier", reordered.label)
        assertEquals("room", reordered.password)
    }

    @Test fun queryCannotCarrySecretsHostsOrRoster() {
        val banned = listOf("password", "host", "ip", "port", "relay", "server", "roster", "token", "key")
        banned.forEach { key ->
            rejected { ViceInvite.parse("leonida://vice/join?v=1&id=1&$key=hidden") }
            rejected { ViceInvite.parse("leonida://vice/join?v=1&id=1&$key=hidden#pw=room") }
        }
        rejected { ViceInvite.parse("leonida://vice/join?v=1&id=1#password=room") }
        rejected { ViceInvite.parse("leonida://vice/join?v=1&id=1#pw=room&ip=1") }
        rejected { ViceInvite.parse("leonida://user@vice/join?v=1&id=1") }
        rejected { ViceInvite.parse("leonida://vice/join?v=1&id=1#pw=one#pw=two") }
    }

    @Test fun percentEncodingRoundTripsAndRejectsMalformedBytes() {
        val uri = ViceInvite.encode(7, "a/b c", "p@ss#word")
        assertFalse(uri.substringBefore('#').contains(" "))
        assertFalse(uri.contains("#word"))
        val invite = ViceInvite.parse(uri)
        assertEquals("a/b c", invite.label)
        assertEquals("p@ss#word", invite.password)
        assertEquals(invite, ViceInvite.parse(uri.replace("%20", "%20").replace("%2F", "%2f")))
        rejected { ViceInvite.parse("leonida://vice/join?v=1&id=1&label=a%2") }
        rejected { ViceInvite.parse("leonida://vice/join?v=1&id=1&label=a%ZZ") }
        rejected { ViceInvite.parse("leonida://vice/join?v=1&id=1&label=%80") }
        rejected { ViceInvite.parse("leonida://vice/join?v=1&id=1&label=a/b") }
        rejected { ViceInvite.parse("leonida://vice/join?v=1&id=1#pw=") }
    }

    @Test fun textLabelAndPasswordLimitsAreEnforced() {
        assertEquals(64, ViceInvite.encode(1, "a".repeat(64)).substringAfter("label=").length)
        rejected { ViceInvite.encode(1, "a".repeat(65)) }
        rejected { ViceInvite.encode(1, password = "b".repeat(129)) }
        val fullPassword = ViceInvite.encode(1, password = "b".repeat(128))
        assertEquals("b".repeat(128), ViceInvite.parse(fullPassword).password)
        val emoji = "\uD83D\uDE00".repeat(16)
        assertEquals(emoji, ViceInvite.parse(ViceInvite.encode(1, emoji)).label)
        rejected { ViceInvite.encode(1, "\uD83D\uDE00".repeat(17)) }
        rejected { ViceInvite.encode(1, "ok\n") }
        rejected { ViceInvite.encode(1, password = "ok\u0000") }
        rejected { ViceInvite.parse("") }
        rejected { ViceInvite.parse("leonida://vice/join?v=1&id=1 ") }
        rejected { ViceInvite.parse("x".repeat(ViceInvite.MAX_TEXT + 1)) }
        rejected { ViceInvite.parse("leonida://vice/join?v=2&id=1") }
        rejected { ViceInvite.parse("leonida://vice/join?v=1&v=1&id=1") }
        rejected { ViceInvite.parse("leonida://vice/join?v=1") }
        rejected { ViceInvite.parse("https://example/join?v=1&id=1") }
    }
}
