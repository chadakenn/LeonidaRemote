package dev.leonidaremote

import dev.leonidaremote.bridge.BridgeStatus
import dev.leonidaremote.bridge.Catalog
import dev.leonidaremote.bridge.CommandEnvelope
import dev.leonidaremote.bridge.HttpBridgeApi
import dev.leonidaremote.bridge.ProtocolCodec
import dev.leonidaremote.bridge.ProtocolFeatures
import dev.leonidaremote.bridge.SimulatorEngine
import dev.leonidaremote.bridge.bridgeMessage
import dev.leonidaremote.bridge.newBridgeClient
import dev.leonidaremote.loader.ByteSource
import dev.leonidaremote.loader.ComponentCatalog
import dev.leonidaremote.loader.ComponentId
import dev.leonidaremote.loader.DebugCommands
import dev.leonidaremote.loader.DebuggerSnapshot
import dev.leonidaremote.loader.DirectSendResult
import dev.leonidaremote.loader.DirectSender
import dev.leonidaremote.loader.DownloadResult
import dev.leonidaremote.loader.FetchedBody
import dev.leonidaremote.loader.LaunchAcceptance
import dev.leonidaremote.loader.LaunchGate
import dev.leonidaremote.loader.LoaderCoordinator
import dev.leonidaremote.loader.LoaderOutcome
import dev.leonidaremote.loader.ManagerApi
import dev.leonidaremote.loader.ManagerCall
import dev.leonidaremote.loader.ManagerInfo
import dev.leonidaremote.loader.PayloadInventory
import dev.leonidaremote.loader.PlanAction
import dev.leonidaremote.loader.Presence
import dev.leonidaremote.loader.ReadOnlyDebugger
import dev.leonidaremote.loader.ScriptedDebugTransport
import dev.leonidaremote.loader.SetupObservation
import dev.leonidaremote.loader.UpdateKind
import dev.leonidaremote.loader.UploadCheck
import dev.leonidaremote.loader.UploadMode
import dev.leonidaremote.loader.acceptPinnedDownload
import dev.leonidaremote.loader.approveHttpsUrl
import dev.leonidaremote.loader.buildInstallPlan
import dev.leonidaremote.loader.checkUpdates
import dev.leonidaremote.loader.InstallationReport
import dev.leonidaremote.loader.evaluateChecklist
import dev.leonidaremote.loader.installationReport
import dev.leonidaremote.loader.lengthPrefixed
import dev.leonidaremote.loader.parseInventory
import dev.leonidaremote.loader.parseManagerInfo
import dev.leonidaremote.loader.sha256Hex
import dev.leonidaremote.loader.u16le
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

class CatalogSyncTest {
    @Test fun sha256EncodingPreservesEveryDigestByte() {
        assertEquals("e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855", sha256Hex(byteArrayOf()))
        val bytes = ByteArray(256) { it.toByte() }
        val expected = java.security.MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
        assertEquals(expected, sha256Hex(bytes))
        assertEquals(expected, sha256Hex(ByteSource.of(bytes)))
    }

    @Test fun wireIdsMatchBridgePy() {
        val file = listOf(File("../../bridge.py"), File("../bridge.py"), File("bridge.py")).first { it.isFile }
        val body = Regex("""CATALOG = \{([^}]*)}""").find(file.readText())!!.groupValues[1]
        val ids = Regex("""'([^']+)'\s*:""").findAll(body).map { it.groupValues[1] }.toSet()
        assertEquals(ids, Catalog.wireIds)
    }

    @Test fun commandJsonOmitsNulls() {
        val codec = ProtocolCodec()
        assertEquals("""{"id":"player.god","value":true}""", codec.encodeCommand(CommandEnvelope("player.god", true)))
        assertEquals("""{"id":"vehicle.repair"}""", codec.encodeCommand(CommandEnvelope("vehicle.repair")))
        val withId = ProtocolCodec(ProtocolFeatures(includeRequestIds = true))
        assertEquals(
            """{"id":"vehicle.repair","request_id":"abc"}""",
            withId.encodeCommand(CommandEnvelope("vehicle.repair", requestId = "abc")),
        )
    }

