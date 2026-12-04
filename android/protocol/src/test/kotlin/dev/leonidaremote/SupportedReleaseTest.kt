package dev.leonidaremote

import dev.leonidaremote.research.LeonidaBuild
import dev.leonidaremote.research.SupportedRelease
import dev.leonidaremote.research.WeaponLibrary
import org.junit.Assert.*
import org.junit.Test

class SupportedReleaseTest {
    @Test fun onlyB1IsActive() {
        assertTrue(SupportedRelease.acceptsHash(LeonidaBuild.V04B1_LOADER_SHA256))
        assertFalse(SupportedRelease.acceptsHash(LeonidaBuild.V04B_LOADER_SHA256))
        assertFalse(SupportedRelease.acceptsHash(WeaponLibrary.LOADER_HASH))
        assertTrue(SupportedRelease.acceptsMenu("v0.4b1"))
        assertFalse(SupportedRelease.acceptsMenu("v0.4b"))
        assertFalse(SupportedRelease.acceptsMenu("v0.3 beta"))
        assertTrue(SupportedRelease.acceptsStoredName("LeonidaLoader_v0.4b1.elf"))
        assertFalse(SupportedRelease.acceptsStoredName("LeonidaLoader_v0.4b.elf"))
        assertFalse(SupportedRelease.acceptsStoredName("LeonidaLoader_v0.4b1-test.elf"))
    }
}
