package dev.leonidaremote.research

import dev.leonidaremote.compatibility.*
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

class V06EntitiesTest {
    private fun rejected(block: () -> Unit) = assertTrue("Expected bounded rejection", runCatching(block).isFailure)
    private fun original(): VerifiedRelease {
        val folder = System.getenv("LEONIDA_RESOURCES")
        assumeTrue("Private original is required", !folder.isNullOrBlank())
        return File(folder, "LeonidaMenu_v0.6.zip").inputStream().use { UniversalReleaseImporter.read(it) }
    }
    private fun word(value: Int) = ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(value).array()
    private inner class Fake(val release: VerifiedRelease, cold: Boolean = false) : V06ModIO {
        val identity = ForegroundIdentity(42, LeonidaBuild.TITLE, LeonidaBuild.APP_VERSION)
        val writes = mutableListOf<Pair<Int, Int>>()
        val values = mutableMapOf(V06EntityLayout.VEHICLE_REQUEST to -1,
            V06EntityLayout.OBJECT_STATUS to if (cold) 0 else 2,
            V06EntityLayout.CACHE_CATEGORY to if (cold) -1 else 0,
            V06EntityLayout.OBJECT_CATEGORY to 0,
            V06EntityLayout.CACHE_START to 0, V06EntityLayout.CACHE_COUNT to 1,
            0x147b90 to 103, 0x147b98 to 13412)
        var writable = true
        var badCode = false
        var badRecord = false
        var consume = true
        var authorized = true
        var withdrawOnCache = false
        var tick = 0
        private val objects = release.resource("objects")
        override fun version() {}
        override fun foreground() = identity
        override fun maps(pid: Int) = listOf(MapRange(LeonidaBuild.imageBase,
            LeonidaBuild.imageBase + 0x200000uL, if (writable) 7 else 5))
        override fun pause() {}
        override fun read(identity: ForegroundIdentity, ranges: List<MapRange>, offset: Int, size: Int, protection: Int): ByteArray {
            if (offset == V06Settings.TICK) return word(++tick)
            if (offset < 0x118000) return release.slice(V06EntityLayout.MENU + offset, size).also {
                if (badCode && protection == 5) it[0] = (it[0].toInt() xor 1).toByte()
            }
            if (offset >= V06EntityLayout.GROUPS && offset < V06EntityLayout.GROUPS + 103 * 32) {
                val at = 64 + offset - V06EntityLayout.GROUPS
                return objects.copyOfRange(at, at + size)
            }
            if (offset >= V06EntityLayout.CACHE && offset < V06EntityLayout.CACHE + 64 * 48) {
                val category = values.getValue(V06EntityLayout.OBJECT_CATEGORY)
                val first = ByteBuffer.wrap(objects).order(ByteOrder.LITTLE_ENDIAN).getInt(64 + category * 32)
                val at = 3360 + (first + values.getValue(V06EntityLayout.CACHE_START)) * 48 + offset - V06EntityLayout.CACHE
                return objects.copyOfRange(at, at + size).also { if (badRecord) it[0] = (it[0].toInt() xor 1).toByte() }
            }
            if (size == 4) return word(values[offset] ?: 0)
            return ByteArray(size)
        }
        override fun write(identity: ForegroundIdentity, offset: Int, value: Int, allowed: () -> Boolean) {
            check(allowed())
            assertTrue(v06EntityWordAllowed(offset, value))
            writes += offset to value
            values[offset] = value
            when (offset) {
                V06EntityLayout.MODEL_REQUEST, V06EntityLayout.OBJECT_REQUEST -> if (consume) values[offset] = 0
                V06EntityLayout.VEHICLE_REQUEST -> if (consume) values[offset] = -1
                V06EntityLayout.PAGE -> when (value) {
                    72 -> values[V06EntityLayout.OBJECT_STATUS] = 2
                    73 -> {
                        values[V06EntityLayout.CACHE_CATEGORY] = values.getValue(V06EntityLayout.OBJECT_CATEGORY)
                        values[V06EntityLayout.CACHE_START] = values.getValue(V06EntityLayout.CURSOR)
                        values[V06EntityLayout.CACHE_COUNT] = 1
                        if (withdrawOnCache) authorized = false
                    }
                }
            }
        }
        fun engine() = V06ModCommands(release, this)
    }

    @Test fun entityWireAllowlistHasOnlyReviewedOriginalFieldsAndBounds() {
        assertTrue(v06EntityWordAllowed(V06EntityLayout.MODEL_REQUEST, 2))
        assertFalse(v06EntityWordAllowed(V06EntityLayout.MODEL_REQUEST, 1))
        assertFalse(v06EntityWordAllowed(V06EntityLayout.MODEL_ARGUMENT, 1664))
        assertFalse(v06EntityWordAllowed(V06EntityLayout.VEHICLE_REQUEST, 327))
        assertFalse(v06EntityWordAllowed(V06EntityLayout.OBJECT_REQUEST, 0x100323))
        assertFalse(v06EntityWordAllowed(V06EntityLayout.PAGE, 71))
        assertFalse(v06EntityWordAllowed(V06EntityLayout.CACHE, 1))
        assertFalse(v06EntityWordAllowed(V06EntityLayout.OBJECT_SECONDARY, 1))
    }