    @Test fun statusRoundTripAndProbeMode() {
        val codec = ProtocolCodec()
        val status = codec.decodeStatus("""{"mode":"native-probe","ps5_connected":false,"state":{},"last_action":null,"adapter_ready":false,"extra":1}""")
        assertEquals("native-probe", status.mode)
        assertEquals(false, status.adapterReady)
        assertTrue(bridgeMessage(status, false).contains("not game-connected"))
        assertFalse(bridgeMessage(BridgeStatus("in-app-simulator", false), true).contains("confirmed"))
    }

    @Test fun simulatorDoesNotAcceptUnknown() {
        val sim = SimulatorEngine()
        assertTrue(sim.execute(CommandEnvelope("player.god", true)).state["player.god"] == true)
        try {
            sim.execute(CommandEnvelope("weapon.unlimited_ammo", true))
            throw AssertionError("proposed id must not enter the simulator engine")
        } catch (_: IllegalArgumentException) {
        }
    }
}

class BridgeHttpTest {
    @Test fun postsBearerAndDoesNotFollowRedirect() {
        val server = MockWebServer()
        server.enqueue(MockResponse().setResponseCode(302).setHeader("Location", "http://evil.example/steal"))
        server.start()
        val api = HttpBridgeApi(newBridgeClient())
        val result = api.command(server.url("/").toString().trimEnd('/'), "test-token", """{"id":"player.god","value":true}""")
        val req = server.takeRequest()
        assertEquals("Bearer test-token", req.getHeader("Authorization"))
        assertEquals("/api/v1/command", req.path)
        assertTrue(result is dev.leonidaremote.bridge.BridgeCall.Rejected)
        assertEquals(1, server.requestCount)
        server.shutdown()
    }
}

class InventoryTest {
    @Test fun usesSlotAndDoesNotInventPaths() {
        val inventory = parseInventory(
            """
            {"self":{"id":"pldmgr","running_version":"0.6.5","pending_version":""},
             "items":[{"slot":"local/leonida@ab","path":"/data/pldmgr/payloads/local/leonida@ab/payload.elf","kind":"local","filename":"LeonidaLoader.elf","origin":"web_upload"}],
             "usb":["/mnt/usb0/pldmgr/other.elf"],
             "payloads":["/data/pldmgr/payloads/local/leonida@ab/payload.elf","/mnt/usb0/pldmgr/other.elf"]}
            """.trimIndent(),
        )
        assertEquals("local/leonida@ab", inventory.items[0].launchIdentity)
        assertEquals(2, inventory.items.size)
        assertEquals("/mnt/usb0/pldmgr/other.elf", inventory.items[1].launchIdentity)
        assertEquals("0.6.5", inventory.self?.runningVersion)
    }

    @Test fun legacyPayloadArrayWhenItemsMissing() {
        val inventory = parseInventory("""{"payloads":["/data/pldmgr/goldhen.elf"]}""")
        assertNull(inventory.items.single().slot)
        assertEquals("/data/pldmgr/goldhen.elf", inventory.items.single().pathFromServer)
    }

    @Test fun infoParser() {
        val info = parseManagerInfo("""{"ok":true,"version":"0.6.5","api":1,"enabled":true}""")
        assertEquals(1, info.apiLevel)
        assertEquals(true, info.enabled)
    }
}

class LoaderFlowTest {
    @Test fun storedLaunchUsesManagerAndNotPort9021() {
        val api = FakeManager()
        api.launchV1 = ManagerCall.Ok(LaunchAcceptance(true, "local/leonida@ab", "api/v1/launch", """{"ok":true}"""), 200)
        val direct = FakeDirect()
        val coord = coord(api, direct, gate = readyGate())
        val item = parseInventory("""{"items":[{"slot":"local/leonida@ab","path":"/x","kind":"local","filename":"LeonidaLoader.elf"}]}""").items.single()
        val outcome = kotlinx.coroutines.runBlocking {
            coord.launchStored("192.168.1.20", 8084, item, explicitConfirm = true, apiLevel = 1, apiEnabled = true)
        }
        assertTrue(outcome is LoaderOutcome.RequestAccepted)
        assertEquals("local/leonida@ab", api.v1Slot)
        assertEquals(0, direct.calls)
        assertTrue(outcome.detail.contains("not the Leonida menu-loaded"))
        assertFalse(outcome.detail.contains("success", ignoreCase = true))
    }

