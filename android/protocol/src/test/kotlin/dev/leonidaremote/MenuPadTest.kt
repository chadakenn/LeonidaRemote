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

    @Test fun originalActionRouteRejectsWrongPageOrParameterizedSubmenus() {
        val root = B1MenuStep(0, 5, 0x63530, 0xb01L, 0x76bb8, "Teleport Menu")
        val action = B1MenuStep(11, 0, 0x63ed0, 0xb0000L, 0x76bb8, "Teleport to waypoint")
        assertTrue(validB1ActionRoute(listOf(root, action)))
        assertFalse(validB1ActionRoute(listOf(action)))
        assertFalse(validB1ActionRoute(listOf(root, action.copy(page = 12))))
        assertFalse(validB1ActionRoute(listOf(root.copy(header = 0x100000b01L), action)))
        assertFalse(validB1ActionRoute(listOf(root, action.copy(header = 2L))))
    }
    @Test fun cursorMovementMustProgressWithoutOvershootOrSessionChange() {
        val identity = ForegroundIdentity(100, LeonidaBuild.TITLE, LeonidaBuild.APP_VERSION)
        val step = B1MenuStep(37, 8, 0x66130, 0x200000L, 0x7c934, "Fix engine")
        val cursor = B1MenuCursor(identity, true, 37, 4)
        assertTrue(b1MoveConfirmed(cursor, cursor.copy(index = 6), step))
        assertTrue(b1MoveConfirmed(cursor, cursor.copy(index = 8), step))
        assertFalse(b1MoveConfirmed(cursor, cursor.copy(index = 9), step))
        assertFalse(b1MoveConfirmed(cursor, cursor, step))
        assertFalse(b1MoveConfirmed(cursor, cursor.copy(index = 3), step))
        assertFalse(b1MoveConfirmed(cursor, cursor.copy(page = 38, index = 6), step))
        assertFalse(b1MoveConfirmed(cursor, cursor.copy(interactive = false, index = 6), step))
        assertFalse(b1MoveConfirmed(cursor, cursor.copy(identity = identity.copy(pid = 101), index = 6), step))
        assertTrue(b1MoveConfirmed(cursor.copy(index = 12), cursor.copy(index = 8), step))
    }
}
