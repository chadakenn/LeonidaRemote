package dev.leonidaremote

import dev.leonidaremote.community.CommunityKind
import dev.leonidaremote.community.CommunityXml
import dev.leonidaremote.compatibility.*
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

/**
 * Browse-only contract for characters, outfits, garments, vehicles and animations.
 * Identical catalog bytes do not authorize a command adapter.
 */
class V06StudioCompatibilityTest {
    private val releases = listOf("v0.4b1", "v0.5b", "v0.6").map { version ->
        version to CompatibilityProfiles.builtIn.single { it.release == version }
    }.toMap()
    private val blockedOnV06 = listOf(
        "command.direct", "command.live_settings", "command.god",
        "animation.paired", "wardrobe.worn_items", "vehicle.stance",
        "catalog.animations", "catalog.data", "catalog.objects", "catalog.vehicle_parts",
        "catalog.characters", "catalog.wardrobe", "catalog.vehicles", "catalog.controls",
        "command.player.infinite_health", "command.player.no_ragdoll",
        "command.player.infinite_breath", "command.player.never_wanted",
        "command.vehicle.god_mode", "command.vehicle.no_visual_damage", "command.vehicle.infinite_fuel",
    )

    private fun rejected(block: () -> Unit) = assertTrue("Expected rejection", runCatching(block).isFailure)

    @Test fun browsingStaysAvailableAndStudioCommandsStayBlocked() {
        val v04 = releases.getValue("v0.4b1")
        val v05 = releases.getValue("v0.5b")
        val v06 = releases.getValue("v0.6")
        assertEquals("v04b1", v04.commandAdapter)
        assertEquals("v05-basic", v05.commandAdapter)
        assertEquals("none", v06.commandAdapter)
        listOf("catalog.animations", "catalog.data", "catalog.objects", "catalog.vehicle_parts").forEach {
            assertTrue(CapabilityRegistry(v06).canBrowse(it))
            rejected { CapabilityRegistry(v06).requireCommand(it, v06.loaderSha256) }
        }
        assertFalse(CapabilityRegistry(v04).canBrowse("catalog.vehicle_parts"))
        assertTrue(CapabilityRegistry(v05).canBrowse("catalog.controls"))
        assertFalse(CapabilityRegistry(v06).canBrowse("catalog.controls"))
        assertFalse(CapabilityRegistry(v06).canBrowse("animation.paired"))
        assertFalse(CapabilityRegistry(v06).canBrowse("wardrobe.worn_items"))
        blockedOnV06.forEach { id ->
            rejected { CapabilityRegistry(v06).requireCommand(id, v06.loaderSha256) }
            rejected { CapabilityRegistry(v05).requireCommand(id, v06.loaderSha256) }
            rejected { CapabilityRegistry(v04).requireCommand(id, v06.loaderSha256) }
        }
        CompatibilityProfile.V05_COMMANDS.forEach { id ->
            CapabilityRegistry(v05).requireCommand(id, v05.loaderSha256)
            rejected { CapabilityRegistry(v06).requireCommand(id, v06.loaderSha256) }
            rejected { CapabilityRegistry(v05).requireCommand(id, v06.loaderSha256) }
        }
        CapabilityRegistry(v04).requireCommand("command.direct", v04.loaderSha256)
        rejected { v06.copy(commandAdapter = "v05-basic").validate() }
        rejected { v06.copy(commandAdapter = "v04b1").validate() }
        rejected { v05.copy(commandAdapter = "v04b1").validate() }
        val offsets = releases.values.map { profile -> profile.resources.single { it.id == "animations" }.offset }
        assertEquals(offsets.size, offsets.distinct().size)
    }

    @Test fun characterVehicleAndPairedFavoritesStayReleaseScoped() {
        val shared = FavoriteIdentities.legacyResources
        val animation = FavoriteIdentities.create("ANIMATION", "dict:1", "v0.4b1", shared)
        val garment = FavoriteIdentities.create("WARDROBE", "GARMENT:42", "v0.4b1", mapOf("wardrobe:GARMENT:42" to "ab".repeat(32)))
        assertTrue(animation.availableIn("v0.6", shared))
        assertTrue(garment.availableIn("v0.6", mapOf("wardrobe:GARMENT:42" to "ab".repeat(32))))
        listOf(
            "CHARACTER" to "table:4:0",
            "VEHICLE" to "12",
            "VEHICLE_PART" to "part:00000001",
            "PAIRED_ANIMATION" to "fist-bump",
            "WARDROBE_VARIANT" to "variant:1",
        ).forEach { (group, id) ->
            val favorite = FavoriteIdentities.create(group, id, "v0.5b", shared)
            assertNull(favorite.resourceSha256)
            assertTrue(favorite.availableIn("v0.5b", shared))
            assertFalse(favorite.availableIn("v0.6", shared))
            assertFalse(favorite.availableIn("v0.4b1", shared))
        }
    }

