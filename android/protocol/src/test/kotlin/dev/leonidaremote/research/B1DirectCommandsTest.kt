package dev.leonidaremote.research

import dev.leonidaremote.loader.DebugCommands
import org.junit.Test
import org.junit.Assert.*
import java.nio.ByteBuffer
import java.nio.ByteOrder

class B1DirectCommandsTest {
    private val identity=ForegroundIdentity(123,LeonidaBuild.TITLE,LeonidaBuild.APP_VERSION)
    private fun statuses()=ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN)
        .putInt(DebugCommands.WIRE_SUCCESS).putInt(DebugCommands.WIRE_SUCCESS).array()

    @Test fun exactDescriptorIdentityRequired() {
        val action=B1DirectAction.REPAIR
        assertEquals(action,B1DirectAction.forDescriptor(action.row,action.header,action.labelRva))
        assertNull(B1DirectAction.forDescriptor(action.row,action.header+1,action.labelRva))
        assertNull(B1DirectAction.forDescriptor(action.row+64,action.header,action.labelRva))
    }

    @Test fun allowedStudioCommandsAndExactRange() {
        for((offset,value) in listOf(0x9c0f0 to 0,0x9c0f0 to 326,0xc7450 to 1,0xc7450 to 111,0x9f14c to 1663,0x9f148 to 2))
            sendB1DirectWord(ScriptedPipe(statuses()),identity,offset,value) { true }
        for((offset,value) in listOf(0x9c0f0 to 327,0xc7450 to 112,0x9f14c to 1664,0x9f148 to 1,0x9f004 to 71))
            assertThrows(IllegalArgumentException::class.java) {
                sendB1DirectWord(ScriptedPipe(statuses()),identity,offset,value) { true }
            }
    }

    @Test fun separateGuardRequestBounds() {
        for((offset,value) in listOf(0x9c928 to 0,0x9c928 to 1663,0x9c92c to 6,0xc2154 to 1,0xc2154 to 111)) {
            val pipe=ScriptedPipe(statuses())
            sendB1DirectWord(pipe,identity,offset,value){true}
            assertEquals(2,pipe.sent.size)
            assertEquals((LeonidaBuild.imageBase+offset.toULong()).toLong(),
                ByteBuffer.wrap(pipe.sent.first()).order(ByteOrder.LITTLE_ENDIAN).getLong(16))
        }
        for((offset,value) in listOf(0x9c928 to -1,0x9c928 to 1664,0x9c92c to 7,0xc2154 to 0,0xc2154 to 112)) {
            val pipe=ScriptedPipe(statuses())
            assertThrows(IllegalArgumentException::class.java) { sendB1DirectWord(pipe,identity,offset,value){true} }
            assertTrue(pipe.sent.isEmpty())
        }
    }

    @Test fun quickAnimationCommandRange() {
        assertEquals(67,B1QuickAnimation.values().size)
        assertEquals((16..82).toList(),B1QuickAnimation.values().map { it.command })
        for(animation in B1QuickAnimation.values())
            sendB1DirectWord(ScriptedPipe(statuses()),identity,0xc9cd8,animation.command) { true }
        for(value in listOf(15,83,4095,4352))
            assertThrows(IllegalArgumentException::class.java) {
                sendB1DirectWord(ScriptedPipe(statuses()),identity,0xc9cd8,value) { true }
            }
    }
    @Test fun directClipCommandRange() {
        for(value in listOf(4096,4097,4351))
            sendB1DirectWord(ScriptedPipe(statuses()),identity,0xc9cd8,value) { true }
    }
    @Test fun everyStaticActionUsesTypedWord() {
        assertEquals(204,B1DirectAction.values().size)
        for(action in B1DirectAction.values())
            sendB1DirectWord(ScriptedPipe(statuses()),identity,action.mailbox,action.value) { true }
    }
    @Test fun authorizationAndUnsupportedGameRejectBeforeWrite() {
        assertThrows(DiagnosticException::class.java) {
            sendB1DirectWord(ScriptedPipe(statuses()),identity,0xc7450,1) { false }
        }
        assertThrows(IllegalArgumentException::class.java) {
            sendB1DirectWord(ScriptedPipe(statuses()),identity.copy(title="other"),0xc7450,1) { true }
        }
    }
}