    @Test fun privateOriginalEveryEntityWindowAndVehicleCatalogMatchExactV06() {
        val release = original()
        val windows = V06EntityLayout.modelCode + V06EntityLayout.vehicleCode + V06EntityLayout.objectCode +
            listOf(V06EntityLayout.characters, V06EntityLayout.characterClasses, V06EntityLayout.vehicles,
                V06EntityLayout.vehicleClasses, V06EntityLayout.vehicleLabels)
        windows.forEach { assertTrue(release.matchesWindow(V06EntityLayout.MENU + it.offset, it.size, it.sha256)) }
        val catalog = v06VehicleCatalog(release)
        assertEquals(327, catalog.size)
        assertEquals(327, catalog.map { it.id }.distinct().size)
        assertTrue(catalog.all { it.label.isNotBlank() && it.category.isNotBlank() })
        assertEquals(1664, UniversalCatalog.read(release, "data").count { it.category == "Characters" })
    }

    @Test fun privateOriginalModelStagesCanonicalOrdinalThenOneTrigger() {
        val io = Fake(original())
        val row = UniversalCatalog.read(io.release, "data").single { it.id == "table:4:0" }
        val result = io.engine().model(0, row.label) { io.authorized }
        assertEquals(B1DirectOutcome.CONSUMED, result.outcome)
        assertEquals(listOf(V06EntityLayout.MODEL_ARGUMENT to 0, V06EntityLayout.MODEL_REQUEST to 2), io.writes)
        io.values[V06EntityLayout.MODEL_BUSY] = 1
        rejected { io.engine().model(0, row.label) { true } }
        assertEquals(2, io.writes.size)
        rejected { io.engine().model(0, "Changed label") { true } }
        rejected { io.engine().model(1664, row.label) { true } }
        assertEquals(2, io.writes.size)
    }

    @Test fun privateOriginalVehicleUsesOneBoundedMailboxWriteAndNeverRetries() {
        val io = Fake(original())
        val row = v06VehicleCatalog(io.release)[326]
        io.consume = false
        assertEquals(B1DirectOutcome.UNCONFIRMED, io.engine().vehicle(326, row.label) { true }.outcome)
        assertEquals(listOf(V06EntityLayout.VEHICLE_REQUEST to 326), io.writes)
        rejected { io.engine().vehicle(326, row.label) { true } }
        assertEquals(1, io.writes.size)
    }

    @Test fun privateOriginalMismatchReadOnlyAndWithdrawnAuthorizationNeverPublish() {
        val release = original()
        val row = v06VehicleCatalog(release)[0]
        for (mutate in listOf<(Fake) -> Unit>({ it.badCode = true }, { it.writable = false },
            { it.authorized = false }, { it.values[V06Settings.guards[0]] = 1 })) {
            val io = Fake(release); mutate(io)
            rejected { io.engine().vehicle(0, row.label) { io.authorized } }
            assertTrue(io.writes.isEmpty())
        }
    }

    @Test fun privateOriginalReadyObjectCacheNeedsOnlyOneSpawnTrigger() {
        val io = Fake(original())
        val row = UniversalCatalog.read(io.release, "objects").single { it.id == "catalog:0:0" }
        assertEquals(B1DirectOutcome.CONSUMED, io.engine().objectSpawn(0, 0, row.label) { true }.outcome)
        assertEquals(listOf(V06EntityLayout.OBJECT_REQUEST to 0x100000), io.writes)
    }

    @Test fun privateOriginalColdObjectCacheLeasesAndRestoresSelectorsBeforeSpawn() {
        val io = Fake(original(), cold = true)
        val row = UniversalCatalog.read(io.release, "objects").single { it.id == "catalog:0:0" }
        assertEquals(B1DirectOutcome.CONSUMED, io.engine().objectSpawn(0, 0, row.label) { true }.outcome)
        assertEquals(listOf(72, 73, 0), io.writes.filter { it.first == V06EntityLayout.PAGE }.map { it.second })
        assertEquals(V06EntityLayout.OBJECT_REQUEST to 0x100000, io.writes.last())
        assertEquals(1, io.writes.count { it.first == V06EntityLayout.OBJECT_REQUEST })
    }

    @Test fun privateOriginalObjectMismatchAndWithdrawalCleanupOnlyOwnedPageWithoutSpawn() {
        val release = original()
        val row = UniversalCatalog.read(release, "objects").single { it.id == "catalog:0:0" }
        for (mutate in listOf<(Fake) -> Unit>({ it.badRecord = true }, { it.withdrawOnCache = true })) {
            val io = Fake(release, cold = true); mutate(io)
            rejected { io.engine().objectSpawn(0, 0, row.label) { io.authorized } }
            assertEquals(0, io.values[V06EntityLayout.PAGE])
            assertFalse(io.writes.any { it.first == V06EntityLayout.OBJECT_REQUEST })
            assertEquals(V06EntityLayout.PAGE to 0, io.writes.last())
        }
    }
}