    @Test fun ambiguousLaunchDoesNotFallBackTo9021() {
        val api = FakeManager()
        api.launchV1 = ManagerCall.Transport("timed out")
        val direct = FakeDirect()
        val outcome = kotlinx.coroutines.runBlocking {
            coord(api, direct, gate = readyGate()).launchStored(
                "192.168.1.20", 8084,
                parseInventory("""{"items":[{"slot":"local/a@b","kind":"local","filename":"Leonida.elf"}]}""").items.single(),
                true, 1, true,
            )
        }
        assertTrue(outcome is LoaderOutcome.Rejected)
        assertTrue(outcome.detail.contains("9021"))
        assertEquals(0, direct.calls)
        assertNull(api.uiIdentity)
    }

    @Test fun storyGateBlocksBothPaths() {
        val api = FakeManager()
        val direct = FakeDirect()
        val closed = coord(api, direct, gate = LaunchGate())
        val item = parseInventory("""{"items":[{"slot":"local/a@b","kind":"local","filename":"Leonida.elf"}]}""").items.single()
        val launched = kotlinx.coroutines.runBlocking { closed.launchStored("10.0.0.2", 8084, item, true, 1, true) }
        val sent = kotlinx.coroutines.runBlocking {
            closed.sendPhoneElf("10.0.0.2", 9021, ByteSource.of(byteArrayOf(1, 2)), true, false) { _, _ -> }
        }
        assertTrue(launched is LoaderOutcome.NotSent)
        assertTrue(sent is LoaderOutcome.NotSent)
        assertEquals(0, direct.calls)
        assertNull(api.v1Slot)
    }

    @Test fun simulatorNeverTransfers() {
        val api = FakeManager()
        val direct = FakeDirect()
        val sim = coord(api, direct, gate = readyGate(), simulator = true)
        val sent = kotlinx.coroutines.runBlocking {
            sim.sendPhoneElf("10.0.0.2", 9021, ByteSource.of(byteArrayOf(1)), true, false) { _, _ -> }
        }
        assertTrue(sent.detail.contains("Simulator"))
        assertEquals(0, direct.calls)
    }

    @Test fun publicAddressIsRefused() {
        val direct = FakeDirect()
        val outcome = kotlinx.coroutines.runBlocking {
            coord(FakeManager(), direct, gate = readyGate()).sendPhoneElf("8.8.8.8", 9021, ByteSource.of(byteArrayOf(1)), true, false) { _, _ -> }
        }
        assertTrue(outcome is LoaderOutcome.NotSent)
        assertEquals(0, direct.calls)
    }

    @Test fun secondSendNeedsAcknowledgement() {
        val direct = FakeDirect()
        val c = coord(FakeManager(), direct, gate = readyGate())
        val bytes = ByteSource.of(byteArrayOf(9, 9))
        val first = kotlinx.coroutines.runBlocking { c.sendPhoneElf("10.0.0.8", 9021, bytes, true, false) { _, _ -> } }
        val second = kotlinx.coroutines.runBlocking { c.sendPhoneElf("10.0.0.8", 9021, bytes, true, false) { _, _ -> } }
        assertTrue(first is LoaderOutcome.BytesDelivered)
        assertTrue(second is LoaderOutcome.NotSent)
        assertEquals(1, direct.calls)
    }

    @Test fun uploadConflictDoesNotSendBytes() {
        val api = FakeManager()
        api.check = ManagerCall.Ok(UploadCheck(true, true, "local/old", "ps5debug.elf", null), 200)
        val outcome = kotlinx.coroutines.runBlocking {
            cUpload(api).upload("10.0.0.2", 8084, "ps5debug.elf", ByteSource.of(byteArrayOf(1)), UploadMode.NEW, emptySet()) { _, _ -> }
        }
        assertTrue(outcome.first is LoaderOutcome.NeedsReplace)
        assertEquals(0, api.uploads)
    }

