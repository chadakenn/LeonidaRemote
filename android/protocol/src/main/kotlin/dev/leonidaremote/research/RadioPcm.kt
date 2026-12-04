package dev.leonidaremote.research

import java.io.DataInputStream
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** The pinned LeonidaVI receiver accepts RTP payload 96, stereo signed big-endian L16.
 * Its PCM mode sets a 2048-frame buffer. No encryption or protected-source capture.
 */
object RadioPcm {
    const val RATE = 44100
    const val FRAMES = 2048
    const val BYTES = FRAMES * 4

    fun packet(sequence: Int, timestamp: Long, ssrc: Int, littleEndian: ByteArray, first: Boolean): ByteArray {
        require(sequence in 0..65535 && timestamp in 0..0xffffffffL && littleEndian.size == BYTES)
        val result = ByteBuffer.allocate(12 + BYTES).order(ByteOrder.BIG_ENDIAN)
            .put(0x80.toByte()).put((if (first) 0xe0 else 0x60).toByte())
            .putShort(sequence.toShort()).putInt(timestamp.toInt()).putInt(ssrc)
        for (i in littleEndian.indices step 2) result.put(littleEndian[i+1]).put(littleEndian[i])
        return result.array()
    }

    fun announcement(localIp: String): String {
        require(Regex("[0-9.]{7,15}").matches(localIp))
        return listOf("v=0", "o=LeonidaRemote 1 1 IN IP4 $localIp", "s=LeonidaRemote",
            "i=LeonidaRemote", "c=IN IP4 $localIp", "t=0 0",
            "m=audio 0 RTP/AVP 96", "a=rtpmap:96 L16/44100/2", "").joinToString("\r\n")
    }
}

/** Bounded streaming RIFF reader. No whole-file allocation. */
class RadioWave(input: InputStream) : AutoCloseable {
    private val stream = DataInputStream(input)
    var remaining: Long = 0
        private set
    init {
        fun four(): String = ByteArray(4).also { stream.readFully(it) }.toString(Charsets.US_ASCII)
        fun u32(): Long = Integer.reverseBytes(stream.readInt()).toLong() and 0xffffffffL
        require(four() == "RIFF") { "Choose a PCM WAV file" }
        var budget = u32()
        require(budget >= 4 && four() == "WAVE")
        budget -= 4
        var format = false
        var foundData = false
        var metadata = 0L
        while (budget >= 8 && !foundData) {
            val kind = four()
            val length = u32()
            budget -= 8
            val padded = length + (length and 1)
            require(padded <= budget) { "Truncated WAV chunk" }
            if (kind == "data") {
                require(format && length >= 4 && length % 4 == 0L) { "Invalid PCM data" }
                remaining = length
                foundData = true
            } else {
                metadata += padded + 8
                require(metadata <= 4 * 1024 * 1024) { "WAV metadata too large" }
                if (kind == "fmt ") {
                    require(!format && length >= 16)
                    val fields = ByteArray(16).also { stream.readFully(it) }
                    val b = ByteBuffer.wrap(fields).order(ByteOrder.LITTLE_ENDIAN)
                    require(b.short.toInt() == 1 && b.short.toInt() == 2 && b.int == RadioPcm.RATE &&
                        b.int == RadioPcm.RATE * 4 && b.short.toInt() == 4 && b.short.toInt() == 16) {
                        "Use 44.1 kHz, stereo, 16-bit PCM WAV"
                    }
                    format = true
                    skip(padded - 16)
                } else skip(padded)
            }
            budget -= padded
        }
        require(foundData) { "WAV audio chunk missing" }
    }

    private fun skip(length: Long) {
        var left = length
        while (left > 0) {
            val n = stream.skip(left)
            if (n > 0) left -= n else { stream.readByte(); left-- }
        }
    }

    fun next(): ByteArray? {
        if (remaining == 0L) return null
        val size = minOf(remaining, RadioPcm.BYTES.toLong()).toInt()
        val result = ByteArray(RadioPcm.BYTES)
        stream.readFully(result, 0, size)
        remaining -= size
        return result
    }
    override fun close() = stream.close()
}
