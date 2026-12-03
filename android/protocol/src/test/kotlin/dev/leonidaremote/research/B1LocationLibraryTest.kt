package dev.leonidaremote.research

import dev.leonidaremote.loader.DebugCommands
import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.junit.Assert.*
import org.junit.Test

class B1LocationLibraryTest {
    private val identity=ForegroundIdentity(123,LeonidaBuild.TITLE,LeonidaBuild.APP_VERSION)
    private fun statuses()=ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN)
        .putInt(DebugCommands.WIRE_SUCCESS).putInt(DebugCommands.WIRE_SUCCESS).array()
    private fun target(kind:B1LocationKind,ordinal:Int=0,x:Float=100f,heading:Float=1e9f)=
        B1Location(kind,ordinal,"Example destination","",x.toRawBits(),200f.toRawBits(),3f.toRawBits(),heading.toRawBits())

    @Test fun originalDestinationTypesAndFieldEncoding() {
        assertEquals(2129,B1LocationKind.values().sumOf { it.count })
        for(kind in B1LocationKind.values()) {
            val entry=target(kind,kind.count-1)
            assertTrue(entry.valid())
            for(field in B1LocationField.values()) {
                val pipe=ScriptedPipe(statuses())
                sendB1LocationField(pipe,identity,entry,field){true}
                assertEquals((LeonidaBuild.imageBase+field.offset.toULong()).toLong(),ByteBuffer.wrap(pipe.sent.first()).order(ByteOrder.LITTLE_ENDIAN).getLong(16))
                assertEquals(entry.word(field),ByteBuffer.wrap(pipe.sent.last()).order(ByteOrder.LITTLE_ENDIAN).int)
            }
            val pipe=ScriptedPipe(statuses())
            sendB1LocationRequest(pipe,identity,entry){true}
            assertEquals((LeonidaBuild.imageBase+0x9f07cuL).toLong(),ByteBuffer.wrap(pipe.sent.first()).order(ByteOrder.LITTLE_ENDIAN).getLong(16))
            assertEquals(kind.command,ByteBuffer.wrap(pipe.sent.last()).order(ByteOrder.LITTLE_ENDIAN).int)
        }
    }
    @Test fun rejectInvalidLocationAndNonfiniteCoordinates() {
        for(entry in listOf(target(B1LocationKind.PLACE,-1),target(B1LocationKind.SECRET,566),
            target(B1LocationKind.PLACE,x=Float.NaN),target(B1LocationKind.SECRET,heading=Float.POSITIVE_INFINITY))) {
            val pipe=ScriptedPipe(statuses())
            assertThrows(IllegalArgumentException::class.java) { sendB1LocationRequest(pipe,identity,entry){true} }
            assertTrue(pipe.sent.isEmpty())
        }
    }
}
