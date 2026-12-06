package dev.leonidaremote.compatibility

/** Paths documented by the original CONFIG.md and TRANSLATING.md. No migration writes. */
object ReleasePaths {
    fun config(profile: CompatibilityProfile): String = if (modern(profile)) "/data/leonida/config/config.json" else "/data/leonida/config.json"
    fun languageDirectory(profile: CompatibilityProfile): String = if (modern(profile)) "/data/leonida/lang" else "/data/leonida"
    private fun modern(profile: CompatibilityProfile): Boolean {
        require(profile.reviewed && CompatibilityProfiles.detect(profile.loaderSha256) == profile)
        require(profile.release in setOf("v0.4b1", "v0.5b", "v0.6")) { "File layout needs review" }
        return profile.release == "v0.6"
    }
}
