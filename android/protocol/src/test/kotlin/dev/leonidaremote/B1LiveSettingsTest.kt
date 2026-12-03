package dev.leonidaremote.research

import dev.leonidaremote.loader.DebugCommands
import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.junit.Assert.*
import org.junit.Test

class B1LiveSettingsTest {
    private val identity = ForegroundIdentity(100, LeonidaBuild.TITLE, LeonidaBuild.APP_VERSION)
    private val ok = ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(DebugCommands.WIRE_SUCCESS).array()

    @Test fun fixedUniqueAllowlistAndRanges() {
        val settings = B1Setting.values()
        assertEquals(119, settings.size)
        assertEquals(119, settings.map { it.offset }.distinct().size)
        assertEquals(119, settings.map { it.row }.distinct().size)
        assertTrue(settings.groupBy { it.category }.values.all { it.size <= 6 })
        assertTrue(B1Setting.VEHICLEGODMODE.matchesDescriptor(0x66270, 2))
        assertFalse(B1Setting.VEHICLEGODMODE.matchesDescriptor(0x67b60, 2))
        assertFalse(B1Setting.VEHICLEGODMODE.matchesDescriptor(0x66270, 4))
        assertTrue(settings.all { it.offset % 4 == 0 && it.offset != 0xbfcb0 && it.offset != 0xbfcd0 })
        for (s in settings) {
            val base = LeonidaBuild.imageBase
            val descriptor = ByteBuffer.allocate(32).order(ByteOrder.LITTLE_ENDIAN)
                .putLong(s.kind.toLong()).putLong((base + s.labelOffset.toULong()).toLong())
                .putLong((base + s.offset.toULong()).toLong()).putInt(0)
                .putInt(if (s.kind == 4) 2 else 0).array()
            assertTrue(validB1Descriptor(s, descriptor))
            descriptor[16] = (descriptor[16].toInt() xor 1).toByte()
            assertFalse(validB1Descriptor(s, descriptor))
            for (v in s.values.indices) {
                val pipe = ScriptedPipe(ok + ok)
                sendB1Setting(pipe, identity, s, v) { true }
                assertEquals(2, pipe.sent.size)
                val p = ByteBuffer.wrap(pipe.sent.first()).order(ByteOrder.LITTLE_ENDIAN)
                assertEquals(DebugCommands.MAGIC, p.int)
                assertEquals(0xBDAA0003.toInt(), p.int)
                assertEquals(16, p.int)
                assertEquals(identity.pid, p.int)
                assertEquals((base + s.offset.toULong()).toLong(), p.long)
                assertEquals(4, p.int)
                assertEquals(v, ByteBuffer.wrap(pipe.sent[1]).order(ByteOrder.LITTLE_ENDIAN).int)
            }
            val bad = ScriptedPipe(ok + ok)
            assertTrue(runCatching { sendB1Setting(bad, identity, s, s.values.size) { true } }.isFailure)
            assertTrue(bad.sent.isEmpty())
        }
    }
    @Test fun withdrawnAuthorizationAndRejectedStatusDoNotSendValue() {
        val s = B1Setting.NEVERWANTED
        var checks = 0
        val pipe = ScriptedPipe(ok + ok)
        assertTrue(runCatching { sendB1Setting(pipe, identity, s, 1) { ++checks == 1 } }.isFailure)
        assertEquals(1, pipe.sent.size)
        val rejected = ScriptedPipe(ByteArray(4))
        assertTrue(runCatching { sendB1Setting(rejected, identity, s, 1) { true } }.isFailure)
        assertEquals(1, rejected.sent.size)
    }
}
