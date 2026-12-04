package dev.leonidaremote

import dev.leonidaremote.loader.*
import dev.leonidaremote.research.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

class LeonidaStorageConflictTest {
    private fun original(): ReleaseZip {
        val folder = System.getenv("LEONIDA_RESOURCES")
        assumeTrue("Private original required", !folder.isNullOrBlank())
        return File(folder, "LeonidaMenu_v0.5b.zip").inputStream().use { ReleaseZip.read(it) }
    }
    private fun entry(slot: String, filename: String) = ManagedPayload(slot, null, null, filename, null, null, null, null)
    private val older = entry("b1", "LeonidaLoader_v0.4b1.elf")
    private val newer = entry("v05", "LeonidaLoader_v0.5b.elf")
    private inner class Manager : ManagerApi {
        var inventory = PayloadInventory(null, listOf(older))
        var checks = 0
        val modes = mutableListOf<UploadMode>()
        var conflict = UploadCheck(true, true, older.slot, older.filename, null)
        var omitOlder = false
        var wrongName = false
        var interrupt = false
        override suspend fun info(baseUrl: String) = error("unused")
        override suspend fun versionText(baseUrl: String) = error("unused")
        override suspend fun list(baseUrl: String) = ManagerCall.Ok(inventory, 200)
        override suspend fun check(baseUrl: String, filename: String): ManagerCall<UploadCheck> {
            checks++; return ManagerCall.Ok(conflict, 200)
        }
        override suspend fun upload(baseUrl: String, filename: String, mode: UploadMode, source: ByteSource,
            onProgress: (Long, Long) -> Unit): ManagerCall<String> {
            assertEquals(newer.filename, filename)
            modes += mode
            assertTrue(source.size > 0)
            val stored = if (wrongName) newer.copy(filename="wrong.elf") else newer
            inventory = PayloadInventory(null, (if (omitOlder) emptyList() else listOf(older)) + stored)
            onProgress(source.size, source.size)
            if (interrupt) return ManagerCall.Transport("Connection interrupted after bytes were sent")
            return ManagerCall.Ok("stored", 200)
        }
        override suspend fun launchV1(baseUrl: String, slot: String) = error("Installer must not launch")
        override suspend fun launchUi(baseUrl: String, identity: String) = error("Installer must not launch")
    }
    private fun coordinator(api: Manager) = LoaderCoordinator(api, object : DirectSender {
        override suspend fun send(host: String, port: Int, source: ByteSource, onProgress: (Long, Long) -> Unit): DirectSendResult =
            error("Installer must not send or launch")
    }, { LaunchGate() }, { false })

