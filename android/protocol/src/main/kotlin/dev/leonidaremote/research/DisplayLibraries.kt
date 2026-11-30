package dev.leonidaremote.research

import java.io.InputStream

/** One approved ELF supplies both display lists. Neither list can run a command. */
class DisplayLibraries(val weapons: WeaponLibrary, val animations: AnimationLibrary) {
    val liveEnabled = false
}

fun importDisplayLibraries(stream: InputStream): DisplayLibraries {
    val limit = 8_568_569
    val buffer = ByteArray(limit)
    var position = 0
    while (position < limit) {
        val count = stream.read(buffer, position, limit - position)
        if (count < 0) break
        position += count
    }
    val overflow = if (position == limit) stream.read() else -1
    require(overflow < 0) { "Unexpected ELF size" }
    val bytes = buffer.copyOf(position)
    return DisplayLibraries(
        WeaponLibrary.importElf(bytes.inputStream()),
        AnimationLibrary.importElf(bytes.inputStream()),
    )
}