    @Test fun uploadVerifiesReturnedSlot() {
        val api = FakeManager()
        api.check = ManagerCall.Ok(UploadCheck(false, false, null, null, null), 200)
        api.upload = ManagerCall.Ok("OK", 200)
        api.list = ManagerCall.Ok(
            parseInventory("""{"items":[{"slot":"local/ps5debug@abc","kind":"local","filename":"ps5debug-NG_v1.3.3.elf"}]}"""),
            200,
        )
        val outcome = kotlinx.coroutines.runBlocking {
            cUpload(api).upload("10.0.0.2", 8084, "ps5debug-NG_v1.3.3.elf", ByteSource.of(byteArrayOf(1, 2)), UploadMode.NEW, emptySet()) { _, _ -> }
        }
        val uploaded = outcome.first as LoaderOutcome.Uploaded
        assertEquals("local/ps5debug@abc", uploaded.verifiedSlot)
        assertTrue(uploaded.detail.contains("not launched") || uploaded.detail.contains("was not launched"))
    }

    @Test fun launchRefusalDoesNotFallBack() {
        val api = FakeManager()
        api.launchV1 = ManagerCall.Ok(
            LaunchAcceptance(false, null, "api/v1/launch", """{"ok":false,"error":"launch_failed"}"""),
            200,
        )
        val direct = FakeDirect()
        val outcome = kotlinx.coroutines.runBlocking {
            coord(api, direct, gate = readyGate()).launchStored(
                "10.0.0.2", 8084,
                parseInventory("""{"items":[{"slot":"local/a@b","kind":"local","filename":"Leonida.elf"}]}""").items.single(),
                true, 1, true,
            )
        }
        assertTrue(outcome is LoaderOutcome.Rejected)
        assertEquals(0, direct.calls)
        assertNull(api.uiIdentity)
    }

    @Test fun cancelledTransferIsNotRetried() {
        val direct = object : DirectSender {
            var calls = 0
            override suspend fun send(
                host: String,
                port: Int,
                source: ByteSource,
                onProgress: (sent: Long, total: Long) -> Unit,
            ): DirectSendResult {
                calls++
                onProgress(4, source.size)
                return DirectSendResult.Interrupted(4, "Cancelled")
            }
        }
        val c = coord(FakeManager(), direct, gate = readyGate())
        val bytes = ByteSource.of(byteArrayOf(1, 2, 3, 4, 5))
        val first = kotlinx.coroutines.runBlocking {
            c.sendPhoneElf("10.0.0.8", 9021, bytes, true, false) { _, _ -> }
        }
        val second = kotlinx.coroutines.runBlocking {
            c.sendPhoneElf("10.0.0.8", 9021, bytes, true, false) { _, _ -> }
        }
        assertTrue(first is LoaderOutcome.Interrupted)
        assertEquals(4L, (first as LoaderOutcome.Interrupted).bytesSent)
        assertTrue(second is LoaderOutcome.NotSent)
        assertEquals(1, direct.calls)
    }

    @Test fun partialUploadIsVisibleAndNotRetried() {
        val api = FakeManager()
        api.check = ManagerCall.Ok(UploadCheck(false, false, null, null, null), 200)
        api.upload = ManagerCall.Transport("connection reset")
        val outcome = kotlinx.coroutines.runBlocking {
            cUpload(api).upload(
                "10.0.0.2", 8084, "ps5debug-NG_v1.3.3.elf", ByteSource.of(byteArrayOf(1, 2, 3)),
                UploadMode.NEW, emptySet(),
            ) { _, _ -> }
        }
        assertTrue(outcome.first is LoaderOutcome.Rejected)
        assertTrue(outcome.first.detail.contains("Do not assume"))
        assertEquals(1, api.uploads)
        assertNull(outcome.second)
    }

    @Test fun unrelatedNewSlotIsNotVerification() {
        val api = FakeManager()
        api.check = ManagerCall.Ok(UploadCheck(false, false, null, null, null), 200)
        api.upload = ManagerCall.Ok("OK", 200)
        api.list = ManagerCall.Ok(
            parseInventory("""{"items":[{"slot":"local/other@1","kind":"local","filename":"notes.elf"}]}"""),
            200,
        )
        val outcome = kotlinx.coroutines.runBlocking {
            cUpload(api).upload("10.0.0.2", 8084, "LeonidaLoader_v0.5b.elf", ByteSource.of(byteArrayOf(1)),
                UploadMode.KEEP_BOTH, emptySet()) { _, _ -> }
        }
        val uploaded = outcome.first as LoaderOutcome.Uploaded
        assertNull(uploaded.verifiedSlot)
        assertTrue(uploaded.detail.contains("Nothing was selected"))
        assertEquals(InstallationReport.INCOMPLETE, installationReport(listOf(uploaded.detail)))
    }

