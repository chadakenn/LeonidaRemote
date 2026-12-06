package dev.leonidaremote.research

import dev.leonidaremote.compatibility.*
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

class V06WardrobeAnimationTest {
    private val identity = ForegroundIdentity(42, LeonidaBuild.TITLE, LeonidaBuild.APP_VERSION)
    private fun original(): VerifiedRelease {
        val folder = System.getenv("LEONIDA_RESOURCES")
        assumeTrue("Private original is required for runtime code fixtures", !folder.isNullOrBlank())
        return File(folder, "LeonidaMenu_v0.6.zip").inputStream().use { UniversalReleaseImporter.read(it) }
    }
    private fun rejected(block: () -> Unit) = assertTrue("Expected rejection", runCatching(block).isFailure)
    private inner class Fake(private val release: VerifiedRelease) : V06ModIO {
        val fields = mutableMapOf<Int, Int>()
        val writes = mutableListOf<Pair<Int, Int>>()
        var tick = 0
        var reads = 0
        var consume = true
        var dictionaryCompletes = true
        var writeHook: ((Int, Int) -> Unit)? = null
        override fun version() {}
        override fun foreground() = identity
        override fun maps(pid: Int) = listOf(MapRange(LeonidaBuild.imageBase, LeonidaBuild.imageBase + 0x200000uL, 7))
        override fun read(identity: ForegroundIdentity, ranges: List<MapRange>, offset: Int, size: Int, protection: Int): ByteArray {
            reads++
            if (offset == V06Settings.TICK) return ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(++tick).array()
            if (protection == 5) return release.slice(V06ModCommands.MENU + 0x1000 + offset, size)
            if (offset == V06WardrobeAnimationLayout.NAMES) return ByteArray(size).also {
                "First clip".toByteArray().copyInto(it)
                if (size > 32) "Second clip".toByteArray().copyInto(it, 32)
            }
            return ByteBuffer.allocate(size).order(ByteOrder.LITTLE_ENDIAN).also { b ->
                for (i in 0 until size / 4) b.putInt(fields[offset + i * 4] ?: 0)
            }.array()
        }
        override fun write(identity: ForegroundIdentity, offset: Int, value: Int, allowed: () -> Boolean) {
            check(allowed()); writes += offset to value; fields[offset] = value; writeHook?.invoke(offset, value)
        }
        override fun pause() {
            if (consume) {
                listOf(V06WardrobeAnimationLayout.GARMENT, V06WardrobeAnimationLayout.OUTFIT,
                    V06WardrobeAnimationLayout.COMMAND).forEach { fields[it] = 0 }
            }
            if (dictionaryCompletes && fields[V06WardrobeAnimationLayout.PAGE] == 71 && fields[V06WardrobeAnimationLayout.STATE] == 1) {
                fields[V06WardrobeAnimationLayout.STATE] = 2
                fields[V06WardrobeAnimationLayout.COUNT] = 2
                fields[V06WardrobeAnimationLayout.NAME_PROGRESS] = 2
                fields[V06WardrobeAnimationLayout.HASHES] = 0x12345678
                fields[V06WardrobeAnimationLayout.HASHES + 4] = 0x23456789
            }
        }
    }

    @Test fun compiledWritesExcludeOldMailboxesAndArbitraryValues() {
        assertTrue(v06WardrobeAnimationWordAllowed(0x1289c8, 1))
        assertFalse(v06WardrobeAnimationWordAllowed(0x1289c8, 0))
        assertFalse(v06WardrobeAnimationWordAllowed(0x9f178, 1))
        assertFalse(v06WardrobeAnimationWordAllowed(0x9f1b8, 1))
        assertFalse(v06WardrobeAnimationWordAllowed(0x128760, 72))
        assertFalse(v06WardrobeAnimationWordAllowed(0x118a08, 2))
        assertFalse(v06WardrobeAnimationWordAllowed(0x15b5e8, 0x1100))
        assertTrue(v06WardrobeAnimationWordAllowed(0x15b5e8, 0x10ff))
    }

