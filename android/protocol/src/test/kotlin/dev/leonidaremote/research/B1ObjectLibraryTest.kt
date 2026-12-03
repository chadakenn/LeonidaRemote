package dev.leonidaremote.research

import dev.leonidaremote.loader.DebugCommands
import org.junit.Test
import org.junit.Assert.*
import java.nio.ByteBuffer
import java.nio.ByteOrder

class B1ObjectLibraryTest {
    @Test fun favoriteObjectCommandBounds() {
        val ok=ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(DebugCommands.WIRE_SUCCESS).array()
        val identity=ForegroundIdentity(123,LeonidaBuild.TITLE,LeonidaBuild.APP_VERSION)
        assertEquals(49,B1ObjectLibrary.COUNT)
        for(i in 1..49) {
            val pipe=ScriptedPipe(ok+ok)
            sendB1DirectWord(pipe,identity,0xb9e34,i){true}
            assertEquals(2,pipe.sent.size)
            val request=ByteBuffer.wrap(pipe.sent.first()).order(ByteOrder.LITTLE_ENDIAN)
            assertEquals(DebugCommands.MAGIC,request.int)
            assertEquals(0xBDAA0003.toInt(),request.int)
            assertEquals(16,request.int)
            assertEquals(identity.pid,request.int)
            assertEquals((LeonidaBuild.imageBase+0xb9e34uL).toLong(),request.long)
            assertEquals(4,request.int)
            assertEquals(i,ByteBuffer.wrap(pipe.sent.last()).order(ByteOrder.LITTLE_ENDIAN).int)
        }
        for(i in listOf(-1,0,50,Int.MAX_VALUE)) {
            val pipe=ScriptedPipe(ok+ok)
            assertTrue(runCatching { sendB1DirectWord(pipe,identity,0xb9e34,i){true} }.isFailure)
            assertTrue(pipe.sent.isEmpty())
        }
    }
    @Test fun rejectInvalidResourceTable() {
        val rows=ByteArray(49*16)
        val labels=ByteArray(583)
        assertTrue(runCatching { B1ObjectLibrary.parse(rows,labels) }.isFailure)
        assertFalse(B1ObjectLibrary.matches(B1FavoriteObject(0,0,0,"Invalid"),rows,labels))
    }
}