    @Test fun existingFilenameIsNotACompletedKeepBothUpload() {
        val api = FakeManager()
        api.upload = ManagerCall.Ok("OK", 200)
        api.list = ManagerCall.Ok(
            parseInventory("""{"items":[{"slot":"local/v05@1","kind":"local","filename":"LeonidaLoader_v0.5b.elf"}]}"""),
            200,
        )
        val outcome = kotlinx.coroutines.runBlocking {
            cUpload(api).upload("10.0.0.2", 8084, "LeonidaLoader_v0.5b.elf", ByteSource.of(byteArrayOf(1, 2)),
                UploadMode.KEEP_BOTH, setOf("local/v05@1")) { _, _ -> }
        }
        val uploaded = outcome.first as LoaderOutcome.Uploaded
        assertNull(uploaded.verifiedSlot)
        assertEquals(1, api.uploads)
    }

    @Test fun replaceStillConfirmsTheSingleMatchingSlot() {
        val api = FakeManager()
        api.upload = ManagerCall.Ok("OK", 200)
        api.list = ManagerCall.Ok(
            parseInventory("""{"items":[{"slot":"local/v05@1","kind":"local","filename":"LeonidaLoader_v0.5b.elf"}]}"""),
            200,
        )
        val outcome = kotlinx.coroutines.runBlocking {
            cUpload(api).upload("10.0.0.2", 8084, "LeonidaLoader_v0.5b.elf", ByteSource.of(byteArrayOf(1)),
                UploadMode.REPLACE, setOf("local/v05@1")) { _, _ -> }
        }
        val uploaded = outcome.first as LoaderOutcome.Uploaded
        assertEquals("local/v05@1", uploaded.verifiedSlot)
    }

    @Test fun filenameOnlyPreservationIsNotContentVerification() {
        val preserved = "Existing v0.5b loader preserved. Stored content hash is not available from Payload Manager; filename match only."
        assertEquals(InstallationReport.UNVERIFIED, installationReport(listOf(preserved)))
        assertEquals(InstallationReport.COMPLETE, installationReport(listOf("Leonida v0.5b stored and matching entry confirmed. Nothing launched.")))
        assertEquals(InstallationReport.INCOMPLETE, installationReport(listOf(
            "The manager accepted the upload bytes, but the refreshed list could not be read. Nothing was selected.")))
    }
}

class SetupTest {
    @Test fun missingManagerBlocksPlan() {
        val plan = buildInstallPlan(evaluateChecklist(obs(manager = false)), false, false)
        assertNotNull(plan.blockedReason)
        assertTrue(plan.steps.any { it.action == PlanAction.BLOCKED })
        assertTrue(plan.steps.none { it.action == PlanAction.DOWNLOAD_AND_UPLOAD })
    }

    @Test fun installedDebuggerIsKept() {
        val inventory = parseInventory("""{"items":[{"slot":"local/ps5debug@1","kind":"local","filename":"ps5debug-NG_v1.3.3.elf"}]}""")
        val checklist = evaluateChecklist(obs(manager = true, inventory = inventory, loader = true, debugger = liveDebug("1.3.3")))
        val debug = checklist.first { it.id == ComponentId.PS5DEBUG_NG }
        assertEquals(Presence.REACHABLE, debug.presence)
        val plan = buildInstallPlan(checklist, false, false)
        assertEquals(PlanAction.KEEP, plan.steps.first { it.id == ComponentId.PS5DEBUG_NG }.action)
        val leonida = plan.steps.first { it.id == ComponentId.LEONIDA_LOADER }
        assertEquals(PlanAction.IMPORT, leonida.action)
        assertNull(leonida.asset)
    }

