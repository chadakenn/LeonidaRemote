package dev.leonidaremote.loader

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import java.net.URI
import java.util.Locale

enum class ComponentId {
    ELF_LOADER,
    PAYLOAD_MANAGER,
    PS5DEBUG_NG,
    LEONIDA_LOADER,
    OPTIONAL_BRIDGE,
}

enum class Presence {
    MISSING,
    INSTALLED,
    REACHABLE,
    SEEN,
    INCOMPATIBLE,
    UNKNOWN,
    NOT_REQUIRED,
}

data class RunningProcess(val pid: Int, val name: String)

data class ComponentStatus(
    val id: ComponentId,
    val presence: Presence,
    val installed: Boolean,
    val running: Boolean,
    val detail: String,
    val version: String?,
)

data class PinnedAsset(
    val filename: String,
    val version: String,
    val httpsUrl: String,
    val sizeBytes: Long,
    val sha256: String,
    val sourcePage: String,
    val license: String,
)

data class ApprovedHttps(val url: String)

data class FetchedBody(val code: Int, val finalUrl: String, val bytes: ByteArray)

sealed class DownloadResult {
    data class Ready(val filename: String, val bytes: ByteArray, val sha256: String) : DownloadResult()
    data class Rejected(val reason: String) : DownloadResult()
}

enum class PlanAction { KEEP, IMPORT, DOWNLOAD_AND_UPLOAD, BLOCKED }

data class PlanStep(
    val id: ComponentId,
    val action: PlanAction,
    val detail: String,
    val asset: PinnedAsset?,
)

data class InstallPlan(val steps: List<PlanStep>, val blockedReason: String?)

enum class UpdateKind { PINNED_UPDATE, ROLLBACK, ALREADY_PINNED, NEWER_THAN_PIN }

data class UpdateOffer(
    val kind: UpdateKind,
    val available: PinnedAsset,
    val detail: String,
    val installedVersion: String?,
)

data class SetupObservation(
    val managerDetected: Boolean,
    val managerVersion: String?,
    val managerApiLevel: Int?,
    val managerApiEnabled: Boolean?,
    val inventory: PayloadInventory?,
    val loaderTcpAccepted: Boolean?,
    val debugger: DebuggerSnapshot?,
    val processes: List<RunningProcess>,
    /** False when the reply is not the documented Payload Manager API. */
    val managerCompatible: Boolean = true,
)

object ComponentCatalog {
    val ps5debugPin = PinnedAsset(
        filename = "ps5debug-NG_v1.3.3.elf",
        version = "1.3.3",
        httpsUrl = "https://github.com/Pharaoh2k/ps5debug-NG/releases/download/1.3.3/ps5debug-NG_v1.3.3.elf",
        sizeBytes = 4_059_688,
        sha256 = "f1e78d611ac432a495815a7ef7cd88f5dd9bcb60e229974acbf1d6eb4531fb4c",
        sourcePage = "https://github.com/Pharaoh2k/ps5debug-NG/releases/tag/1.3.3",
        license = "GPL-3.0",
    )
    val ps5debugRollback = PinnedAsset(
        filename = "ps5debug-NG_v1.3.2.elf",
        version = "1.3.2",
        httpsUrl = "https://github.com/Pharaoh2k/ps5debug-NG/releases/download/1.3.2/ps5debug-NG_v1.3.2.elf",
        sizeBytes = 4_059_688,
        sha256 = "949b0e6e0fe3f24f4a820319fd76d9ccb92f9770cbb1a64b09a8eca5c1fc9ff3",
        sourcePage = "https://github.com/Pharaoh2k/ps5debug-NG/releases/tag/1.3.2",
        license = "GPL-3.0",
    )
    val elfldrPin = PinnedAsset(
        filename = "elfldr-ps5.elf",
        version = "0.28",
        httpsUrl = "https://github.com/ps5-payload-dev/elfldr/releases/download/v0.28/elfldr-ps5.elf",
        sizeBytes = 394_568,
        sha256 = "66968bae6159d8fb06125fcd43fb99cf64d6bfdf730c70f37a6f5d056ff63458",
        sourcePage = "https://github.com/ps5-payload-dev/elfldr/releases/tag/v0.28",
        license = "Upstream license; not bundled",
    )
    val pins = listOf(ps5debugPin, ps5debugRollback, elfldrPin)
}

