package dev.leonidaremote.research

import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.junit.Assert.*
import org.junit.Test

class RadioPcmTest {
    @Test fun rtpHeaderAndSampleByteOrder() {
        val samples = ByteArray(RadioPcm.BYTES)
        samples[0] = 0x34
        samples[1] = 0x12
        val packet = RadioPcm.packet(65535, 0x12345678, 7, samples, true)
        assertEquals(8204, packet.size)
        assertArrayEquals(byteArrayOf(0x80.toByte(), 0xe0.toByte(), -1, -1, 0x12, 0x34, 0x56, 0x78, 0,0,0,7,0x12,0x34), packet.copyOf(14))
        assertEquals(0x60, RadioPcm.packet(0,0,7,samples,false)[1].toInt())
    }
    private fun wav(rate: Int = 44100): ByteArray =
        ByteBuffer.allocate(48).order(ByteOrder.LITTLE_ENDIAN)
            .put("RIFF".toByteArray()).putInt(40).put("WAVEfmt ".toByteArray()).putInt(16)
            .putShort(1).putShort(2).putInt(rate).putInt(rate*4).putShort(4).putShort(16)
            .put("data".toByteArray()).putInt(4).putInt(0x12345678).array()
    @Test fun finalFramePaddingAndFormatValidation() {
        RadioWave(wav().inputStream()).use {
            val packet = it.next()!!
            assertEquals(RadioPcm.BYTES, packet.size)
            assertArrayEquals(byteArrayOf(0x78,0x56,0x34,0x12), packet.copyOf(4))
            assertTrue(packet.drop(4).all { v -> v == 0.toByte() })
            assertNull(it.next())
        }
        assertTrue(runCatching { RadioWave(wav(48000).inputStream()) }.isFailure)
    }
    @Test fun announcementMatchesReceiver() {
        assertTrue(RadioPcm.announcement("192.168.1.128").contains("a=rtpmap:96 L16/44100/2\r\n"))
    }
}
