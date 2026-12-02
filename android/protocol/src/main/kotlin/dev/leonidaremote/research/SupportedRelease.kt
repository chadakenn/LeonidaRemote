package dev.leonidaremote.research

/** Current Android release policy; historical profiles remain research fixtures. */
object SupportedRelease {
    const val version = "v0.4b1"
    const val filename = "LeonidaLoader_v0.4b1.elf"
    fun acceptsHash(hash: String): Boolean = hash.equals(LeonidaBuild.V04B1_LOADER_SHA256, ignoreCase = true)
    // An inventory filename is not remote content verification.
    fun acceptsStoredName(name: String): Boolean = name.equals(filename, ignoreCase = true)
    fun acceptsMenu(version: String?): Boolean = version == this.version
}
