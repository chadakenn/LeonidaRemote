package dev.leonidaremote

import dev.leonidaremote.loader.DebugCommands
import dev.leonidaremote.research.AdapterRequest
import dev.leonidaremote.research.CodeWindow
import dev.leonidaremote.research.CommandError
import dev.leonidaremote.research.ForegroundIdentity
import dev.leonidaremote.research.GodObservation
import dev.leonidaremote.research.HookSample
import dev.leonidaremote.research.LeonidaBuild
import dev.leonidaremote.research.MenuDiagnostics
import dev.leonidaremote.research.ScriptedPipe
import dev.leonidaremote.research.SimulatorAdapter
import dev.leonidaremote.research.StateSync
import dev.leonidaremote.research.classifyReadiness
import dev.leonidaremote.research.parseCharacterPreview
import dev.leonidaremote.research.parseLoaderLog
import dev.leonidaremote.research.parseSelectionPreview
import dev.leonidaremote.research.parseStaticCatalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest
import java.util.concurrent.Executors

class CommandContractTest {
    private val adapter = SimulatorAdapter()

    private fun req(id: String, value: Any? = AdapterRequest.ABSENT, requestId: String = "r1", extra: Boolean = false) =
        AdapterRequest(id, adapter.session, requestId, value, extra)

    @Test fun toggleKeepsPlayerAndVehicleSeparate() {
        adapter.execute(req("player.god", true))
        assertEquals(true, adapter.status().state["player.god"])
        assertEquals(false, adapter.status().state["vehicle.god"])
    }

    @Test fun booleanIsStrict() {
        for (value in listOf(1, "true", null)) {
            try {
                adapter.execute(req("player.god", value))
                throw AssertionError(value.toString())
            } catch (_: CommandError) {
            }
        }
    }

    @Test fun integerBoundsAndStep() {
        for (value in listOf(0, 11, true, 1.0)) {
            try {
                adapter.execute(req("player.jump_height", value))
                throw AssertionError(value.toString())
            } catch (_: CommandError) {
            }
        }
        try {
            adapter.execute(req("teleport.forward_distance", 6))
            throw AssertionError("step")
        } catch (_: CommandError) {
        }
        adapter.execute(req("teleport.forward_distance", 500, requestId = "dist"))
        assertEquals(500, adapter.status().state["teleport.forward_distance"])
    }

    @Test fun presetAndActionShape() {
        try {
            adapter.execute(req("world.weather", "fake"))
            throw AssertionError("preset")
        } catch (_: CommandError) {
        }
        adapter.execute(req("world.weather", "Sunny", requestId = "wx"))
        try {
            adapter.execute(req("vehicle.repair", true))
            throw AssertionError("action value")
        } catch (_: CommandError) {
        }
    }

    @Test fun duplicateConflictSessionAndUnknown() {
        val action = req("vehicle.repair")
        adapter.execute(action)
        assertTrue(adapter.execute(action).duplicate)
        assertEquals(1, adapter.revision)
        adapter.execute(req("player.god", true, requestId = "god"))
        try {
            adapter.execute(req("player.god", false, requestId = "god"))
            throw AssertionError("conflict")
        } catch (_: CommandError) {
        }
        try {
            adapter.execute(action.copy(session = "old", requestId = "other"))
            throw AssertionError("stale")
        } catch (_: CommandError) {
        }
        try {
            adapter.execute(req("unknown"))
            throw AssertionError("unknown")
        } catch (_: CommandError) {
        }
        try {
            adapter.execute(req("vehicle.repair", requestId = "extra", extra = true))
            throw AssertionError("extra")
        } catch (_: CommandError) {
        }
    }

    @Test fun rejectionDoesNotClaimTheConsole() {
        val before = adapter.revision
        try {
            adapter.execute(req("world.minute", 60))
            throw AssertionError("minute")
        } catch (_: CommandError) {
        }
        assertEquals(before, adapter.revision)
        val result = adapter.execute(req("vehicle.repair", requestId = "repair"))
        assertFalse(result.appliedToConsole)
        assertEquals("simulated", result.outcome)
        assertFalse(adapter.status().adapterReady)
        assertTrue(adapter.status().capabilities.values.all { it.simulated && !it.liveEnabled })
        assertFalse(adapter.status().ps5Connected)
    }

    @Test fun concurrentRetryCountsOnce() {
        val request = req("vehicle.repair", requestId = "same")
        val pool = Executors.newFixedThreadPool(8)
        val results = (1..20).map { pool.submit<Boolean> { adapter.execute(request).duplicate } }.map { it.get() }
        pool.shutdown()
        assertEquals(1, results.count { !it })
    }
}

