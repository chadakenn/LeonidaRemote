package dev.leonidaremote.research

import dev.leonidaremote.compatibility.*
import dev.leonidaremote.loader.DebugCommands
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

class V05SettingsTest {
    private val profile get() = CompatibilityProfiles.builtIn.single { it.release == "v0.5b" }
    private val identity = ForegroundIdentity(42, LeonidaBuild.TITLE, LeonidaBuild.APP_VERSION)
    private fun rejected(block: () -> Unit) = assertTrue("Expected rejection", runCatching(block).isFailure)
    private fun word(value: Int) = ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(value).array()
    private fun original(): ByteArray {
        val folder = System.getenv("LEONIDA_RESOURCES")
        assumeTrue("Private original needed for runtime fixture", !folder.isNullOrBlank())
        val release = File(folder, "LeonidaMenu_v0.5b.zip").inputStream().use { UniversalReleaseImporter.read(it) }
        return java.io.ByteArrayOutputStream().also { release.copyLoaderTo(it) }.toByteArray()
    }
    private inner class Fake(val loader: ByteArray = ByteArray(0)) : V05SettingsIO {
        var live = identity
        var tick = 0
        var active = true
        var writable = true
        var badCode = false
        var badDescriptor = false
        var ignoreWrite = false
        var reads = 0
        var writes = 0
        var writeHook: (() -> Unit)? = null
        val values = V05Setting.entries.associateWith { 0 }.toMutableMap()
        val guards = V05Settings.guards.associateWith { 0 }.toMutableMap()
        override fun version() {}
        override fun foreground() = live
        override fun maps(pid: Int) = listOf(MapRange(LeonidaBuild.imageBase, LeonidaBuild.imageBase + 0x100000uL, if (writable) 7 else 5))
        override fun pause() {}
        override fun read(identity: ForegroundIdentity, ranges: List<MapRange>, offset: Int, size: Int, protection: Int): ByteArray {
            reads++
            if (offset == V05Settings.TICK) return word(if (active) ++tick else tick)
            guards[offset]?.let { return word(it) }
            V05Setting.entries.firstOrNull { it.offset == offset }?.let { return word(values.getValue(it)) }
            V05Setting.entries.firstOrNull { it.row == offset }?.let { setting ->
                val raw = loader.copyOfRange(0x8ebe0 + 0x1000 + offset, 0x8ebe0 + 0x1000 + offset + size)
                val b = ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN)
                b.putLong(8, (LeonidaBuild.imageBase + b.getLong(8).toULong()).toLong())
                b.putLong(16, (LeonidaBuild.imageBase + b.getLong(16).toULong()).toLong())
                if (badDescriptor) raw[0] = 3
                assertTrue(setting.descriptorMatches(raw) || badDescriptor)
                return raw
            }
            if (loader.isEmpty() || badCode) return ByteArray(size)
            return loader.copyOfRange(0x8ebe0 + 0x1000 + offset, 0x8ebe0 + 0x1000 + offset + size)
        }
        override fun write(identity: ForegroundIdentity, setting: V05Setting, value: Int, allowed: () -> Boolean) {
            check(allowed()); writes++; if (!ignoreWrite) values[setting] = value; writeHook?.invoke()
        }
    }
    private fun engine(io: Fake) = V05Settings(profile, profile.loaderSha256, io)

    @Test fun exactReleaseAndCompiledFeatureAllowlistRequiredBeforeNetwork() {
        val io = Fake()
        val setting = V05Setting.NO_RAGDOLL
        rejected { V05Settings(profile, "0".repeat(64), io).read(listOf(setting)) { true } }
        rejected { V05Settings(profile.copy(commandAdapter = "none"), profile.loaderSha256, io).read(listOf(setting)) { true } }
        rejected { engine(io).read(listOf(setting)) { false } }
        rejected { engine(io).read(emptyList()) { true } }
        rejected { engine(io).read(listOf(setting, setting)) { true } }
        assertEquals(0, io.reads); assertEquals(0, io.writes)
        rejected { profile.copy(loaderSha256 = "a".repeat(64)).validate() }
        val forged = profile.copy(capabilities = profile.capabilities + Capability("command.unreviewed", "verified"))
        rejected { CapabilityRegistry(forged).requireCommand("command.unreviewed", profile.loaderSha256) }
        assertEquals(CompatibilityProfile.V05_COMMANDS, V05Setting.entries.map { it.feature }.toSet())
        V05Setting.entries.forEach { CapabilityRegistry(profile).requireCommand(it.feature, profile.loaderSha256) }
    }
    @Test fun mismatchedRuntimeAndWrongGameNeverWrite() {
        val io = Fake()
        rejected { engine(io).read(listOf(V05Setting.NO_RAGDOLL)) { true } }
        io.live = identity.copy(appVersion = "unknown")
        rejected { engine(io).read(listOf(V05Setting.NO_RAGDOLL)) { true } }
        assertEquals(0, io.writes)
    }
    @Test fun booleanWireFormatAndWithdrawalAreBounded() {
        val setting = V05Setting.INFINITE_FUEL
        val ok = word(DebugCommands.WIRE_SUCCESS)
        val pipe = ScriptedPipe(ok + ok)
        sendV05Setting(pipe, identity, setting, 1) { true }
        assertEquals(2, pipe.sent.size)
        val request = ByteBuffer.wrap(pipe.sent[0]).order(ByteOrder.LITTLE_ENDIAN)
        assertEquals(DebugCommands.MAGIC, request.int); assertEquals(0xBDAA0003.toInt(), request.int)
        assertEquals(16, request.int); assertEquals(42, request.int)
        assertEquals((LeonidaBuild.imageBase + setting.offset.toULong()).toLong(), request.long)
        assertEquals(4, request.int); assertArrayEquals(word(1), pipe.sent[1])
        for (invalid in listOf(-1, 2, Int.MAX_VALUE)) rejected { sendV05Setting(pipe, identity, setting, invalid) { true } }
        var calls = 0
        val cancelled = ScriptedPipe(ok)
        rejected { sendV05Setting(cancelled, identity, setting, 1) { ++calls == 1 } }
        assertEquals(1, cancelled.sent.size)
        val denied = ScriptedPipe(word(0))
        rejected { sendV05Setting(denied, identity, setting, 1) { true } }
        assertEquals(1, denied.sent.size)
    }
    @Test fun privateOriginalAllSevenSettingsRoundtripWithSingleWritesAndNoOp() {
        val io = Fake(original())
        V05Setting.entries.forEach { setting ->
            val engine = engine(io)
            val before = engine.read(listOf(setting)) { true }
            val count = io.writes
            assertEquals(1, engine.change(before, setting, 1) { true }.values[setting])
            assertEquals(count + 1, io.writes)
            val on = engine.read(listOf(setting)) { true }
            engine.change(on, setting, 1) { true }
            assertEquals(count + 1, io.writes)
            assertEquals(0, engine.change(on, setting, 0) { true }.values[setting])
        }
    }
    @Test fun privateOriginalGuardsDescriptorCodeTickAndUnexpectedValuesBlockWrites() {
        val bytes = original()
        val setting = V05Setting.NO_RAGDOLL
        for (mutate in listOf<(Fake) -> Unit>(
            { it.badCode = true }, { it.badDescriptor = true }, { it.active = false },
            { it.guards[0xa2080] = 1 }, { it.guards[0xa2084] = 1 }, { it.guards[0xa20c0] = 1 },
            { it.values[setting] = 2 }
        )) {
            val io = Fake(bytes); mutate(io)
            rejected { engine(io).read(listOf(setting)) { true } }; assertEquals(0, io.writes)
        }
    }
    @Test fun privateOriginalStaleReadReadOnlyMappingAndLostReadbackNeverRetry() {
        val io = Fake(original()); val engine = engine(io); val setting = V05Setting.NEVER_WANTED
        val before = engine.read(listOf(setting)) { true }
        io.values[setting] = 1
        rejected { engine.change(before, setting, 1) { true } }; assertEquals(0, io.writes)
        io.values[setting] = 0; io.writable = false
        rejected { engine.change(before, setting, 1) { true } }; assertEquals(0, io.writes)
        io.writable = true; io.ignoreWrite = true
        rejected { engine.change(before, setting, 1) { true } }; assertEquals(1, io.writes)
        io.ignoreWrite = false; io.writeHook = { io.live = identity.copy(pid = 43) }
        rejected { engine.change(before, setting, 1) { true } }; assertEquals(2, io.writes)
    }
}
