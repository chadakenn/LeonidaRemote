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

    @Test fun studioResourceSelectionRejectsWrongCategoryAndOrdinal() {
        val target = B1StudioTarget(B1StudioKind.WEAPON, 1, 1, 9, "Test weapon", "Test class")
        val classes = ByteArray(14 * 12)
        val rows = ByteArray(111 * 28)
        val labels = "\u0000Test class\u0000Test weapon\u0000".toByteArray()
        val c = java.nio.ByteBuffer.wrap(classes).order(java.nio.ByteOrder.LITTLE_ENDIAN)
        c.putShort(12, 8.toShort()).putShort(14, 5.toShort()).putInt(16, 1)
        java.nio.ByteBuffer.wrap(rows).order(java.nio.ByteOrder.LITTLE_ENDIAN).putShort(9*28+22, 12.toShort())
        validateB1StudioResource(target, classes, rows, labels)
        assertTrue(runCatching { validateB1StudioResource(target.copy(index = 0), classes, rows, labels) }.isFailure)
        assertTrue(runCatching { validateB1StudioResource(target.copy(name = "Wrong"), classes, rows, labels) }.isFailure)
        assertTrue(runCatching { validateB1StudioResource(target.copy(category = 0), classes, rows, labels) }.isFailure)
        val identity = ForegroundIdentity(100, LeonidaBuild.TITLE, LeonidaBuild.APP_VERSION)
        val cursor = B1MenuCursor(identity, true, 48, 0)
        assertTrue(b1StudioMoveConfirmed(cursor, cursor.copy(index = 1), target))
        assertFalse(b1StudioMoveConfirmed(cursor, cursor.copy(index = 2), target))
        assertFalse(b1StudioMoveConfirmed(cursor, cursor.copy(index = 1, page = 39), target))
    }

    @Test fun studioCategoryRoutesMatchPinnedOriginalPages() {
        for (kind in B1StudioKind.values()) {
            val route = kind.categoryRoute()
            assertEquals(0, route.first().page)
            assertEquals(route[1].page, route[0].submenu)
            assertEquals(kind.categoryPage, route.last().submenu)
            assertTrue(route.all { it.kind == 1 })
        }
        val character = B1StudioTarget(B1StudioKind.CHARACTER, 0, 0, 0, "Lucia Caminos", "Main Characters")
        assertEquals(1, character.categoryIndex)
        val vehicle = B1StudioTarget(B1StudioKind.VEHICLE, 0, 0, 0, "Vehicle", "Class")
        assertEquals(0, vehicle.categoryIndex)
    }
}