class StateSyncTest {
    private val sync = StateSync()
    private val generation = sync.connect()

    private fun sample(requested: Int = 0, tracked: Int = 0, override: Int = 0, mode: String = "read-only") =
        GodObservation(mode, requested, tracked, override)

    @Test fun freshConnectionIsWaiting() {
        assertEquals("awaiting_sample", sync.view(10.0).status)
    }

    @Test fun observedEdgesAreNotGameEffects() {
        for ((seq, value) in listOf(0 to 0, 1 to 1, 2 to 0)) {
            assertTrue(sync.ingest(generation, seq, sample(value, value), 10.0))
            assertEquals(if (value == 1) "observed_on" else "observed_off", sync.view(10.0).status)
        }
        val view = sync.view(10.0)
        assertNull(view.observedGameEffect)
        assertFalse(view.liveEnabled)
        assertFalse(view.adapterReady)
    }

    @Test fun transitionOverrideStaleAndInvalid() {
        assertTrue(sync.ingest(generation, 1, sample(1, 0), 10.0))
        assertEquals("transition", sync.view(10.0).status)
        assertTrue(sync.ingest(generation, 2, sample(0, 0, 1), 10.0))
        assertEquals("override_observed", sync.view(10.0).status)
        assertTrue(sync.ingest(generation, 3, sample(1, 1), 10.0))
        val stale = sync.view(13.0)
        assertEquals("stale", stale.status)
        assertNull(stale.tracked)
        assertTrue(sync.ingest(generation, 4, sample(9, 0), 10.5))
        assertEquals("invalid_sample", sync.view(10.5).status)
    }

    @Test fun simulatorModeIsNotAnObservation() {
        assertTrue(sync.ingest(generation, 1, sample(1, 1, mode = "simulator"), 10.0))
        assertEquals("invalid_sample", sync.view(10.0).status)
        assertNull(sync.view(10.0).tracked)
    }

    @Test fun disconnectReconnectAndOrder() {
        assertTrue(sync.ingest(generation, 1, sample(1, 1), 10.0))
        assertTrue(sync.disconnect(generation))
        assertEquals("disconnected", sync.view(10.0).status)
        assertFalse(sync.ingest(generation, 2, sample(), 10.0))
        val again = StateSync()
        val first = again.connect()
        assertTrue(again.ingest(first, 1, sample(1, 1), 10.0))
        again.connect()
        assertFalse(again.ingest(first, 2, sample(1, 1), 10.0))
        assertFalse(again.disconnect(first))
        assertEquals("awaiting_sample", again.view(10.0).status)
        val ordered = StateSync().also { it.connect() }
        val gen = ordered.generation
        assertTrue(ordered.ingest(gen, 2, sample(1, 1), 10.0))
        assertFalse(ordered.ingest(gen, 1, sample(), 10.0))
        assertEquals("observed_on", ordered.view(10.0).status)
    }

    @Test fun clockRegressionDoesNotReplaceTheSample() {
        assertTrue(sync.ingest(generation, 1, sample(), 10.0))
        assertFalse(sync.ingest(generation, 2, sample(1, 1), 9.0))
        assertEquals("stale", sync.view(9.0).status)
    }

    @Test fun invalidFreshnessRejected() {
        for (ttl in listOf(0.0, -1.0, Double.NaN, Double.POSITIVE_INFINITY)) {
            try {
                StateSync(ttl)
                throw AssertionError(ttl.toString())
            } catch (_: IllegalArgumentException) {
            }
        }
    }
}

class CatalogMetadataTest {
    @Test fun pinnedProfileStaysLiveDisabled() {
        val root = listOf(File("../../profiles"), File("../profiles"), File("profiles")).first { it.isDirectory }
        val catalog = parseStaticCatalog(File(root, "leonida-v0.3-beta.json").readText())
        assertEquals("static-candidates-only", catalog.status)
        assertEquals("3739f6677fd591615389b91982ee83f8bdeed63f098465f0f405dda51fb9004c", catalog.loaderSha256)
        assertEquals(76, catalog.features.size)
        assertTrue(catalog.features.all { !it.liveEnabled })
        assertTrue(catalog.features.map { it.id }.containsAll(listOf("player.god", "vehicle.god", "world.teleport_waypoint")))
        val selections = parseSelectionPreview(File(root, "selection-preview.json").readText())
        assertFalse(selections.liveEnabled)
        assertEquals(24, selections.vehicleClasses.size)
        assertEquals(14, selections.weatherPresets.size)
        assertEquals(CommandSpecsWeather(), selections.weatherPresets)
        assertTrue(selections.vehicleClasses.sumOf { it.runtimeNamesPending } > 0)
        val characters = parseCharacterPreview(File(root, "character-preview.json").readText())
        assertFalse(characters.liveEnabled)
        assertFalse(characters.fullAnimationRecordsDecoded)
        assertTrue(characters.wardrobeGroups.contains("Body (do not offer)"))
        assertEquals(1664, characters.modelCount)
    }

