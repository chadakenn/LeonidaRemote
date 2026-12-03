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

    @Test fun capacityAndActions() {
        assertEquals(80,B1EntityKind.values().sumOf{it.capacity})
        assertEquals(7,B1EntityAction.values().size)
        assertTrue(B1EntityAction.GROUND.supports(B1EntityKind.PROP))
        assertFalse(B1EntityAction.GROUND.supports(B1EntityKind.VEHICLE))
    }
}
