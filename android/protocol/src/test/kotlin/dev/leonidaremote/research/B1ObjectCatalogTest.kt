package dev.leonidaremote.research

import dev.leonidaremote.loader.DebugCommands
import org.junit.Assert.*
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

class B1ObjectCatalogTest {
    private val identity=ForegroundIdentity(123,LeonidaBuild.TITLE,LeonidaBuild.APP_VERSION)
    private fun statuses()=ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN)
        .putInt(DebugCommands.WIRE_SUCCESS).putInt(DebugCommands.WIRE_SUCCESS).array()

    @Test fun rejectWrongResource() {
        assertEquals(13412,B1ObjectCatalog.COUNT)
        assertEquals(103,B1ObjectCatalog.GROUPS)
        assertFalse(runCatching{B1ObjectCatalog.parse(ByteArray(B1ObjectCatalog.SIZE))}.isSuccess)
    }
    @Test fun boundedObjectFieldsAndRequest() {
        val group=ByteArray(32)
        ByteBuffer.wrap(group).order(ByteOrder.LITTLE_ENDIAN).putInt(0).putInt(803)
        val record=ByteArray(48).also{it[0]=1}
        val target=B1CatalogObject(102,802,"example",group,record)
        assertTrue(target.valid())
        val pipe=ScriptedPipe(statuses())
        sendB1CatalogObject(pipe,identity,target){true}
        assertEquals((LeonidaBuild.imageBase+0xb9e30uL).toLong(),
            ByteBuffer.wrap(pipe.sent.first()).order(ByteOrder.LITTLE_ENDIAN).getLong(16))
        assertEquals(0x100000+802,ByteBuffer.wrap(pipe.sent.last()).order(ByteOrder.LITTLE_ENDIAN).int)
        for((field,value) in listOf(B1ObjectField.PAGE to 72,B1ObjectField.PAGE to 73,
            B1ObjectField.CATEGORY to 102,B1ObjectField.CACHE_CATEGORY to -1,B1ObjectField.CURSOR to 802)) {
            val writer=ScriptedPipe(statuses())
            sendB1ObjectField(writer,identity,field,value){true}
            assertEquals((LeonidaBuild.imageBase+field.offset.toULong()).toLong(),
                ByteBuffer.wrap(writer.sent.first()).order(ByteOrder.LITTLE_ENDIAN).getLong(16))
            assertEquals(value,ByteBuffer.wrap(writer.sent.last()).order(ByteOrder.LITTLE_ENDIAN).int)
        }
        for((field,value) in listOf(B1ObjectField.PAGE to 77,B1ObjectField.CATEGORY to 103,
            B1ObjectField.CURSOR to 803,B1ObjectField.STATUS to 2)) {
            val writer=ScriptedPipe(statuses())
            assertThrows(IllegalArgumentException::class.java){sendB1ObjectField(writer,identity,field,value){true}}
            assertTrue(writer.sent.isEmpty())
        }
    }
}