fun matchPayload(id: ComponentId, payload: ManagedPayload): Boolean {
    val hay = listOfNotNull(payload.filename, payload.name, payload.catalogId, payload.kind)
        .joinToString(" ")
        .lowercase(Locale.US)
    return when (id) {
        ComponentId.PS5DEBUG_NG -> hay.contains("ps5debug")
        ComponentId.LEONIDA_LOADER -> hay.contains("leonida") && !hay.contains("bridge")
        ComponentId.OPTIONAL_BRIDGE -> hay.contains("bridge")
        ComponentId.ELF_LOADER -> hay.contains("elfldr")
        ComponentId.PAYLOAD_MANAGER -> false
    }
}

fun isManagerSelf(payload: ManagedPayload): Boolean {
    val hay = listOfNotNull(payload.filename, payload.catalogId, payload.name, payload.slot)
        .joinToString(" ")
        .lowercase(Locale.US)
    if (hay.contains("ps5debug") || hay.contains("leonida") || hay.contains("elfldr")) return false
    return hay.contains("pldmgr")
}

fun parseProcessList(text: String): List<RunningProcess> {
    val obj = Json.parseToJsonElement(text).jsonObject
    val arr = obj["processes"] as? JsonArray ?: return emptyList()
    return arr.mapNotNull { el ->
        val row = el as? JsonObject ?: return@mapNotNull null
        val name = (row["name"] as? JsonPrimitive)?.contentOrNull ?: return@mapNotNull null
        val pid = (row["pid"] as? JsonPrimitive)?.intOrNull ?: -1
        RunningProcess(pid, name)
    }
}

fun compareVersions(left: String, right: String): Int {
    fun parts(value: String) = value.trim().removePrefix("v").removePrefix("V")
        .split('.', '-', '_')
        .map { token -> token.takeWhile { it.isDigit() }.toIntOrNull() ?: 0 }
    val a = parts(left)
    val b = parts(right)
    val n = maxOf(a.size, b.size)
    for (i in 0 until n) {
        val diff = a.getOrElse(i) { 0 }.compareTo(b.getOrElse(i) { 0 })
        if (diff != 0) return diff
    }
    return 0
}

fun approveHttpsUrl(url: String): ApprovedHttps? {
    if (ComponentCatalog.pins.none { it.httpsUrl == url }) return null
    val uri = try {
        URI(url)
    } catch (_: Exception) {
        return null
    }
    if (uri.scheme != "https" || uri.host != "github.com") return null
    if (uri.userInfo != null || uri.port != -1 || uri.rawQuery != null || uri.fragment != null) return null
    return ApprovedHttps(url)
}

fun acceptPinnedDownload(pin: PinnedAsset, fetched: FetchedBody): DownloadResult {
    val approved = approveHttpsUrl(pin.httpsUrl)
        ?: return DownloadResult.Rejected("The pin is not an authorized GitHub release URL. Nothing was stored.")
    if (fetched.finalUrl != approved.url) {
        return DownloadResult.Rejected("The download URL did not match the pinned release. Nothing was stored.")
    }
    if (fetched.code != 200) {
        return DownloadResult.Rejected("Download was unavailable (HTTP ${fetched.code}). Nothing was stored.")
    }
    if (fetched.bytes.size.toLong() != pin.sizeBytes) {
        return DownloadResult.Rejected(
            "Size ${fetched.bytes.size} does not match the published size ${pin.sizeBytes}. Nothing was stored.",
        )
    }
    if (pin.sizeBytes <= 0L || pin.sizeBytes > LoaderCoordinator.MAX_ELF_BYTES) {
        return DownloadResult.Rejected("The pinned size is outside the allowed bound. Nothing was stored.")
    }
    if (safeElfFilename(pin.filename) == null) {
        return DownloadResult.Rejected("The pinned filename is not an accepted ELF name. Nothing was stored.")
    }
    val local = sha256Hex(fetched.bytes)
    if (!local.equals(pin.sha256, ignoreCase = true)) {
        return DownloadResult.Rejected(
            "SHA-256 $local does not match the published digest ${pin.sha256}. Nothing was stored.",
        )
    }
    return DownloadResult.Ready(pin.filename, fetched.bytes, local)
}

