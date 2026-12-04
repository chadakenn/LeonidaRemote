package dev.leonidaremote

import dev.leonidaremote.research.*
import org.junit.Assert.*
import org.junit.Test

class B1GodRoundtripTest {
    private val identity = ForegroundIdentity(100, LeonidaBuild.TITLE, LeonidaBuild.APP_VERSION)
    private fun sample(value: Int) = B1GodSample(identity, value, value)
    @Test fun requiresFullRoundTrip() {
        assertTrue(validateB1GodRoundtrip(listOf(sample(0), sample(1), sample(0))))
        assertFalse(validateB1GodRoundtrip(listOf(sample(0), sample(1))))
        assertFalse(validateB1GodRoundtrip(listOf(sample(0), sample(0), sample(0))))
        assertFalse(validateB1GodRoundtrip(listOf(sample(0), sample(1).copy(tracked = 0), sample(0))))
        assertFalse(validateB1GodRoundtrip(listOf(sample(0), sample(1).copy(identity = identity.copy(pid = 101)), sample(0))))
    }
}
