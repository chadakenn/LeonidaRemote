package dev.leonidaremote.research

import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption

/** Local, version-bound favorites. One instance per private storage file. */
class AnimationFavorites(private val file: Path, private val library: AnimationLibrary) {
    @Synchronized fun list(): Set<Int> {
        if (Files.notExists(file)) return emptySet()
        require(Files.size(file) <= 65536)
        val lines = Files.readAllLines(file, Charsets.UTF_8)
        require(lines.firstOrNull() == "LR-AF1 ${library.fingerprint}") { "Incompatible favorites" }
        val ids = lines.drop(1).map { it.toInt() }
        require(ids.size <= 4096 && ids.distinct().size == ids.size && ids.all(library::contains))
        return ids.toSet()
    }
    @Synchronized fun setFavorite(id: Int, enabled: Boolean): Set<Int> {
        require(library.contains(id))
        val old = list(); val next = if (enabled) old + id else old - id
        require(next.size <= 4096)
        if (next == old) return old
        val target = file.toAbsolutePath(); Files.createDirectories(target.parent)
        val temp = Files.createTempFile(target.parent, "animation-favorites-", ".tmp")
        try {
            Files.write(temp, listOf("LR-AF1 ${library.fingerprint}") + next.sorted().map { it.toString() }, Charsets.UTF_8)
            Files.move(temp, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
        } finally { Files.deleteIfExists(temp) }
        return next
    }
}