fun evaluateChecklist(obs: SetupObservation): List<ComponentStatus> {
    val items = obs.inventory?.items.orEmpty()
    val managerRunning = obs.managerDetected && obs.managerCompatible
    val manager = ComponentStatus(
        id = ComponentId.PAYLOAD_MANAGER,
        presence = when {
            !obs.managerDetected -> Presence.MISSING
            !obs.managerCompatible -> Presence.INCOMPATIBLE
            else -> Presence.REACHABLE
        },
        installed = managerRunning,
        running = managerRunning,
        version = obs.managerVersion,
        detail = when {
            !obs.managerDetected -> "Payload Manager did not answer. It may be installed but not running. Start the existing manager and elfldr yourself. This app will not jailbreak the console or substitute another service."
            !obs.managerCompatible -> "A service answered, but it does not match the documented Payload Manager API. Nothing will be uploaded or launched through it."
            else -> buildString {
                append("Payload Manager answered")
                obs.managerVersion?.let { append(" · installed/running version $it") }
                obs.managerApiLevel?.let { append(" · API level $it") }
                if (obs.managerApiEnabled == false) append(" · /api/v1 actions are disabled in its settings")
                append(". The manager is left unchanged. This is not a jailbreak.")
            }
        },
    )
    val loaderFiles = items.filter { matchPayload(ComponentId.ELF_LOADER, it) }
    val loaderInstalled = loaderFiles.isNotEmpty()
    val loaderRunning = obs.loaderTcpAccepted == true
    val loader = ComponentStatus(
        id = ComponentId.ELF_LOADER,
        presence = when {
            loaderRunning -> Presence.REACHABLE
            loaderInstalled -> Presence.INSTALLED
            obs.loaderTcpAccepted == false -> Presence.MISSING
            else -> Presence.UNKNOWN
        },
        installed = loaderInstalled,
        running = loaderRunning,
        version = singleVersion(loaderFiles),
        detail = when {
            loaderRunning && loaderInstalled -> "Port accepted a TCP connection and a stored elfldr file was listed. A TCP accept is not protocol proof, and storing elfldr does not start it."
            loaderRunning -> "Port accepted a TCP connection. That is not proof of the elfldr protocol, and it is not a stored file."
            loaderInstalled -> "An elfldr file is stored. The loader port did not accept a connection, so it is not shown as running."
            obs.loaderTcpAccepted == null -> "The loader port was not checked."
            else -> "The ELF loader port did not accept a connection. Start elfldr and keep it running. This app cannot bypass that."
        },
    )
    val debugFiles = items.filter { matchPayload(ComponentId.PS5DEBUG_NG, it) }
    val debugInstalled = debugFiles.isNotEmpty()
    val dbg = obs.debugger
    val debugRunning = dbg?.reachable == true && dbg.compatibleProtocol
    val debugSeen = !debugInstalled && !debugRunning && obs.processes.any { it.name.contains("ps5debug", ignoreCase = true) }
    val debugIncompatible = dbg?.reachable == true && !dbg.compatibleProtocol
    val debugger = ComponentStatus(
        id = ComponentId.PS5DEBUG_NG,
        presence = when {
            debugIncompatible -> Presence.INCOMPATIBLE
            debugRunning -> Presence.REACHABLE
            debugInstalled -> Presence.INSTALLED
            debugSeen -> Presence.SEEN
            else -> Presence.MISSING
        },
        installed = debugInstalled,
        running = debugRunning,
        version = dbg?.productVersion ?: singleVersion(debugFiles),
        detail = when {
            debugIncompatible -> "A debugger answered, but its protocol string was ${dbg?.protocolVersion}, not 1.3. It was not replaced and no memory was written."
            debugRunning && debugInstalled -> "ps5debug is running (protocol ${dbg?.protocolVersion}, product ${dbg?.productVersion ?: "unknown"}) and a copy is stored. Running and installed are separate. No memory was written."
            debugRunning -> "ps5debug answered on port 744 (product ${dbg?.productVersion ?: "unknown"}). No stored copy was identified. A foreground title is not story-mode confirmation."
            debugInstalled && debugFiles.size > 1 -> "More than one stored ps5debug file was listed. Select one identity. Nothing was chosen or replaced automatically. The debugger port did not confirm it is running."
            debugInstalled -> "A ps5debug file is stored. " + (dbg?.detail ?: "The debugger query returned no result.")
            debugSeen -> "A process name matched ps5debug. That is not a readiness check and not a stored payload."
            else -> "ps5debug-NG was not stored and did not answer on port 744."
        },
    )
    val leonidaFiles = items.filter { matchPayload(ComponentId.LEONIDA_LOADER, it) }
    val leonidaInstalled = leonidaFiles.isNotEmpty()
    val leonidaSeen = obs.processes.any { it.name.contains("leonida", ignoreCase = true) }
    val leonida = ComponentStatus(
        id = ComponentId.LEONIDA_LOADER,
        presence = when {
            leonidaInstalled -> Presence.INSTALLED
            leonidaSeen -> Presence.SEEN
            else -> Presence.MISSING
        },
        installed = leonidaInstalled,
        running = false,
        version = singleVersion(leonidaFiles),
        detail = when {
            leonidaFiles.size > 1 -> "More than one stored Leonida file was listed. Select the Payload Manager identity. Nothing was chosen, replaced, or launched. Installed is not running, and launch acceptance is not menu initialization."
            leonidaInstalled -> "Leonida is stored. It is not shown as running. A process name or a launch response would not prove the menu loaded. Import only: no authorized download endpoint is verified."
            leonidaSeen -> "A process name matched Leonida. That is not menu verification and not a stored file."
            else -> "Leonida is not in the Payload Manager list. Import your own ELF. It is not downloaded or bundled."
        },
    )
    val bridgeFiles = items.filter { matchPayload(ComponentId.OPTIONAL_BRIDGE, it) }
    val bridge = ComponentStatus(
        id = ComponentId.OPTIONAL_BRIDGE,
        presence = if (bridgeFiles.isEmpty()) Presence.NOT_REQUIRED else Presence.INSTALLED,
        installed = bridgeFiles.isNotEmpty(),
        running = false,
        version = singleVersion(bridgeFiles),
        detail = if (bridgeFiles.isEmpty()) {
            "No optional bridge payload is stored. The native probe is not required when Payload Manager or the direct loader is enough. This app does not download a bridge."
        } else {
            "An optional bridge file is stored. It is not launched or replaced by the setup plan."
        },
    )
    return listOf(loader, manager, debugger, leonida, bridge)
}