    private fun CommandSpecsWeather() = dev.leonidaremote.research.CommandSpecs.weather
}

class MenuDiagnosticTest {
    @Test fun logParserRejectsABadImage() {
        val log = "pid 123, title TEST00001, build 01.002.001 ok\nIMAGE 0x100000 B 0x200000 T 0x300000 ext 0x400000\n"
        val session = parseLoaderLog(log)
        assertEquals(123, session.pid)
        assertEquals("TEST00001", session.title)
        try {
            parseLoaderLog(log + "IMAGE 0x200000 B 0x1 T 0x1 ext 0x1\n")
            throw AssertionError("duplicate")
        } catch (_: IllegalArgumentException) {
        }
        try {
            parseLoaderLog(log.replace("0x100000", "0x100001"))
            throw AssertionError("align")
        } catch (_: IllegalArgumentException) {
        }
    }

    @Test fun locateMatchesOnlyThePinnedGameAndRefusesWrites() {
        val code = "fake menu fingerprint".toByteArray()
        val window = CodeWindow(0x1000, code.size, sha(code))
        val pipe = ScriptedPipe(version() + foreground() + mapping() + statusAnd(code) + foreground())
        val report = MenuDiagnostics(pipe, listOf(window)).locate()
        assertEquals("menu_identified", report.status)
        assertTrue(report.menuFingerprintMatch)
        assertFalse(report.adapterReady)
        assertFalse(report.liveEnabled)
        assertEquals(5, pipe.sent.size)
        assertTrue(pipe.sent.none { opcode(it) == LeonidaBuild.refusedWrites[0] || opcode(it) == LeonidaBuild.refusedWrites[1] })
        val closed = ScriptedPipe(ByteArray(0))
        val diagnostics = MenuDiagnostics(closed, listOf(window))
        for (op in LeonidaBuild.refusedWrites + 0) {
            try {
                diagnostics.request(op)
                throw AssertionError(op.toString())
            } catch (_: IllegalArgumentException) {
            }
        }
        assertTrue(closed.sent.isEmpty())
    }

    @Test fun newerMenuIdentifiesButDoesNotEnableOldReadinessFields() {
        val oldCode = byteArrayOf(1, 2, 3, 4)
        val newCode = byteArrayOf(5, 6, 7, 8)
        val old = listOf(CodeWindow(0x1000, oldCode.size, sha(oldCode)))
        val newer = listOf(CodeWindow(0x1000, newCode.size, sha(newCode)))
        val response = version() + foreground() + mapping() + statusAnd(newCode)
        val locatePipe = ScriptedPipe(response + foreground())
        val report = MenuDiagnostics(locatePipe, old, newer).locate()
        assertEquals("menu_identified", report.status)
        assertEquals("v0.4b", report.menuVersion)
        assertFalse(report.adapterReady)
        assertFalse(report.liveEnabled)
        assertEquals(5, locatePipe.sent.size)

        val readinessPipe = ScriptedPipe(response)
        try {
            MenuDiagnostics(readinessPipe, old, newer).readinessSample()
            throw AssertionError("Newer menu must not use old hook counters")
        } catch (e: dev.leonidaremote.research.DiagnosticException) {
            assertTrue(e.message!!.contains("Menu identity not verified"))
        }
        assertEquals(4, readinessPipe.sent.size)
    }

    @Test fun b1IdentityNeverUsesOlderReadinessFields() {
        val a = byteArrayOf(1, 2, 3, 4)
        val b = byteArrayOf(5, 6, 7, 8)
        val c = byteArrayOf(9, 10, 11, 12)
        val old = listOf(CodeWindow(0x1000, a.size, sha(a)))
        val newer = listOf(CodeWindow(0x1000, b.size, sha(b)))
        val b1 = listOf(CodeWindow(0x1000, c.size, sha(c)))
        val response = version() + foreground() + mapping() + statusAnd(c)
        val pipe = ScriptedPipe(response + foreground())
        val report = MenuDiagnostics(pipe, old, newer, b1).locate()
        assertEquals("v0.4b1", report.menuVersion)
        assertFalse(report.adapterReady)
        assertFalse(report.liveEnabled)
        val readiness = ScriptedPipe(response)
        assertTrue(runCatching { MenuDiagnostics(readiness, old, newer, b1).readinessSample() }.isFailure)
        assertEquals(4, readiness.sent.size)
        assertEquals("v0.4b1", LeonidaBuild.newerLoaderVersion(LeonidaBuild.V04B1_LOADER_SHA256))
    }