    @Test fun privateB1InstalledV05UsesKeepBothThroughRealCoordinatorForZipAndSetup() = runBlocking {
        val zip = original()
        val setup = ReleaseZip.fromLoader(zip.loader.inputStream())
        for (pkg in listOf(zip, setup)) {
            val api = Manager(); val coordinator = coordinator(api)
            val checklist = evaluateChecklist(SetupObservation(true, "0.6.5", 1, true, api.inventory, false, null, emptyList()))
            val plan = buildInstallPlan(checklist, false, true, true)
            val step = plan.steps.single { it.id == ComponentId.LEONIDA_LOADER }
            assertEquals(PlanAction.IMPORT, step.action)
            assertTrue(step.detail.contains("Keep both"))
            // Reproduce the physical failure: the manager groups different release names together.
            val blocked = coordinator.upload("10.0.0.8", 8084, pkg.filename, ByteSource.of(pkg.loader),
                UploadMode.NEW, setOf("b1")) { _, _ -> }
            assertTrue(blocked.first is LoaderOutcome.NeedsReplace)
            assertTrue(api.modes.isEmpty())
            val result = ReleaseInstallation.install(pkg, "b1", {
                (coordinator.listStored("10.0.0.8", 8084) as LoaderCoordinator.Listed).inventory
            }) { name, bytes, slots, replacement ->
                coordinator.uploadLeonida("10.0.0.8", 8084, name, bytes, slots, replacement) { _, _ -> }
            }
            assertEquals(listOf(UploadMode.KEEP_BOTH), api.modes)
            assertEquals(1, api.checks) // No repeated NEW check after the known component collision.
            assertEquals(listOf(older, newer), result.inventory.items)
            assertEquals(newer, result.selected)
            assertEquals(newer, ReleaseInstallation.select(pkg.profile, result.inventory.items, "b1"))
        }
    }
    @Test fun privateReplacementRequiresConfirmationAndCannotTargetOlderRelease() = runBlocking {
        val pkg = original(); val api = Manager(); val coordinator = coordinator(api)
        var lists = 0
        suspend fun install(confirmed: Boolean) = ReleaseInstallation.install(pkg, null, { lists++; api.inventory },
            mode=UploadMode.REPLACE, replaceConfirmed=confirmed) { name, bytes, slots, replacement ->
            coordinator.uploadLeonida("10.0.0.8", 8084, name, bytes, slots, replacement) { _, _ -> }
        }
        assertTrue(runCatching { install(false) }.isFailure)
        assertEquals(0, lists); assertTrue(api.modes.isEmpty())
        assertTrue(runCatching { install(true) }.isFailure) // Only b1 exists; cannot replace it with v0.5b.
        assertTrue(api.modes.isEmpty())
        api.inventory = api.inventory.copy(items=listOf(older, newer))
        assertTrue(runCatching { install(true) }.isFailure) // Fresh manager check points at b1; refuse.
        assertTrue(api.modes.isEmpty())
        api.conflict = UploadCheck(true, true, newer.slot, newer.filename, null)
        val result = install(true)
        assertEquals(listOf(UploadMode.REPLACE), api.modes)
        assertEquals(listOf(older, newer), result.inventory.items)
        assertEquals(newer, result.selected)
    }
    @Test fun privateUnconfirmedStorageOrLostOlderEntryCannotSelectOrRetry() = runBlocking {
        val pkg = original()
        for (wrong in listOf(true, false)) {
            val api = Manager().also { it.wrongName = wrong; it.omitOlder = !wrong }
            val coordinator = coordinator(api)
            val result = runCatching { ReleaseInstallation.install(pkg, null, { api.inventory }) { name, bytes, slots, target ->
                coordinator.uploadLeonida("10.0.0.8", 8084, name, bytes, slots, target) { _, _ -> }
            } }
            assertTrue(result.isFailure)
            assertEquals(listOf(UploadMode.KEEP_BOTH), api.modes)
        }
    }
    @Test fun privateInterruptedAcknowledgementDoesNotRetryAndRestartCanRecognizeStoredOriginal() = runBlocking {
        val pkg = original(); val api = Manager().also { it.interrupt = true }; val first = coordinator(api)
        val result = runCatching { ReleaseInstallation.install(pkg, null, { api.inventory }) { name, bytes, slots, target ->
            first.uploadLeonida("10.0.0.8", 8084, name, bytes, slots, target) { _, _ -> }
        } }
        assertTrue(result.isFailure)
        assertEquals(listOf(UploadMode.KEEP_BOTH), api.modes)
        // A new session may inspect what was stored, but cannot silently resend the interrupted request.
        val restart = coordinator(api)
        val kept = ReleaseInstallation.install(pkg, null, {
            (restart.listStored("10.0.0.8", 8084) as LoaderCoordinator.Listed).inventory
        }) { _, _, _, _ -> error("Stored original must not be uploaded again") }
        assertFalse(kept.uploaded); assertEquals(newer, kept.selected)
        assertEquals(listOf(UploadMode.KEEP_BOTH), api.modes)
    }

    @Test fun invalidLoaderCannotReachManagerEvenWithKeepBothOrReplacement() = runBlocking {
        val api = Manager(); val coordinator = coordinator(api)
        for (target in listOf(null, newer)) {
            val result = coordinator.uploadLeonida("10.0.0.8", 8084, newer.filename, ByteSource.of(byteArrayOf(1,2)),
                setOf("v05"), target) { _, _ -> }
            assertTrue(result.first is LoaderOutcome.NotSent)
        }
        assertEquals(0, api.checks); assertTrue(api.modes.isEmpty())
    }
}
