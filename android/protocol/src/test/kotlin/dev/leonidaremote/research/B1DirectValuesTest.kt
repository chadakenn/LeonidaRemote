package dev.leonidaremote.research

import dev.leonidaremote.loader.DebugCommands
import org.junit.Assert.*
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

class B1DirectValuesTest {
    private val identity=ForegroundIdentity(123,LeonidaBuild.TITLE,LeonidaBuild.APP_VERSION)
    private val ok=ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(DebugCommands.WIRE_SUCCESS).array()

    @Test fun descriptorBoundsAndWireEncoding() {
        assertEquals(145,B1DirectValue.all.size)
        for(spec in B1DirectValue.all) {
            val base=LeonidaBuild.imageBase
            val descriptor=ByteBuffer.allocate(64).order(ByteOrder.LITTLE_ENDIAN)
                .putLong(spec.header).putLong((base+spec.labelRva.toULong()).toLong())
                .putLong((base+spec.offset.toULong()).toLong()).putInt(spec.min).putInt(spec.max)
                .putLong(if(spec.kind==3)spec.step.toLong() else 0L)
                .putLong(if(spec.kind==4)(base+0x65000uL).toLong() else 0L).putLong(0).putLong(spec.descriptorTag).array()
            assertTrue(spec.label,validB1DirectValueDescriptor(spec,descriptor))
            assertSame(spec,B1DirectValue.forDescriptor(spec.row,spec.header,spec.labelRva))
            assertNull(B1DirectValue.forDescriptor(spec.row,spec.header+256,spec.labelRva))
            descriptor[24]=(descriptor[24].toInt() xor 1).toByte()
            assertFalse(validB1DirectValueDescriptor(spec,descriptor))
            assertEquals(spec.min,spec.parse(if(spec.kind==4) spec.min.toString() else spec.display(spec.min)))
            assertFalse(spec.accepts(spec.min-1))
            assertFalse(spec.accepts(spec.max+1))
            if(spec.step>1) assertFalse(spec.accepts(spec.min+1))
            val pipe=ScriptedPipe(ok+ok)
            sendB1DirectValue(pipe,identity,spec,spec.min){true}
            assertEquals(2,pipe.sent.size)
            assertEquals(spec.min,ByteBuffer.wrap(pipe.sent[1]).order(ByteOrder.LITTLE_ENDIAN).int)
            val invalid=ScriptedPipe(ok+ok)
            assertTrue(runCatching{sendB1DirectValue(invalid,identity,spec,spec.max+1){true}}.isFailure)
            assertTrue(invalid.sent.isEmpty())
        }
    }

    @Test fun actionChoicesUseOnlyVerifiedTriggers() {
        val choices=B1DirectValue.all.filter { it.trigger!=null }
        assertEquals(17,choices.size)
        for(spec in choices) {
            val pipe=ScriptedPipe(ok+ok)
            sendB1DirectWord(pipe,identity,spec.triggerMailbox!!,spec.trigger!!){true}
            assertEquals(2,pipe.sent.size)
        }
        val invalid=ScriptedPipe(ok+ok)
        assertTrue(runCatching{sendB1DirectWord(invalid,identity,0x9cd54,0x7fff){true}}.isFailure)
        assertTrue(invalid.sent.isEmpty())
    }

    @Test fun initializedStatMetadataAndAdditionalTriggers() {
        val profiles=B1DirectValue.all
        assertEquals(12,profiles.count { it.readyOffset!=null })
        assertEquals(15,profiles.count { it.descriptorTag!=0L })
        assertEquals(setOf(9,10),profiles.filter { it.triggerMailbox==0x9f07c }.map { it.trigger }.toSet())
        assertEquals(1,profiles.single { it.row==0x68e40 }.trigger)
        assertEquals(0xbfea0,profiles.single { it.row==0x68e40 }.triggerMailbox)
    }

    @Test fun dictionaryCleanupCannotUseArbitraryPageOrState() {
        for((field,value) in listOf(B1DictionaryField.HIDDEN_PAGE to 0,B1DictionaryField.HIDDEN_PAGE to 71,
            B1DictionaryField.STATE to 0,B1DictionaryField.STATE to 1)) {
            sendB1DictionaryField(ScriptedPipe(ok+ok),identity,field,value){true}
        }
        for((field,value) in listOf(B1DictionaryField.HIDDEN_PAGE to 72,B1DictionaryField.STATE to 2)) {
            val pipe=ScriptedPipe(ok+ok)
            assertTrue(runCatching{sendB1DictionaryField(pipe,identity,field,value){true}}.isFailure)
            assertTrue(pipe.sent.isEmpty())
        }
    }
}
