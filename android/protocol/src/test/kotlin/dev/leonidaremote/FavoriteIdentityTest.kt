package dev.leonidaremote

import dev.leonidaremote.compatibility.FavoriteIdentities
import dev.leonidaremote.compatibility.FavoriteIdentity
import org.junit.Assert.*
import org.junit.Test

class FavoriteIdentityTest {
    @Test fun wardrobePortabilityRequiresMatchingLocallyVerifiedRecordBytes() {
        val key="wardrobe:GARMENT:-123"
        val digest="d".repeat(64)
        val before=FavoriteIdentities.create("WARDROBE","GARMENT:-123","v0.4b1",mapOf(key to digest))
        val after=FavoriteIdentities.create("WARDROBE","GARMENT:-123","v0.5b",mapOf(key to digest))
        assertEquals(before.stableKey,after.stableKey)
        assertTrue(before.availableIn("v0.5b",mapOf(key to digest)))
        assertFalse(before.availableIn("v0.5b",mapOf(key to "e".repeat(64))))
        assertFalse(before.availableIn("v0.5b",emptyMap()))
        val uncertain=FavoriteIdentities.create("VEHICLE_PART","part:1234abcd","v0.5b",mapOf("data" to digest))
        assertFalse(uncertain.availableIn("v0.6b",mapOf("data" to digest)))
    }
    @Test fun sameVerifiedAnimationResourceSurvivesReleaseChange() {
        val old = FavoriteIdentities.create("ANIMATION", "dict:123", "v0.4b1", FavoriteIdentities.legacyResources)
        val next = FavoriteIdentities.create("ANIMATION", "dict:123", "v0.5b", FavoriteIdentities.legacyResources)
        assertEquals(old.stableKey, next.stableKey)
        assertTrue(old.availableIn("v0.5b", FavoriteIdentities.legacyResources))
        assertFalse(old.availableIn("v0.5b", mapOf("animations" to "0".repeat(64))))
        assertFalse(old.availableIn("v0.5b", emptyMap()))
    }

    @Test fun originalMenuAndPresetOrdinalsRemainReleaseSpecific() {
        for ((group, id) in listOf("MENU" to "5:2", "OBJECT" to "preset:1", "ANIMATION" to "quick:WAVE", "VEHICLE" to "12")) {
            val old = FavoriteIdentities.create(group, id, "v0.4b1", FavoriteIdentities.legacyResources)
            val next = FavoriteIdentities.create(group, id, "v0.5b", FavoriteIdentities.legacyResources)
            assertNotEquals(old.stableKey, next.stableKey)
            assertFalse(old.availableIn("v0.5b", FavoriteIdentities.legacyResources))
            assertTrue(old.availableIn("v0.4b1", emptyMap()))
        }
    }

    @Test fun objectCatalogIdentityRequiresSameExactResource() {
        val old = FavoriteIdentities.create("OBJECT", "catalog:4:12", "v0.4b1", FavoriteIdentities.legacyResources)
        assertTrue(old.availableIn("v0.5b", FavoriteIdentities.legacyResources))
        assertEquals(FavoriteIdentities.legacyResources["objects"], old.resourceSha256)
        assertNotEquals(old.stableKey, FavoriteIdentities.create("OBJECT", "catalog:4:13", "v0.4b1", FavoriteIdentities.legacyResources).stableKey)
    }

    @Test fun labelsAndCoincidentalIndicesCannotEstablishIdentity() {
        val first = FavoriteIdentities.create("WEAPON", "4", "v0.4b1", FavoriteIdentities.legacyResources)
        val otherGroup = FavoriteIdentities.create("GUARD_WEAPON", "4", "v0.4b1", FavoriteIdentities.legacyResources)
        assertNotEquals(first.stableKey, otherGroup.stableKey)
        assertNull(first.resourceSha256)
        assertNull(FavoriteIdentities.create("ANIMATION", "dict:not-a-node", "v0.4b1", FavoriteIdentities.legacyResources).resourceSha256)
    }

    @Test fun everyFavoriteGroupHasDistinctStableIdentityAndNoAccidentalCrossReleaseSharing() {
        val groups = listOf("LIVE", "VEHICLE", "CHARACTER", "PED", "GUARD_MODEL", "WEAPON", "GUARD_WEAPON",
            "WARDROBE", "ANIMATION", "OBJECT", "EFFECT", "LOCATION", "MENU", "VEHICLE_PART", "PAIRED_ANIMATION", "PATCH", "WARDROBE_VARIANT")
        val identities = groups.map { FavoriteIdentities.create(it, "uncertain:1", "v0.4b1", FavoriteIdentities.legacyResources) }
        assertEquals(groups.size, identities.map { it.stableKey }.toSet().size)
        identities.forEach { assertTrue(it.availableIn("v0.4b1", emptyMap())); assertFalse(it.availableIn("v0.5b", FavoriteIdentities.legacyResources)) }
        val saved = identities + identities
        assertEquals(groups.size, saved.distinctBy { it.stableKey }.size)
    }

    @Test fun malformedPersistedIdentityIsRejected() {
        assertThrows(IllegalArgumentException::class.java) { FavoriteIdentities.create("UNKNOWN", "1", "v0.4b1", emptyMap()) }
        assertThrows(IllegalArgumentException::class.java) { FavoriteIdentity("catalog.objects", "", "v0.4b1") }
        assertThrows(IllegalArgumentException::class.java) { FavoriteIdentity("catalog.objects", "x\u0000y", "v0.4b1") }
        assertThrows(IllegalArgumentException::class.java) { FavoriteIdentity("catalog.objects", "1", "../release") }
        assertThrows(IllegalArgumentException::class.java) { FavoriteIdentity("catalog.objects", "1", "v0.4b1", "invalid") }
    }
}
