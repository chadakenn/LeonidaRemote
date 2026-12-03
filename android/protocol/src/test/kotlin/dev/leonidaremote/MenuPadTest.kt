package dev.leonidaremote.research

import org.junit.Assert.*
import org.junit.Test

class MenuPadTest {
    @Test fun neutralAndButtonPackets() {
        assertEquals("0,0,128,128,128,128,0,0", menuPadPacket(0, null))
        assertEquals("1,16384,128,128,128,128,0,0", menuPadPacket(1, MenuPad.CROSS))
        assertEquals("4294967295,36,128,128,128,128,0,0", menuPadPacket(0xffffffffL, MenuPad.MENU))
        assertTrue(MenuPad.values().all { it.mask and 0x0013fffe == it.mask })
        assertTrue(runCatching { menuPadPacket(-1, null) }.isFailure)
    }
}