    @Test fun v05RuntimeIdentityDoesNotEnableLegacyCommandsOrReadinessFields() {
        val oldBytes=byteArrayOf(1,2,3,4)
        val newBytes=byteArrayOf(5,6,7,8)
        val old=listOf(CodeWindow(0x1000,4,sha(oldBytes)))
        val current=listOf(CodeWindow(0x1000,4,sha(newBytes)))
        val response=version()+foreground()+mapping()+statusAnd(newBytes)
        val pipe=ScriptedPipe(response+foreground())
        val report=MenuDiagnostics(pipe,old,emptyList(),emptyList(),current).locate()
        assertEquals("v0.5b",report.menuVersion)
        assertFalse(report.adapterReady);assertFalse(report.liveEnabled)
        assertTrue(runCatching {MenuDiagnostics(ScriptedPipe(response),old,emptyList(),emptyList(),current).readinessSample()}.isFailure)
    }

    @Test fun v06RuntimeIdentityNeverEnablesLegacyCommandsOrReadiness() {
        val old=listOf(CodeWindow(0x1000,4,sha(byteArrayOf(1,2,3,4))))
        val bytes=byteArrayOf(5,6,7,8)
        val current=listOf(CodeWindow(0x1000,4,sha(bytes)))
        val response=version()+foreground()+mapping()+statusAnd(bytes)
        val pipe=ScriptedPipe(response+foreground())
        val report=MenuDiagnostics(pipe,old,emptyList(),emptyList(),emptyList(),current).locate()
        assertEquals("v0.6",report.menuVersion)
        assertFalse(report.adapterReady); assertFalse(report.liveEnabled)
        assertTrue(runCatching { MenuDiagnostics(ScriptedPipe(response),old,emptyList(),emptyList(),emptyList(),current).readinessSample() }.isFailure)
        assertEquals("v0.6",LeonidaBuild.newerLoaderVersion(LeonidaBuild.V06_LOADER_SHA256))
    }

    @Test fun wrongTitleDoesNotReadMemory() {
        val pipe = ScriptedPipe(version() + foreground(title = "OTHER"))
        val report = MenuDiagnostics(pipe).locate()
        assertEquals("unsupported_game", report.status)
        assertEquals(2, pipe.sent.size)
        assertFalse(report.menuFingerprintMatch)
    }

    @Test fun fingerprintMismatchIsNotIdentification() {
        val code = "fake menu fingerprint".toByteArray()
        val window = CodeWindow(0x1000, code.size, sha(code))
        val pipe = ScriptedPipe(version() + foreground() + mapping() + statusAnd(ByteArray(code.size) { 1 }) + foreground())
        val report = MenuDiagnostics(pipe, listOf(window)).locate()
        assertEquals("menu_fingerprint_mismatch", report.status)
        assertFalse(report.adapterReady)
    }

    @Test fun readinessClassifierDoesNotEnableTheAdapter() {
        val healthy = (0..2).map { i ->
            HookSample(ForegroundIdentity(42, LeonidaBuild.TITLE, LeonidaBuild.APP_VERSION), 100L + i * 30, 99L + i * 30, 80L + i * 30, 0, 1)
        }
        val ok = classifyReadiness(healthy)
        assertEquals("hook_activity_observed", ok.status)
        assertFalse(ok.adapterReady)
        assertFalse(ok.liveEnabled)
        assertEquals("insufficient_samples", classifyReadiness(healthy.take(2)).status)
        assertEquals("guard_active", classifyReadiness(healthy.mapIndexed { i, s -> if (i == 1) s.copy(guard = 1) else s }).status)
        assertEquals("hook_not_healthy", classifyReadiness(healthy.mapIndexed { i, s -> if (i == 1) s.copy(hookOk = 0) else s }).status)
        assertEquals(
            "script_lag_or_inconsistent_sample",
            classifyReadiness(healthy.mapIndexed { i, s -> if (i == 1) s.copy(scriptFrame = s.frame - 60) else s }).status,
        )
        assertEquals("activity_not_confirmed", classifyReadiness(listOf(healthy[0], healthy[0], healthy[2])).status)
        assertEquals(
            "session_changed",
            classifyReadiness(healthy.mapIndexed { i, s -> if (i == 1) s.copy(identity = s.identity.copy(pid = 43)) else s }).status,
        )
    }