fun buildInstallPlan(checklist: List<ComponentStatus>, storeElfldr: Boolean, leonidaImported: Boolean, leonidaUpgrade: Boolean = false): InstallPlan {
    val manager = checklist.first { it.id == ComponentId.PAYLOAD_MANAGER }
    if (manager.presence == Presence.MISSING || manager.presence == Presence.INCOMPATIBLE) {
        return InstallPlan(
            steps = checklist.map {
                PlanStep(
                    id = it.id,
                    action = PlanAction.BLOCKED,
                    detail = "Blocked until a compatible Payload Manager answers. ${it.detail}",
                    asset = null,
                )
            },
            blockedReason = "Payload Manager is missing or not the documented service. Downloads stay off. Install and start the existing manager yourself. This app does not jailbreak the console or silently substitute another service.",
        )
    }
    val steps = checklist.map { status ->
        when (status.id) {
            ComponentId.PAYLOAD_MANAGER -> PlanStep(
                status.id,
                PlanAction.KEEP,
                "The installed Payload Manager stays as it is. Firmware, the jailbreak, and the manager are never updated by this app.",
                null,
            )
            ComponentId.ELF_LOADER -> when {
                status.installed || status.running -> PlanStep(
                    status.id,
                    PlanAction.KEEP,
                    "An existing ELF loader was found. It is not replaced. ${status.detail}",
                    null,
                )
                storeElfldr -> PlanStep(
                    status.id,
                    PlanAction.DOWNLOAD_AND_UPLOAD,
                    "The pinned elfldr ${ComponentCatalog.elfldrPin.version} build will be stored only. It will not be launched. TCP accept afterwards is still not protocol proof.",
                    ComponentCatalog.elfldrPin,
                )
                else -> PlanStep(
                    status.id,
                    PlanAction.KEEP,
                    "elfldr was not detected and the optional copy is off. Start the loader yourself. Nothing will be downloaded.",
                    null,
                )
            }
            ComponentId.PS5DEBUG_NG -> if (status.presence == Presence.MISSING) {
                PlanStep(
                    status.id,
                    PlanAction.DOWNLOAD_AND_UPLOAD,
                    "Pinned ps5debug-NG ${ComponentCatalog.ps5debugPin.version} will be downloaded from its GitHub release and stored. The plan does not launch it. License ${ComponentCatalog.ps5debugPin.license}.",
                    ComponentCatalog.ps5debugPin,
                )
            } else {
                PlanStep(
                    status.id,
                    PlanAction.KEEP,
                    "An existing ps5debug file or a live debugger was found. It will not be replaced or launched by the plan. ${status.detail}",
                    null,
                )
            }
            ComponentId.LEONIDA_LOADER -> if (status.installed && !leonidaImported) {
                PlanStep(
                    status.id,
                    PlanAction.KEEP,
                    if ((checklist.first { it.id == ComponentId.LEONIDA_LOADER }.detail).contains("More than one")) {
                        "More than one Leonida file is already stored. Select one. Nothing is uploaded again and nothing is launched."
                    } else {
                        "Leonida is already stored. It will not be replaced or launched."
                    },
                    null,
                )
            } else {
                PlanStep(
                    status.id,
                    PlanAction.IMPORT,
                    if (leonidaImported && leonidaUpgrade) {
                        "Store the verified imported Leonida release alongside existing versions using Keep both. No files are replaced or launched."
                    } else if (leonidaImported) {
                        "Check the verified imported release: preserve a matching stored loader or store it using Keep both. Replacement requires separate confirmation. Nothing is launched."
                    } else {
                        "Import your own Leonida ELF. No authorized distribution endpoint is verified, so nothing is downloaded."
                    },
                    null,
                )
            }
            ComponentId.OPTIONAL_BRIDGE -> PlanStep(
                status.id,
                PlanAction.KEEP,
                "The optional bridge is never downloaded. ${status.detail}",
                null,
            )
        }
    }
    return InstallPlan(steps, blockedReason = null)
}