    @Test fun hashMismatchRejectsDownload() {
        val pin = ComponentCatalog.ps5debugPin
        val bad = acceptPinnedDownload(pin, FetchedBody(200, pin.httpsUrl, ByteArray(pin.sizeBytes.toInt())))
        assertTrue(bad is DownloadResult.Rejected)
        assertNull(approveHttpsUrl("https://example.com/ps5debug.elf"))
        assertNull(approveHttpsUrl("http://github.com/Pharaoh2k/ps5debug-NG/releases/download/1.3.3/ps5debug-NG_v1.3.3.elf"))
        val bytes = ByteArray(pin.sizeBytes.toInt()) { 7 }
        val patched = pin.copy(sha256 = sha256Hex(bytes))
        val ok = acceptPinnedDownload(patched, FetchedBody(200, pin.httpsUrl, bytes))
        assertTrue(ok is DownloadResult.Ready)
    }

    @Test fun updatesDoNotRunWhileMenuInUseAndDoNotPickNewest() {
        val checklist = evaluateChecklist(obs(manager = true, debugger = liveDebug("1.3.0")))
        assertTrue(checkUpdates(checklist, menuInUse = true).isEmpty())
        val offers = checkUpdates(checklist, menuInUse = false)
        assertEquals(ComponentCatalog.ps5debugPin.version, offers.first { it.kind == UpdateKind.PINNED_UPDATE }.available.version)
        assertTrue(offers.any { it.kind == UpdateKind.ROLLBACK && it.available.version == "1.3.2" })
    }

    @Test fun debuggerClientSendsOnlyReadCommands() {
        val version = lengthPrefixed("1.3")
        val brandingBody = "ps5debug-NG by Pharaoh2k v1.3.3 [abcd]\u00001.1".toByteArray()
        val branding = ByteBuffer.allocate(4 + brandingBody.size).order(ByteOrder.LITTLE_ENDIAN).putInt(brandingBody.size).put(brandingBody).array()
        val fgBody = ByteArray(140)
        fgBody[0] = 0
        val fg = ByteBuffer.allocate(4 + 140).order(ByteOrder.LITTLE_ENDIAN).putInt(DebugCommands.WIRE_SUCCESS).put(fgBody).array()
        val transport = ScriptedDebugTransport(
            mapOf(
                DebugCommands.VERSION to version,
                DebugCommands.BRANDING to branding,
                DebugCommands.FW to u16le(1240),
                DebugCommands.FOREGROUND to fg,
            ),
        )
        val snap = ReadOnlyDebugger(transport).query("192.168.1.9")
        assertEquals(listOf(DebugCommands.VERSION, DebugCommands.BRANDING, DebugCommands.FW, DebugCommands.FOREGROUND), transport.commands)
        assertEquals("1.3.3", snap.productVersion)
        assertEquals("12.40", snap.firmwareLabel)
        assertTrue(snap.compatibleProtocol)
        assertTrue(transport.commands.none { it == 0xBDAA0003.toInt() || it == 0xBDAA0007.toInt() })
    }

    @Test fun unexpectedProtocolSkipsOtherCommands() {
        val transport = ScriptedDebugTransport(mapOf(DebugCommands.VERSION to lengthPrefixed("9.9")))
        val snap = ReadOnlyDebugger(transport).query("10.0.0.4")
        assertEquals(listOf(DebugCommands.VERSION), transport.commands)
        assertFalse(snap.compatibleProtocol)
    }

    @Test fun incompatibleManagerBlocksDownloads() {
        val checklist = evaluateChecklist(obs(manager = true).copy(managerCompatible = false))
        assertEquals(Presence.INCOMPATIBLE, checklist.first { it.id == ComponentId.PAYLOAD_MANAGER }.presence)
        val plan = buildInstallPlan(checklist, true, false)
        assertNotNull(plan.blockedReason)
        assertTrue(plan.steps.none { it.action == PlanAction.DOWNLOAD_AND_UPLOAD })
    }

    @Test fun unavailableDownloadIsRejected() {
        val pin = ComponentCatalog.ps5debugPin
        val missing = acceptPinnedDownload(pin, FetchedBody(404, pin.httpsUrl, ByteArray(0)))
        assertTrue(missing is DownloadResult.Rejected)
        assertTrue((missing as DownloadResult.Rejected).reason.contains("Nothing was stored"))
    }