    @Test fun readinessUsesTwoFreshMapsAndRechecksFingerprint() {
        val code = "synthetic readiness fingerprint".toByteArray()
        val window = CodeWindow(0x1000, code.size, sha(code))
        val fullMap = mapping(endOffset = 0x100000uL)
        val values = listOf(150663, 150663, 88891, 1, 0)
            .fold(ByteArray(0)) { acc, value -> acc + statusAnd(le(4) { putInt(value) }) }
        val prefix = version() + foreground() + fullMap + statusAnd(code) + foreground()
        val tail = foreground() + fullMap + statusAnd(code) + foreground()
        val pipe = ScriptedPipe(prefix + values + tail)
        val sample = MenuDiagnostics(pipe, listOf(window)).readinessSample()
        assertEquals(150663L, sample.frame)
        assertEquals(150663L, sample.scriptFrame)
        assertEquals(88891L, sample.scriptCalls)
        assertEquals(1L, sample.hookOk)
        assertEquals(0L, sample.guard)
        assertEquals(2, pipe.sent.count { opcode(it) == LeonidaBuild.MAPS })
        assertEquals(7, pipe.sent.count { opcode(it) == LeonidaBuild.MEM_READ })
        assertTrue(pipe.sent.none { opcode(it) in LeonidaBuild.refusedWrites })
        val changed = ScriptedPipe(prefix + values + foreground() + fullMap + statusAnd(ByteArray(code.size)))
        try {
            MenuDiagnostics(changed, listOf(window)).readinessSample()
            throw AssertionError("Changed fingerprint accepted")
        } catch (e: dev.leonidaremote.research.DiagnosticException) {
            assertTrue(e.message!!.contains("identity changed"))
        }
    }

    @Test fun snapshotStopsBeforeGodFieldsWhenTheSignatureFails() {
        val code = "test-only synthetic code bytes".toByteArray()
        val window = CodeWindow(0x1000, code.size, sha(code))
        val bad = ScriptedPipe(foreground(pid = 123, title = "TEST00001") + statusAnd(ByteArray(code.size)))
        try {
            MenuDiagnostics(bad, listOf(window)).snapshot(123, "TEST00001", 0x100000uL)
            throw AssertionError("mismatch")
        } catch (e: Exception) {
            assertTrue(e.message!!.contains("no state read"))
        }
        assertEquals(2, bad.sent.size)
    }
}

private fun sha(bytes: ByteArray) =
    MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

private fun le(size: Int, block: ByteBuffer.() -> Unit): ByteArray =
    ByteBuffer.allocate(size).order(ByteOrder.LITTLE_ENDIAN).apply(block).array()

private fun version() = le(4) { putInt(3) } + "1.3".toByteArray(Charsets.US_ASCII)

private fun foreground(pid: Int = 42, title: String = LeonidaBuild.TITLE, version: String = LeonidaBuild.APP_VERSION): ByteArray {
    val body = ByteArray(140)
    ByteBuffer.wrap(body).order(ByteOrder.LITTLE_ENDIAN).putInt(pid)
    title.toByteArray(Charsets.US_ASCII).copyInto(body, 4)
    version.toByteArray(Charsets.US_ASCII).copyInto(body, 124)
    return le(4) { putInt(DebugCommands.WIRE_SUCCESS) } + body
}

private fun mapping(prot: Int = 5, endOffset: ULong = 0x10000uL): ByteArray {
    val record = ByteArray(58)
    val buf = ByteBuffer.wrap(record).order(ByteOrder.LITTLE_ENDIAN)
    buf.position(32)
    buf.putLong(LeonidaBuild.imageBase.toLong())
    buf.putLong((LeonidaBuild.imageBase + endOffset).toLong())
    buf.putLong(0)
    buf.putShort(prot.toShort())
    return le(4) { putInt(DebugCommands.WIRE_SUCCESS) } + le(4) { putInt(1) } + record
}

private fun statusAnd(payload: ByteArray) = le(4) { putInt(DebugCommands.WIRE_SUCCESS) } + payload

private fun opcode(packet: ByteArray) = ByteBuffer.wrap(packet).order(ByteOrder.LITTLE_ENDIAN).getInt(4)