    @Test fun privateOriginalGarmentsAndCompleteOutfitsUseOneBoundedRequestEach() {
        val release = original(); val io = Fake(release); val engine = V06ModCommands(release, io)
        val catalog = V05Resources.wardrobe(release)
        for (kind in WardrobeResourceKind.entries) {
            val entry = catalog.first { it.kind == kind }
            val before = io.writes.size
            assertEquals(B1DirectOutcome.CONSUMED, engine.applyWardrobe(entry) { true }.outcome)
            assertEquals(before + 1, io.writes.size)
            assertEquals((if (kind == WardrobeResourceKind.GARMENT) 0x128d60 else 0x1289c8) to entry.hash, io.writes.last())
        }
    }

    @Test fun privateOriginalSpoofedWardrobeRecordNeverReachesConsole() {
        val release = original(); val io = Fake(release); val engine = V06ModCommands(release, io)
        val entry = V05Resources.wardrobe(release).first()
        rejected { engine.applyWardrobe(entry.copy(recordSha256 = "0".repeat(64))) { true } }
        assertEquals(0, io.reads); assertTrue(io.writes.isEmpty())
    }

    @Test fun privateOriginalOtherWardrobeTargetsAndPendingOperationsNeverWrite() {
        val release = original(); val entry = V05Resources.wardrobe(release).first()
        for (field in listOf(0x1289f4, 0x14a0e0, 0x1289c8, 0x1289cc, 0x1289d0,
            0x128d60, 0x128d64, 0x128d68, 0x128d28, 0x128918, 0x1288e8, 0x128978)) {
            val io = Fake(release); io.fields[field] = 1
            rejected { V06ModCommands(release, io).applyWardrobe(entry) { true } }
            assertTrue(io.writes.isEmpty())
        }
    }

    @Test fun privateOriginalDictionaryLeaseClipPlaybackAndCleanupReuseOriginalStateMachine() {
        val release = original(); val io = Fake(release); val engine = V06ModCommands(release, io)
        val dictionary = UniversalCatalog.read(release, "animations").first()
        val clips = engine.loadV06Dictionary(dictionary.id) { true }
        assertEquals(listOf("First clip", "Second clip"), clips.clips.map { it.label })
        assertEquals(0, io.fields[V06WardrobeAnimationLayout.PAGE])
        assertEquals(listOf(71, 0), io.writes.filter { it.first == V06WardrobeAnimationLayout.PAGE }.map { it.second })
        val before = io.writes.size
        assertEquals(B1DirectOutcome.CONSUMED, engine.playV06Clip(clips, clips.clips[1]) { true }.outcome)
        assertEquals(before + 1, io.writes.size)
        assertEquals(V06WardrobeAnimationLayout.COMMAND to 0x1001, io.writes.last())
        io.fields[V06WardrobeAnimationLayout.HASHES + 4] = 0x34567890
        rejected { engine.playV06Clip(clips, clips.clips[1]) { true } }
        assertEquals(before + 1, io.writes.size)
    }

    @Test fun privateOriginalAuthorizationWithdrawalOnlyCleansOwnedSelectors() {
        val release = original(); val io = Fake(release); val engine = V06ModCommands(release, io)
        val dictionary = UniversalCatalog.read(release, "animations").first()
        var allowed = true
        io.dictionaryCompletes = false
        io.writeHook = { field, value -> if (field == V06WardrobeAnimationLayout.PAGE && value == 71) allowed = false }
        rejected { engine.loadV06Dictionary(dictionary.id) { allowed } }
        assertEquals(0, io.fields[V06WardrobeAnimationLayout.PAGE])
        assertEquals(0, io.fields[V06WardrobeAnimationLayout.STATE])
        assertEquals(1, io.writes.count { it == V06WardrobeAnimationLayout.PAGE to 71 })
        assertEquals(1, io.writes.count { it == V06WardrobeAnimationLayout.PAGE to 0 })
        assertTrue(io.writes.none { it.first == V06WardrobeAnimationLayout.COMMAND })
    }

    @Test fun privateOriginalLostAcknowledgementDoesNotRetryWardrobeWrite() {
        val release = original(); val io = Fake(release); io.consume = false
        val entry = V05Resources.wardrobe(release).first()
        assertEquals(B1DirectOutcome.UNCONFIRMED, V06ModCommands(release, io).applyWardrobe(entry) { true }.outcome)
        assertEquals(1, io.writes.size)
    }
}
