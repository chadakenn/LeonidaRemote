package dev.leonidaremote.research

import dev.leonidaremote.loader.DebugCommands
import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.junit.Assert.*
import org.junit.Test

class B1GodWriteTest {
    private val identity = ForegroundIdentity(100, LeonidaBuild.TITLE, LeonidaBuild.APP_VERSION)
    private val ok = ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(DebugCommands.WIRE_SUCCESS).array()
    @Test fun onlyRequestedWordAndTwoStatuses() {
        for (enabled in listOf(true, false)) {
            val pipe = ScriptedPipe(ok + ok)
            sendB1GodRequested(pipe, identity, enabled)
            assertEquals(2, pipe.sent.size)
            val p = ByteBuffer.wrap(pipe.sent[0]).order(ByteOrder.LITTLE_ENDIAN)
            assertEquals(28, p.remaining())
            assertEquals(DebugCommands.MAGIC, p.int)
            assertEquals(0xBDAA0003.toInt(), p.int)
            assertEquals(16, p.int)
            assertEquals(identity.pid, p.int)
            assertEquals((LeonidaBuild.imageBase + 0xbfcd0uL).toLong(), p.long)
            assertEquals(4, p.int)
            assertEquals(if (enabled) 1 else 0, ByteBuffer.wrap(pipe.sent[1]).order(ByteOrder.LITTLE_ENDIAN).int)
        }
    }
    @Test fun rejectedFirstStatusSendsNoValue() {
        val pipe = ScriptedPipe(ByteArray(4))
        assertTrue(runCatching { sendB1GodRequested(pipe, identity, true) }.isFailure)
        assertEquals(1, pipe.sent.size)
    }
    @Test fun missingFinalStatusDoesNotRetry() {
        val pipe = ScriptedPipe(ok)
        assertTrue(runCatching { sendB1GodRequested(pipe, identity, true) }.isFailure)
        assertEquals(2, pipe.sent.size)
    }
    @Test fun unsupportedTitleSendsNothing() {
        val pipe = ScriptedPipe(ok + ok)
        assertTrue(runCatching { sendB1GodRequested(pipe, identity.copy(title = "OTHER"), true) }.isFailure)
        assertTrue(pipe.sent.isEmpty())
    }
}
