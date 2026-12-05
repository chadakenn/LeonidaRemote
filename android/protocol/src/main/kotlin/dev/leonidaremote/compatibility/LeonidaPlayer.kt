package dev.leonidaremote.compatibility

import dev.leonidaremote.loader.ByteSource
import dev.leonidaremote.loader.sha256Hex
import java.io.InputStream
import java.util.UUID

data class PlayerTrack(val filename: String, val size: Long)

interface PlayerLibraryFiles {
    fun list(): List<PlayerTrack>
    fun store(filename: String, source: ByteSource)
    fun read(filename: String): InputStream
    fun rename(from: String, to: String)
    fun removeStaging(filename: String)
}

/** Verified v0.5b MP3 library contract; playback commands remain a separate protocol. */
object LeonidaPlayer {
    const val DIRECTORY = "/data/leonida/player"
    const val MAX_BYTES = 64L * 1024 * 1024
    const val MAX_TRACKS = 256
    private val filename = Regex("[A-Za-z0-9][A-Za-z0-9 _.-]{0,119}\\.mp3", RegexOption.IGNORE_CASE)
    fun acceptsName(name: String) = filename.matches(name) && !name.contains("..")

    fun requireProfile(profile: CompatibilityProfile) {
        profile.validate()
        require(profile.reviewed && profile.loaderSha256 in setOf(CompatibilityProfile.V05_HASH, "c4024da2a8e6e1958fb61c83de31e1427ddce7d9740f81f20db515cd6a8dccf0") &&
            CapabilityRegistry(profile).canBrowse("player.library")) { "Leonida Player is unavailable for this original" }
    }

    /** Require a bounded ID3 tag followed by a complete MPEG layer III frame. */
    fun validateMp3(source: ByteSource) {
        require(source.size in 4..MAX_BYTES) { "Choose an MP3 no larger than 64 MiB" }
        source.openStream().use { input ->
            val first = ByteArray(4)
            require(input.readFully(first)) { "Truncated MP3 header" }
            var consumed = 4L
            var header = first
            if (first[0] == 73.toByte() && first[1] == 68.toByte() && first[2] == 51.toByte()) {
                val rest = ByteArray(6)
                require(input.readFully(rest) && first[3].toInt() in 2..4 && rest[0] != 0xff.toByte()) { "Unsupported ID3 header" }
                val flags = rest[1].toInt() and 255
                require(flags and (if (first[3].toInt() == 2) 0x3f else if (first[3].toInt() == 3) 0x1f else 0x0f) == 0)
                require(rest.drop(2).all { it.toInt() and 0x80 == 0 }) { "Invalid ID3 length" }
                val tag = rest.drop(2).fold(0L) { value, byte -> (value shl 7) or byte.toLong() }
                val skip = tag + if (first[3].toInt() == 4 && flags and 0x10 != 0) 10 else 0
                consumed = 10 + skip + 4
                require(consumed <= source.size) { "ID3 tag exceeds file" }
                var remaining = skip
                val buffer = ByteArray(8192)
                while (remaining > 0) {
                    val n = input.read(buffer, 0, minOf(buffer.size.toLong(), remaining).toInt())
                    require(n > 0) { "Truncated ID3 tag" }; remaining -= n
                }
                header = ByteArray(4)
                require(input.readFully(header)) { "Missing MPEG frame" }
            }
            val bits = header.fold(0) { value, byte -> (value shl 8) or (byte.toInt() and 255) }
            val version = bits ushr 19 and 3; val layer = bits ushr 17 and 3
            val bitrate = bits ushr 12 and 15; val rate = bits ushr 10 and 3
            require(bits ushr 21 == 0x7ff && version != 1 && layer == 1 && bitrate in 1..14 && rate != 3) { "Expected MPEG layer III audio" }
            val kbps = (if (version == 3) listOf(0,32,40,48,56,64,80,96,112,128,160,192,224,256,320)
                else listOf(0,8,16,24,32,40,48,56,64,80,96,112,128,144,160))[bitrate]
            val sampleRate = listOf(44100,48000,32000)[rate] / (if (version == 3) 1 else if (version == 2) 2 else 4)
            val frame = (if (version == 3) 144000 else 72000) * kbps / sampleRate + (bits ushr 9 and 1)
            require(consumed - 4 + frame <= source.size) { "Truncated MPEG frame" }
        }
    }

    fun list(files: PlayerLibraryFiles): List<PlayerTrack> = files.list().filter { acceptsName(it.filename) && it.size in 4..MAX_BYTES }
        .sortedBy { it.filename.lowercase(java.util.Locale.ROOT) }

    /** New unique file only: verify staged bytes, then rename. Never replaces an existing song. */
    fun add(files: PlayerLibraryFiles, name: String, source: ByteSource, allowed: () -> Boolean): PlayerTrack {
        validateMp3(source)
        require(allowed()) { "Console session changed" }
        val old = files.list()
        require(old.count { acceptsName(it.filename) } < MAX_TRACKS) { "Player root already contains 256 tracks" }
        val stem = name.substringBeforeLast('.', name).map { if (it.isLetterOrDigit() && it.code < 128 || it in " _-") it else '_' }
            .joinToString("").trim(' ', '_', '-', '.').take(70).ifBlank { "Track" }
        val unique = "$stem-${UUID.randomUUID().toString().replace("-", "").take(16)}"
        val final = "$unique.mp3"; val stage = ".$unique.upload"
        require(acceptsName(final) && old.none { it.filename.equals(final, true) || it.filename.equals(stage, true) })
        val expected = sha256Hex(source)
        var staged = false
        try {
            require(allowed()) { "Console session changed" }
            staged = true; files.store(stage, source)
            val verified = files.read(stage).use { stream ->
                val digest = java.security.MessageDigest.getInstance("SHA-256")
                val buffer = ByteArray(8192); var total = 0L
                while (true) { val n = stream.read(buffer); if (n < 0) break; require(n > 0); total += n
                    require(total <= source.size); digest.update(buffer,0,n) }
                require(total == source.size); digest.digest().joinToString("") { "%02x".format(it.toInt() and 255) }
            }
            require(verified == expected) { "Staged song integrity mismatch" }
            require(allowed() && files.list().none { it.filename.equals(final, true) }) { "Session or destination changed" }
            files.rename(stage, final); staged = false
            require(files.list().any { it.filename == final && it.size == source.size }) { "Song stored but final listing is unconfirmed" }
            return PlayerTrack(final, source.size)
        } finally { if (staged) runCatching { files.removeStaging(stage) } }
    }

    private fun InputStream.readFully(bytes: ByteArray): Boolean {
        var at = 0
        while (at < bytes.size) { val n = read(bytes,at,bytes.size-at); if (n <= 0) return false; at += n }
        return true
    }
}
