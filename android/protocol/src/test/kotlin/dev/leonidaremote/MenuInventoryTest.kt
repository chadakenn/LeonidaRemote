package dev.leonidaremote.research

import dev.leonidaremote.bridge.Catalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class MenuInventoryTest {
    private val inventory = parseMenuInventory(
        File("../app/src/main/assets/profiles/static-menu-inventory.json").readText(),
    )

    @Test fun pinnedChecklistMatchesTheAudit() {
        val summary = MenuParity.audit(inventory)
        assertEquals(28, summary.pages)
        assertEquals(461, summary.rows)
        assertEquals(5, summary.bridgeLinks)
        assertEquals(456, summary.disabledRows)
        assertEquals(111, summary.kinds.getValue("toggle"))
        assertEquals(111, summary.kinds.getValue("action"))
        assertEquals(54, summary.kinds.getValue("slider"))
        assertEquals(42, summary.kinds.getValue("selector"))
        assertEquals(67, summary.kinds.getValue("submenu"))
        assertFalse(inventory.liveEnabled)
        assertTrue(inventory.pages.all { page -> page.rows.all { !it.liveEnabled } })
    }

    @Test fun bridgeLinksStayOnTheOriginalRows() {
        assertEquals(Catalog.wireIds, MenuParity.bridgeLinks.map { it.catalogId }.toSet())
        assertEquals("player.god", MenuParity.bridgeId("kSelf", inventory.page("kSelf").rows[1]))
        assertEquals("vehicle.god", MenuParity.bridgeId("kVehicle", inventory.page("kVehicle").rows[13]))
        assertNull(MenuParity.bridgeId("kVehicle", inventory.page("kVehicle").rows[1]))
        val hotkey = inventory.page("kHotkeys").rows.first { it.label == "God mode" }
        assertEquals("selector", hotkey.kind)
        assertNull(MenuParity.bridgeId("kHotkeys", hotkey))
        assertNull(MenuParity.bridgeId("kSelf", inventory.page("kSelf").rows.first { it.label == "Super jump" }))
    }

    @Test fun correctedControlTypes() {
        fun row(table: String, label: String) = inventory.page(table).rows.first { it.label == label }
        assertEquals("submenu", row("kWeapon", "Give weapon").kind)
        assertEquals("selector", row("kWeapon", "Explosive bullets").kind)
        assertEquals("selector", row("kWeapon", "Shoot peds").kind)
        assertEquals("toggle", row("kVehicle", "Spawn customized").kind)
        assertEquals("toggle", row("kPlayer", "Play the story as this model").kind)
        assertEquals(MenuDestination.Weapons, MenuParity.destination("kWeapon", row("kWeapon", "Give weapon")))
        assertNull(MenuParity.destination("kTeleport", row("kTeleport", "Places")))
        assertNull(MenuParity.destination("kVehicle", row("kVehicle", "Customize")))
        assertNull(MenuParity.destination("kMain", row("kMain", "Settings")))
    }

    @Test fun displayLabelsDecodeAmpersandsOnly() {
        val labels = inventory.page("kAnim").rows.map { it.label }
        assertTrue(labels.any { it == "Phone & selfies (2018)" })
        assertTrue(labels.none { ("&" + "amp;") in it })
    }

    @Test fun rejectsAShortElfForBothLibraries() {
        assertTrue(runCatching { importDisplayLibraries(byteArrayOf(1, 2, 3).inputStream()) }.isFailure)
        assertTrue(runCatching { WeaponLibrary.importElf(byteArrayOf(1).inputStream()) }.isFailure)
    }
}
