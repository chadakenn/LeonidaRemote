package dev.leonidaremote.compatibility

/** An identity is independent of its display label and of any command address. */
data class FavoriteIdentity(
    val featureId: String,
    val itemId: String,
    val release: String,
    val resourceSha256: String? = null,
) {
    init {
        require(featureId.matches(Regex("[a-z][a-z0-9_.-]{0,95}"))) { "Invalid favorite feature" }
        require(itemId.length in 1..160 && itemId.none { it.isISOControl() }) { "Invalid favorite item" }
        require(release.matches(Regex("[A-Za-z0-9_.-]{1,64}"))) { "Invalid favorite release" }
        require(resourceSha256 == null || resourceSha256.matches(Regex("[0-9a-f]{64}"))) { "Invalid favorite resource fingerprint" }
    }

    // Length prefixes prevent collisions even when an original item ID contains punctuation.
    val stableKey: String
        get() = listOf(featureId, resourceSha256?.let { "resource:$it" } ?: "release:$release", itemId)
            .joinToString("") { "${it.length}:$it" }

    fun availableIn(currentRelease: String, verifiedResources: Map<String, String>): Boolean =
        if (resourceSha256 == null) release == currentRelease
        else FavoriteIdentities.resourceFor(featureId, itemId)?.let { verifiedResources[it] == resourceSha256 } == true
}

object FavoriteIdentities {
    const val LEGACY_RELEASE = "v0.4b1"
    // Original resource bytes are never stored here. These are independently verified digests.
    val legacyResources = mapOf(
        "animations" to "862ea2eed6e8f2efe1890adc7eb9870e73ab220689ef4e434264f20aee51ae4a",
        "objects" to "7124b53233126a005fb1f18cb0267f48a8a84dcf1cfac6e47e6de6b4bdb8552d",
    )

    fun featureFor(group: String): String = when (group) {
        "LIVE" -> "controls.live"
        "VEHICLE" -> "catalog.vehicles"
        "CHARACTER" -> "catalog.characters"
        "PED" -> "catalog.peds"
        "GUARD_MODEL" -> "catalog.bodyguard_models"
        "WEAPON" -> "catalog.weapons"
        "GUARD_WEAPON" -> "catalog.bodyguard_weapons"
        "WARDROBE" -> "catalog.wardrobe"
        "WARDROBE_VARIANT" -> "catalog.wardrobe_variants"
        "ANIMATION" -> "catalog.animations"
        "OBJECT" -> "catalog.objects"
        "EFFECT" -> "catalog.effects"
        "LOCATION" -> "catalog.locations"
        "IPL" -> "catalog.ipls"
        "MENU" -> "controls.menu"
        "VEHICLE_PART" -> "catalog.vehicle_parts"
        "PAIRED_ANIMATION" -> "catalog.paired_animations"
        "PATCH" -> "patches.vi"
        else -> throw IllegalArgumentException("Unknown favorite group")
    }

    /** Only reviewed resource identities are portable; quick actions and preset indices are not. */
    fun resourceFor(featureId: String, itemId: String): String? = when {
        featureId == "catalog.animations" && itemId.matches(Regex("dict:[0-9]{1,6}")) -> "animations"
        featureId == "catalog.objects" && itemId.matches(Regex("catalog:[0-9]{1,3}:[0-9]{1,4}")) -> "objects"
        featureId == "catalog.wardrobe" && itemId.matches(Regex("(?:GARMENT|OUTFIT):-?[0-9]{1,10}")) -> "wardrobe:$itemId"
        else -> null
    }

    fun create(group: String, itemId: String, release: String, verifiedResources: Map<String, String>): FavoriteIdentity {
        val feature = featureFor(group)
        val digest = resourceFor(feature, itemId)?.let { verifiedResources[it] }
        return FavoriteIdentity(feature, itemId, release, digest)
    }

    fun legacyResource(group: String, itemId: String): String? =
        resourceFor(featureFor(group), itemId)?.let { legacyResources[it] }
}
