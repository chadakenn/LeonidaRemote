package dev.leonidaremote.research

/** Launch policy for the compiled legacy command adapter. Resource detection is independent. */
object SupportedRelease {
    const val version = "v0.4b1"
    const val filename = "LeonidaLoader_v0.4b1.elf"
    fun acceptsHash(hash: String): Boolean = dev.leonidaremote.compatibility.CompatibilityProfiles.detect(hash)
        ?.let { it.commandAdapter == "v04b1" && it.reviewed } == true
    // An inventory filename is not remote content verification.
    fun acceptsStoredName(name: String): Boolean = name.equals(filename, ignoreCase = true)
    fun acceptsMenu(version: String?): Boolean = version == this.version
    fun launchRefusal(selectedLoaderSha256: String?, runningVersion: String?): String? {
        if (runningVersion != null) return "Leonida $runningVersion is already identified. Nothing was launched again."
        val profile = selectedLoaderSha256?.let { dev.leonidaremote.compatibility.CompatibilityProfiles.detect(it) }
            ?: return "Import a verified original before launching Leonida. Nothing was sent."
        if (profile.commandAdapter != "v04b1") return "Start ${profile.release} with your original PS5 setup. The app will not launch a different release."
        return null
    }
}
