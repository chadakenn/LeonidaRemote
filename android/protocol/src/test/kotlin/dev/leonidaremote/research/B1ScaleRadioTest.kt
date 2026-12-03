package dev.leonidaremote.research

import dev.leonidaremote.loader.DebugCommands
import org.junit.Assert.*
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

class B1ScaleRadioTest {
    private val identity=ForegroundIdentity(123,LeonidaBuild.TITLE,LeonidaBuild.APP_VERSION)
    private fun pipe()=ScriptedPipe(ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN)
        .putInt(DebugCommands.WIRE_SUCCESS).putInt(DebugCommands.WIRE_SUCCESS).array())
    private fun target(kind:B1EntityKind):B1EntitySlot {
        val bytes=ByteArray(kind.capacity*kind.stride)
        bytes[0]=42
        return readB1EntityTable(identity,kind,bytes).single()
    }
    private fun assertWord(pipe:ScriptedPipe,offset:Int,value:Int) {
        assertEquals((LeonidaBuild.imageBase+offset.toULong()).toLong(),
            ByteBuffer.wrap(pipe.sent.first()).order(ByteOrder.LITTLE_ENDIAN).getLong(16))
        assertEquals(value,ByteBuffer.wrap(pipe.sent.last()).order(ByteOrder.LITTLE_ENDIAN).int)
    }
    @Test fun scalePreviewAndRestoreWords() {
        val prop=target(B1EntityKind.PROP)
        for(value in listOf(100)+B1ScalePreview.values().map{it.percent}) {
            val p=pipe()
            sendB1ScaleField(p,identity,prop,B1ScaleField.PERCENT,value){true}
            assertWord(p,0x9c6b0,value)
        }
        for(page in listOf(0,77)) {
            val p=pipe()
            sendB1ScaleField(p,identity,prop,B1ScaleField.PAGE,page){true}
            assertWord(p,0x9f004,page)
        }
        for(value in listOf(-1,0,999,1001)) {
            val p=pipe()
            assertThrows(IllegalArgumentException::class.java){sendB1ScaleField(p,identity,prop,B1ScaleField.PERCENT,value){true}}
            assertTrue(p.sent.isEmpty())
        }
        val p=pipe()
        assertThrows(IllegalArgumentException::class.java){sendB1ScaleField(p,identity,target(B1EntityKind.PED),B1ScaleField.PERCENT,150){true}}
        assertTrue(p.sent.isEmpty())
    }
    @Test fun originalRadioWheelToggle() {
        for(setting in B1RadioWheel.values()) {
            val p=pipe()
            sendB1RadioWheel(p,identity,setting){true}
            assertWord(p,0xc8874,setting.value)
        }
        val p=pipe()
        assertFalse(runCatching{sendB1RadioWheel(p,identity,B1RadioWheel.ENABLE){false}}.isSuccess)
        assertTrue(p.sent.isEmpty())
    }
}
