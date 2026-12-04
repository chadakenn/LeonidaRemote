package dev.leonidaremote.research

import org.junit.Assert.*
import org.junit.Test

class B1EntityLibraryTest {
    private val identity=ForegroundIdentity(123,LeonidaBuild.TITLE,LeonidaBuild.APP_VERSION)

    @Test fun snapshotsRejectReplacedSlots() {
        val kind=B1EntityKind.PROP
        val bytes=ByteArray(kind.capacity*16)
        bytes[16]=42
        val labels=ByteArray(kind.capacity*28)
        "chair".toByteArray().copyInto(labels,28)
        val slots=readB1EntityTable(identity,kind,bytes,labels)
        assertEquals(1,slots.size)
        val slot=slots.single()
        assertEquals(1,slot.index)
        assertEquals("Prop 2 · chair",slot.label)
        assertEquals(identity,slot.identity)
        assertTrue(slot.matches(bytes.copyOfRange(16,32)))
        bytes[16]=43
        assertFalse(slot.matches(bytes.copyOfRange(16,32)))
        assertFalse(slot.matches(ByteArray(16)))
    }

    @Test fun recoveredVehicleKeysAreDistinct() {
        assertEquals(286,B1VehicleModelKeys.keys.size)
        assertEquals(213,B1VehicleModelKeys.embeddedKeys.size)
        assertEquals(73,B1VehicleModelKeys.externalKeys.size)
        assertEquals("stanier55 (catalog model)",B1VehicleModelKeys.label(0x2bd3b846))
        assertEquals("bison4 (catalog model)",B1VehicleModelKeys.label(0xa5be6c3c.toInt()))
        assertEquals(0x00abb0c0,B1VehicleModelKeys.hash("carbonrs"))
        assertEquals(0xff2cd77b.toInt(),B1VehicleModelKeys.hash("bogan"))
        assertEquals("carbonrs (model)",B1VehicleModelKeys.label(0x00abb0c0))
        assertEquals("hermes (model)",B1VehicleModelKeys.label(15219735))
        assertEquals("baller8 (model)",B1VehicleModelKeys.label(3431608412L.toInt()))
    }

    @Test fun entityWireSelectorsAndBoundaries() {
        val kind=B1EntityKind.PED
        val bytes=ByteArray(kind.capacity*kind.stride)
        bytes[16]=42
        val target=readB1EntityTable(identity,kind,bytes).single()
        val status=java.nio.ByteBuffer.allocate(8).order(java.nio.ByteOrder.LITTLE_ENDIAN)
            .putInt(dev.leonidaremote.loader.DebugCommands.WIRE_SUCCESS)
            .putInt(dev.leonidaremote.loader.DebugCommands.WIRE_SUCCESS).array()
        for(selectKind in listOf(true,false)) {
            val pipe=ScriptedPipe(status)
            sendB1EntitySelection(pipe,identity,target,selectKind){true}
            val address=java.nio.ByteBuffer.wrap(pipe.sent.first()).order(java.nio.ByteOrder.LITTLE_ENDIAN).getLong(16)
            assertEquals((LeonidaBuild.imageBase+(if(selectKind)0xba1a0uL else 0xba1a4uL)).toLong(),address)
            assertEquals(if(selectKind)kind.code else target.index,java.nio.ByteBuffer.wrap(pipe.sent.last()).order(java.nio.ByteOrder.LITTLE_ENDIAN).int)
        }
        for(value in listOf(0x200000,0x20067f)+B1EntityAction.values().map{it.command}) {
            val pipe=ScriptedPipe(status)
            sendB1DirectWord(pipe,identity,0xb9e30,value){true}
            assertEquals(2,pipe.sent.size)
        }
        val pipe=ScriptedPipe(status)
        assertFalse(runCatching{sendB1DirectWord(pipe,identity,0xb9e30,0x200680){true}}.isSuccess)
        assertTrue(pipe.sent.isEmpty())
    }

    @Test fun boundedTransformValuesAndWireEncoding() {
        assertEquals(12,B1EntityNudge.values().size)
        assertEquals(100,B1EntityNudge.X_PLUS.next(0))
        assertEquals(-100,B1EntityNudge.Y_MINUS.next(0))
        assertEquals(-170,B1EntityNudge.RZ_PLUS.next(175))
        assertEquals(170,B1EntityNudge.RY_MINUS.next(-175))
        assertFalse(runCatching { B1EntityNudge.X_PLUS.next(1000000) }.isSuccess)
        assertFalse(runCatching { B1EntityNudge.RX_PLUS.next(Int.MAX_VALUE) }.isSuccess)
        val kind=B1EntityKind.PROP
        val bytes=ByteArray(kind.capacity*kind.stride)
        bytes[0]=42
        val target=readB1EntityTable(identity,kind,bytes).single()
        val statuses=java.nio.ByteBuffer.allocate(8).order(java.nio.ByteOrder.LITTLE_ENDIAN)
            .putInt(dev.leonidaremote.loader.DebugCommands.WIRE_SUCCESS)
            .putInt(dev.leonidaremote.loader.DebugCommands.WIRE_SUCCESS).array()
        for(axis in B1EntityNudge.values()) {
            val pipe=ScriptedPipe(statuses)
            sendB1EntityNudge(pipe,identity,target,axis,0){true}
            assertEquals((LeonidaBuild.imageBase+axis.field.toULong()).toLong(),
                java.nio.ByteBuffer.wrap(pipe.sent.first()).order(java.nio.ByteOrder.LITTLE_ENDIAN).getLong(16))
            assertEquals(axis.next(0),java.nio.ByteBuffer.wrap(pipe.sent.last()).order(java.nio.ByteOrder.LITTLE_ENDIAN).int)
            assertFalse(axis.supports(B1EntityKind.STASH))
            assertFalse(axis.supports(B1EntityKind.VEHICLE))
        }
    }

    @Test fun capacityAndActions() {
        assertEquals(80,B1EntityKind.values().sumOf{it.capacity})
        assertEquals(7,B1EntityAction.values().size)
        assertTrue(B1EntityAction.GROUND.supports(B1EntityKind.PROP))
        assertFalse(B1EntityAction.GROUND.supports(B1EntityKind.VEHICLE))
    }
}
