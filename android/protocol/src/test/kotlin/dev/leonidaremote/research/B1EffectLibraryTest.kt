package dev.leonidaremote.research

import dev.leonidaremote.loader.DebugCommands
import org.junit.Test
import org.junit.Assert.*
import java.nio.ByteBuffer
import java.nio.ByteOrder

class B1EffectLibraryTest {
    @Test fun exactRecordAndCommandEncoding() {
        assertEquals(377,B1EffectCategory.values().sumOf { it.count })
        val cat=B1EffectCategory.FOG
        val rows=ByteArray(cat.count*8)
        val key=8296
        val hash=0x97f0ee9f.toInt()
        ByteBuffer.wrap(rows).order(ByteOrder.LITTLE_ENDIAN).putInt(key).putInt(hash)
        val effect=B1Effect(cat,0,key,hash,"Dense fog")
        assertTrue(matchesB1Effect(effect,rows))
        assertFalse(matchesB1Effect(B1Effect(cat,0,key,hash+1,"Wrong hash"),rows))
        assertFalse(matchesB1Effect(B1Effect(cat,1,key,hash,"Wrong index"),rows))
        assertFalse(matchesB1Effect(effect,rows.copyOf(7)))
        val ok=ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(DebugCommands.WIRE_SUCCESS).array()
        val identity=ForegroundIdentity(123,LeonidaBuild.TITLE,LeonidaBuild.APP_VERSION)
        val pipe=ScriptedPipe(ok+ok)
        sendB1Effect(pipe,identity,effect){true}
        assertEquals(2,pipe.sent.size)
        val packet=ByteBuffer.wrap(pipe.sent.first()).order(ByteOrder.LITTLE_ENDIAN)
        assertEquals(DebugCommands.MAGIC,packet.int)
        assertEquals(0xBDAA0003.toInt(),packet.int)
        assertEquals(16,packet.int)
        assertEquals(123,packet.int)
        assertEquals((LeonidaBuild.imageBase+0xb3808uL).toLong(),packet.long)
        assertEquals(4,packet.int)
        assertEquals(hash,ByteBuffer.wrap(pipe.sent.last()).order(ByteOrder.LITTLE_ENDIAN).int)
        val invalid=ScriptedPipe(ok+ok)
        assertTrue(runCatching { sendB1Effect(invalid,identity,B1Effect(cat,0,key,1,"Reserved")) {true} }.isFailure)
        assertTrue(invalid.sent.isEmpty())
    }
    @Test fun rejectMalformedResource() {
        assertTrue(runCatching { B1EffectLibrary.parse(ByteArray(0x800000)) }.isFailure)
    }
}