    @Test fun privateOriginalsShareCatalogBytesAndKeepCommandsPinned() {
        val folder = System.getenv("LEONIDA_RESOURCES")?.let(::File)
        assumeTrue("Set LEONIDA_RESOURCES for private original checks", folder?.isDirectory == true)
        val imported = releases.keys.associateWith { version ->
            File(folder, "LeonidaMenu_$version.zip").inputStream().use { UniversalReleaseImporter.read(it) }
        }
        val v04 = imported.getValue("v0.4b1")
        val v05 = imported.getValue("v0.5b")
        val v06 = imported.getValue("v0.6")
        assertArrayEquals(v05.resource("animations"), v06.resource("animations"))
        assertArrayEquals(v04.resource("animations"), v06.resource("animations"))
        assertArrayEquals(v05.resource("objects"), v06.resource("objects"))
        assertArrayEquals(v04.resource("objects"), v06.resource("objects"))
        assertArrayEquals(v05.resource("data"), v06.resource("data"))
        assertFalse(v04.resource("data").contentEquals(v05.resource("data")))
        fun rows(release: VerifiedRelease, resource: String) =
            UniversalCatalog.read(release, resource).map { it.id to it.label }
        assertEquals(rows(v04, "animations"), rows(v06, "animations"))
        assertEquals(70119, rows(v06, "animations").size)
        assertEquals(rows(v04, "objects"), rows(v06, "objects"))
        assertEquals(13412, rows(v06, "objects").size)
        fun characters(release: VerifiedRelease) =
            UniversalCatalog.read(release, "data").filter { it.category == "Characters" }.map { it.id to it.label }
        assertEquals(1664, characters(v04).size)
        assertEquals(characters(v04), characters(v05))
        assertEquals(characters(v05), characters(v06))
        fun wardrobe(release: VerifiedRelease) = V05Resources.wardrobe(release)
        val garments04 = wardrobe(v04).filter { it.kind == WardrobeResourceKind.GARMENT }.associate { it.identity to it.recordSha256 }
        val garments05 = wardrobe(v05).filter { it.kind == WardrobeResourceKind.GARMENT }.associate { it.identity to it.recordSha256 }
        val garments06 = wardrobe(v06).filter { it.kind == WardrobeResourceKind.GARMENT }.associate { it.identity to it.recordSha256 }
        assertEquals(12337, garments04.size)
        assertEquals(12352, garments05.size)
        assertEquals(garments05, garments06)
        assertTrue(garments04.all { (id, digest) -> garments06[id] == digest })
        assertEquals(15, garments06.keys.minus(garments04.keys).size)
        val outfits04 = wardrobe(v04).filter { it.kind == WardrobeResourceKind.OUTFIT }.associate { it.identity to it.recordSha256 }
        val outfits06 = wardrobe(v06).filter { it.kind == WardrobeResourceKind.OUTFIT }.associate { it.identity to it.recordSha256 }
        assertEquals(1404, outfits04.size)
        assertEquals(outfits04, outfits06)
        val parts05 = V05Resources.vehicleParts(v05).map { it.identity to it.label }
        val parts06 = V05Resources.vehicleParts(v06).map { it.identity to it.label }
        assertEquals(3568, parts05.size)
        assertEquals(parts05, parts06)
        rejected { V05Resources.vehicleParts(v04) }
        rejected { V05OriginalMenu.read(v06) }
        rejected { V05OriginalMenu.read(v04) }
        assertTrue(V05OriginalMenu.read(v05).isNotEmpty())
    }

    @Test fun communityTransferKeepsOriginalBytesAndDocumentedFolders() {
        val destinations = mapOf(
            CommunityKind.OUTFIT to "outfits",
            CommunityKind.GARAGE to "garage",
            CommunityKind.MODELS to "favorites",
            CommunityKind.MAP to "spooner/maps",
            CommunityKind.BUILD to "spooner/vehicles",
            CommunityKind.TELEPORT to "teleports",
        )
        destinations.forEach { (kind, directory) ->
            assertEquals(directory, kind.directory)
            val segments = directory.split('/')
            assertTrue(segments.none { it.isEmpty() || it == "." || it == ".." })
            assertFalse(directory.startsWith("/") || directory.contains('\\'))
        }
        val outfit = "<Outfit version=\"1\" name=\"Look\" author=\"A\" model=\"0x1\"><Item hash=\"0xF0F10001\"/></Outfit>"
        val saved = CommunityXml.read(outfit.byteInputStream())
        assertEquals(CommunityKind.OUTFIT, saved.kind)
        assertEquals("outfits", saved.kind.directory)
        assertArrayEquals(outfit.toByteArray(), saved.bytes)
        val garage = "<Vehicle version=\"1\" name=\"Car\" model=\"0x1\"><Part hash=\"0xFEEC00FA\"/></Vehicle>"
        val car = CommunityXml.read(garage.byteInputStream())
        assertEquals(CommunityKind.GARAGE, car.kind)
        assertArrayEquals(garage.toByteArray(), car.bytes)
        val name = "a".repeat(31)
        assertEquals(name, CommunityXml.read("<Favorites name=\"$name\"><Model hash=\"1\"/></Favorites>".byteInputStream()).name)
        assertTrue(runCatching {
            CommunityXml.read("<Favorites name=\"${"a".repeat(32)}\"><Model hash=\"1\"/></Favorites>".byteInputStream())
        }.isFailure)
        assertTrue(runCatching {
            CommunityXml.read("<Favorites name=\"${"é".repeat(16)}\"><Model hash=\"1\"/></Favorites>".byteInputStream())
        }.isFailure)
        val bulky = "<Outfit name=\"N\" model=\"1\"><!--" + "A".repeat(70_000) + "--></Outfit>"
        assertTrue(bulky.toByteArray().size > 64 * 1024)
        assertTrue(bulky.toByteArray().size < CommunityXml.MAX_BYTES)
        assertTrue(runCatching { CommunityXml.read(bulky.byteInputStream()) }.isFailure)
        assertEquals(384 * 1024, CommunityXml.MAX_BYTES)
    }
}