    @Test fun importedLeonidaUsesVerifiedStoragePolicyEvenWhenMultipleVersionsExist() {
        val inventory = parseInventory(
            """{"items":[
            {"slot":"local/leonida@a","kind":"local","filename":"LeonidaLoader.elf"},
            {"slot":"local/leonida@b","kind":"local","filename":"LeonidaLoader_v0.3_beta.elf"}]}""",
        )
        val checklist = evaluateChecklist(obs(manager = true, inventory = inventory, loader = true))
        val step = buildInstallPlan(checklist, false, true).steps.first { it.id == ComponentId.LEONIDA_LOADER }
        assertEquals(PlanAction.IMPORT, step.action)
        assertTrue(step.detail.contains("Keep both"))
        assertNull(step.asset)
        assertFalse(checklist.first { it.id == ComponentId.LEONIDA_LOADER }.running)
    }
}

private fun readyGate() = LaunchGate(ps5debugAcknowledged = true, storyControllable = true, otherPatchesWarningAcknowledged = true)

private fun liveDebug(product: String) = DebuggerSnapshot(
    reachable = true,
    protocolVersion = "1.3",
    productVersion = product,
    branding = "ps5debug-NG v$product",
    capability = "1.1",
    firmwareDecimal = 1220,
    firmwareLabel = "12.20",
    foregroundPid = null,
    foregroundTitle = null,
    foregroundName = null,
    compatibleProtocol = true,
    detail = "read-only",
)

private fun obs(
    manager: Boolean,
    inventory: PayloadInventory? = null,
    loader: Boolean? = false,
    debugger: DebuggerSnapshot? = null,
) = SetupObservation(
    managerDetected = manager,
    managerVersion = if (manager) "0.6.5" else null,
    managerApiLevel = if (manager) 1 else null,
    managerApiEnabled = if (manager) true else null,
    inventory = inventory,
    loaderTcpAccepted = loader,
    debugger = debugger,
    processes = emptyList(),
)

private class FakeDirect : DirectSender {
    var calls = 0
    override suspend fun send(host: String, port: Int, source: ByteSource, onProgress: (Long, Long) -> Unit): DirectSendResult {
        calls++
        onProgress(source.size, source.size)
        return DirectSendResult.Completed(source.size)
    }
}

private class FakeManager : ManagerApi {
    var launchV1: ManagerCall<LaunchAcceptance> = ManagerCall.Transport("unused")
    var launchUi: ManagerCall<LaunchAcceptance> = ManagerCall.Transport("unused")
    var check: ManagerCall<UploadCheck> = ManagerCall.Transport("unused")
    var upload: ManagerCall<String> = ManagerCall.Transport("unused")
    var list: ManagerCall<PayloadInventory> = ManagerCall.Transport("unused")
    var v1Slot: String? = null
    var uiIdentity: String? = null
    var uploads = 0
    override suspend fun info(baseUrl: String) = ManagerCall.Ok(ManagerInfo("0.6.5", 1, true), 200)
    override suspend fun versionText(baseUrl: String) = ManagerCall.Ok("0.6.5", 200)
    override suspend fun list(baseUrl: String) = list
    override suspend fun check(baseUrl: String, filename: String) = check
    override suspend fun upload(baseUrl: String, filename: String, mode: UploadMode, source: ByteSource, onProgress: (Long, Long) -> Unit): ManagerCall<String> {
        uploads++
        onProgress(source.size, source.size)
        return upload
    }
    override suspend fun launchV1(baseUrl: String, slot: String): ManagerCall<LaunchAcceptance> {
        v1Slot = slot
        return launchV1
    }
    override suspend fun launchUi(baseUrl: String, identity: String): ManagerCall<LaunchAcceptance> {
        uiIdentity = identity
        return launchUi
    }
}

private fun coord(api: ManagerApi, direct: DirectSender, gate: LaunchGate, simulator: Boolean = false) =
    LoaderCoordinator(api, direct, { gate }, { simulator })

private fun cUpload(api: FakeManager) = coord(api, FakeDirect(), readyGate())