fun checkUpdates(checklist: List<ComponentStatus>, menuInUse: Boolean): List<UpdateOffer> {
    if (menuInUse) return emptyList()
    val debug = checklist.firstOrNull { it.id == ComponentId.PS5DEBUG_NG } ?: return emptyList()
    val installed = debug.version ?: return emptyList()
    if (debug.presence == Presence.MISSING) return emptyList()
    val pin = ComponentCatalog.ps5debugPin
    val offers = mutableListOf<UpdateOffer>()
    when {
        compareVersions(installed, pin.version) == 0 -> offers += UpdateOffer(
            UpdateKind.ALREADY_PINNED,
            pin,
            "Installed ps5debug $installed matches the pinned release. It was not replaced.",
            installed,
        )
        compareVersions(installed, pin.version) > 0 -> offers += UpdateOffer(
            UpdateKind.NEWER_THAN_PIN,
            pin,
            "Installed ps5debug $installed is newer than pinned ${pin.version}. It was left unchanged. The newest GitHub asset is not selected automatically.",
            installed,
        )
        else -> offers += UpdateOffer(
            UpdateKind.PINNED_UPDATE,
            pin,
            "Pinned ps5debug-NG ${pin.version} is the known compatible release, not whatever is newest. ${pin.sourcePage}. License ${pin.license}. Nothing is downloaded until you confirm, and it is not launched.",
            installed,
        )
    }
    val rollback = ComponentCatalog.ps5debugRollback
    if (installed != rollback.version) {
        offers += UpdateOffer(
            UpdateKind.ROLLBACK,
            rollback,
            "Known older pin ${rollback.version} can be stored beside the current file. The existing payload is kept. It will not be launched. ${rollback.sourcePage}",
            installed,
        )
    }
    return offers
}

private fun singleVersion(payloads: List<ManagedPayload>): String? {
    val versions = payloads.mapNotNull { versionIn(it.version) ?: versionIn(it.filename) }.distinct()
    return versions.singleOrNull()
}

private fun versionIn(value: String?): String? {
    if (value.isNullOrBlank()) return null
    return Regex("""(\d+\.\d+(?:\.\d+)?)""").find(value)?.groupValues?.get(1)
}
