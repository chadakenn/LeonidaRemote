package dev.leonidaremote

import android.app.Application
import android.net.Uri
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.leonidaremote.bridge.Catalog
import dev.leonidaremote.bridge.CommandEnvelope
import dev.leonidaremote.bridge.HttpBridgeApi
import dev.leonidaremote.bridge.ModDefinition
import dev.leonidaremote.bridge.SimulatorEngine
import dev.leonidaremote.bridge.bridgeMessage
import dev.leonidaremote.bridge.newBridgeClient
import dev.leonidaremote.loader.ByteSource
import dev.leonidaremote.loader.ComponentId
import dev.leonidaremote.loader.ComponentStatus
import dev.leonidaremote.loader.DebuggerSnapshot
import dev.leonidaremote.loader.DownloadResult
import dev.leonidaremote.loader.ElfResidence
import dev.leonidaremote.loader.InstallPlan
import dev.leonidaremote.loader.LaunchGate
import dev.leonidaremote.loader.LoaderCoordinator
import dev.leonidaremote.loader.LoaderOutcome
import dev.leonidaremote.loader.ManagedPayload
import dev.leonidaremote.loader.PinnedAsset
import dev.leonidaremote.loader.PlanAction
import dev.leonidaremote.loader.ProbeSnapshot
import dev.leonidaremote.loader.ReadOnlyDebugger
import dev.leonidaremote.loader.SetupObservation
import dev.leonidaremote.loader.UpdateKind
import dev.leonidaremote.loader.UpdateOffer
import dev.leonidaremote.loader.UploadMode
import dev.leonidaremote.loader.acceptPinnedDownload
import dev.leonidaremote.loader.approveHttpsUrl
import dev.leonidaremote.loader.buildInstallPlan
import dev.leonidaremote.loader.checkUpdates
import dev.leonidaremote.loader.evaluateChecklist
import dev.leonidaremote.loader.sha256Hex
import dev.leonidaremote.ui.LeonidaRoot
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKeys
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.TimeUnit

class LeonidaApp : Application()

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: android.os.Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        setContent {
            val model: AppModel = viewModel()
            LeonidaRoot(model)
        }
    }
}

enum class Tab { SETUP, DASHBOARD, PAYLOADS, MODS, UPDATES, RESEARCH, SETTINGS }

data class PhoneFile(val name: String, val size: Long, val sha256: String, val file: File)

data class AppUi(
    val tab: Tab = Tab.SETUP,
    val host: String = "",
    val hostConfirmed: Boolean = false,
    val simulator: Boolean = true,
    val managerPort: Int = 8084,
    val loaderPort: Int = 9021,
    val residence: ElfResidence = ElfResidence.PS5_STORAGE,
    val busy: Boolean = false,
    val banner: String = "Enter the PS5 address on your own LAN. Nothing is contacted until you confirm it.",
    val probe: ProbeSnapshot? = null,
    val debugger: DebuggerSnapshot? = null,
    val loaderOpen: Boolean? = null,
    val checklist: List<ComponentStatus> = emptyList(),
    val plan: InstallPlan? = null,
    val payloads: List<ManagedPayload> = emptyList(),
    val selectedIdentity: String? = null,
    val phoneLeonida: PhoneFile? = null,
    val phoneDebugger: PhoneFile? = null,
    val progress: String? = null,
    val ps5debugAck: Boolean = false,
    val storyReady: Boolean = false,
    val patchAck: Boolean = false,
    val menuInUse: Boolean = false,
    val storeElfldr: Boolean = false,
    val planConfirmed: Boolean = false,
    val offers: List<UpdateOffer> = emptyList(),
    val modState: Map<String, Boolean> = emptyMap(),
    val modBanner: String = "Demo mode. These switches stay on this phone.",
    val bridgeToken: String = "",
    val bridgeBase: String = "",
    val quickSlots: List<String> = listOf("player.god", "player.never_wanted", "vehicle.repair", "world.teleport_waypoint"),
    val favorites: Set<String> = emptySet(),
    val query: String = "",
    val phoneResendAck: Boolean = false,
    val sawPhoneBytes: Boolean = false,
    val haptics: Boolean = true,
)

class AppModel(app: Application) : AndroidViewModel(app) {
    private val prefs = securePrefs(app)
    private val http = newBridgeClient()
    private val bridge = HttpBridgeApi(http)
    private val simulator = SimulatorEngine()
    private val coordinator = LoaderCoordinator(
        api = dev.leonidaremote.loader.HttpManagerApi(http),
        direct = dev.leonidaremote.loader.SocketDirectSender(),
        gate = { gate() },
        simulator = { _ui.value.simulator },
    )
    private val debuggerClient = ReadOnlyDebugger()
    private val _ui = MutableStateFlow(load())
    val ui: StateFlow<AppUi> = _ui
    val research = ResearchHub(
        app,
        viewModelScope,
        simulator = { _ui.value.simulator },
        host = { _ui.value.host },
        hostConfirmed = { _ui.value.hostConfirmed },
    )
    private var work: Job? = null

    private fun load(): AppUi = AppUi(
        host = prefs.getString("host", "") ?: "",
        simulator = prefs.getBoolean("simulator", true),
        managerPort = prefs.getInt("managerPort", 8084),
        loaderPort = prefs.getInt("loaderPort", 9021),
        residence = if (prefs.getString("residence", "ps5") == "phone") ElfResidence.PHONE_STORAGE else ElfResidence.PS5_STORAGE,
        selectedIdentity = prefs.getString("slot", null),
        tab = if (prefs.getBoolean("wizardDone", false)) Tab.DASHBOARD else Tab.SETUP,
        bridgeToken = prefs.getString("token", "") ?: "",
        favorites = prefs.getStringSet("favorites", emptySet()) ?: emptySet(),
        haptics = prefs.getBoolean("haptics", true),
    )

    private fun edit(block: (AppUi) -> AppUi) {
        _ui.value = block(_ui.value)
    }

    private fun gate() = LaunchGate(_ui.value.ps5debugAck, _ui.value.storyReady, _ui.value.patchAck)

    fun setHost(value: String) = edit { it.copy(host = value.trim(), hostConfirmed = false) }
    fun setToken(value: String) = edit { it.copy(bridgeToken = value.trim()) }
    fun setQuery(value: String) = edit { it.copy(query = value) }
    fun setTab(tab: Tab) = edit { it.copy(tab = tab) }
    fun setSimulator(on: Boolean) {
        edit { it.copy(simulator = on, modBanner = if (on) "Demo mode. These switches stay on this phone." else "LAN mode. A switch still waits for confirmation before anything changes.") }
        prefs.edit().putBoolean("simulator", on).apply()
    }
    fun setResidence(value: ElfResidence) {
        edit { it.copy(residence = value) }
        prefs.edit().putString("residence", if (value == ElfResidence.PHONE_STORAGE) "phone" else "ps5").apply()
    }
    fun setStory(on: Boolean) = edit { it.copy(storyReady = on, menuInUse = on || it.menuInUse) }
    fun setDebugAck(on: Boolean) = edit { it.copy(ps5debugAck = on) }
    fun setPatchAck(on: Boolean) = edit { it.copy(patchAck = on) }
    fun setMenuInUse(on: Boolean) = edit { it.copy(menuInUse = on) }
    fun setStoreElfldr(on: Boolean) = edit { it.copy(storeElfldr = on) }
    fun setPlanConfirmed(on: Boolean) = edit { it.copy(planConfirmed = on) }
    fun setPhoneResendAck(on: Boolean) = edit { it.copy(phoneResendAck = on) }
    fun setHaptics(on: Boolean) {
        edit { it.copy(haptics = on) }
        prefs.edit().putBoolean("haptics", on).apply()
    }
    fun setManagerPort(raw: String) {
        val port = raw.toIntOrNull() ?: return
        if (port !in 1..65535) return
        edit { it.copy(managerPort = port) }
        prefs.edit().putInt("managerPort", port).apply()
    }
    fun setLoaderPort(raw: String) {
        val port = raw.toIntOrNull() ?: return
        if (port !in 1..65535) return
        edit { it.copy(loaderPort = port) }
        prefs.edit().putInt("loaderPort", port).apply()
    }
    fun cancelTransfer() {
        work?.cancel()
        edit {
            it.copy(
                busy = false,
                progress = null,
                banner = "Cancelled. A partial transfer was not retried and nothing was launched.",
            )
        }
    }
    fun toggleFavorite(id: String) {
        val next = _ui.value.favorites.toMutableSet().apply { if (!add(id)) remove(id) }
        edit { it.copy(favorites = next) }
        prefs.edit().putStringSet("favorites", next).apply()
    }

    fun confirmAndProbe() {
        val host = _ui.value.host
        if (host.isBlank()) {
            edit { it.copy(banner = "Enter the console address first. Nothing was contacted.") }
            return
        }
        edit { it.copy(hostConfirmed = true, busy = true, banner = "Probing $host. Leonida is not being launched.") }
        work = viewModelScope.launch {
            val result = withContext(Dispatchers.IO) { probe(host) }
            edit {
                it.copy(
                    busy = false,
                    probe = result.probe,
                    debugger = result.debugger,
                    loaderOpen = result.loaderOpen,
                    checklist = result.checklist,
                    payloads = result.payloads,
                    plan = result.plan,
                    banner = result.banner,
                    selectedIdentity = it.selectedIdentity?.takeIf { id -> result.payloads.any { p -> p.launchIdentity == id } },
                )
            }
            prefs.edit().putString("host", host).apply()
        }
    }

    private data class ProbeBundle(
        val probe: ProbeSnapshot?,
        val debugger: DebuggerSnapshot?,
        val loaderOpen: Boolean?,
        val checklist: List<ComponentStatus>,
        val payloads: List<ManagedPayload>,
        val plan: InstallPlan?,
        val banner: String,
    )

    private fun probe(host: String): ProbeBundle {
        if (_ui.value.simulator) {
            val checklist = evaluateChecklist(
                SetupObservation(false, null, null, null, null, null, null, emptyList()),
            )
            return ProbeBundle(null, null, null, checklist, emptyList(), null, "Simulator is on. Probes and payloads stay off the network.")
        }
        val snap = kotlinx.coroutines.runBlocking { coordinator.probe(host, _ui.value.managerPort) }
        val inventory = if (snap.detected) {
            val listed = kotlinx.coroutines.runBlocking { coordinator.listStored(host, _ui.value.managerPort) }
            (listed as? LoaderCoordinator.Listed)?.inventory
        } else null
        val loaderOpen = tcpOpen(host, _ui.value.loaderPort)
        val debugger = runCatching { debuggerClient.query(host) }.getOrNull()
        val processes = if (snap.detected) fetchProcesses(host) else emptyList()
        val checklist = evaluateChecklist(
            SetupObservation(
                managerDetected = snap.detected,
                managerVersion = snap.version,
                managerApiLevel = snap.apiLevel,
                managerApiEnabled = snap.apiEnabled,
                inventory = inventory,
                loaderTcpAccepted = loaderOpen,
                debugger = debugger,
                processes = processes,
            ),
        )
        val plan = buildInstallPlan(checklist, _ui.value.storeElfldr, _ui.value.phoneLeonida != null)
        return ProbeBundle(snap, debugger, loaderOpen, checklist, inventory?.items.orEmpty(), plan, snap.detail)
    }

    private fun fetchProcesses(host: String): List<dev.leonidaremote.loader.RunningProcess> = try {
        val req = Request.Builder().url("http://$host:${_ui.value.managerPort}/processes_list").build()
        http.newCall(req).execute().use { response ->
            if (!response.isSuccessful) emptyList() else dev.leonidaremote.loader.parseProcessList(response.body?.string().orEmpty())
        }
    } catch (_: Exception) {
        emptyList()
    }

    private fun tcpOpen(host: String, port: Int): Boolean = try {
        Socket().use { socket ->
            socket.connect(InetSocketAddress(host, port), 2500)
            true
        }
    } catch (_: Exception) {
        false
    }

    fun importLeonida(uri: Uri) = import(uri, debugger = false)
    fun importDebugger(uri: Uri) = import(uri, debugger = true)

    private fun import(uri: Uri, debugger: Boolean) {
        viewModelScope.launch {
            val file = withContext(Dispatchers.IO) { copyImport(uri) } ?: return@launch
            edit {
                if (debugger) it.copy(phoneDebugger = file, banner = "Imported ${file.name}. SHA-256 ${file.sha256}. It has not been sent.")
                else it.copy(phoneLeonida = file, banner = "Imported ${file.name}. SHA-256 ${file.sha256}. Leonida was not launched.")
            }
            rebuildPlan()
        }
    }

    private fun copyImport(uri: Uri): PhoneFile? {
        return try {
            val resolver = getApplication<Application>().contentResolver
            val name = resolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            } ?: "import.elf"
            val safe = dev.leonidaremote.loader.safeElfFilename(name) ?: return null
            val dir = File(getApplication<Application>().filesDir, "imports").apply { mkdirs() }
            val dest = File(dir, safe)
            resolver.openInputStream(uri)?.use { input -> dest.outputStream().use { input.copyTo(it) } } ?: return null
            val bytes = dest.readBytes()
            PhoneFile(safe, dest.length(), sha256Hex(bytes), dest)
        } catch (_: Exception) {
            null
        }
    }

    private fun rebuildPlan() {
        val ui = _ui.value
        if (ui.checklist.isEmpty()) return
        edit { it.copy(plan = buildInstallPlan(it.checklist, it.storeElfldr, it.phoneLeonida != null)) }
    }

    fun runConfirmedPlan() {
        val ui = _ui.value
        val plan = ui.plan
        if (plan == null) {
            edit { it.copy(banner = "Probe the console before installing anything.") }
            return
        }
        if (!ui.planConfirmed) {
            edit { it.copy(banner = "Confirm the install plan first. Nothing was transferred.") }
            return
        }
        if (ui.simulator) {
            edit { it.copy(banner = "Simulator mode does not download or upload payloads.") }
            return
        }
        work = viewModelScope.launch {
            edit { it.copy(busy = true) }
            val notes = mutableListOf<String>()
            for (step in plan.steps) {
                if (!coroutineContext.isActive) return@launch
                when (step.action) {
                    PlanAction.DOWNLOAD_AND_UPLOAD -> {
                        val asset = step.asset ?: continue
                        notes += transferPinned(ui.host, asset, UploadMode.NEW)
                    }
                    PlanAction.IMPORT -> {
                        val phone = ui.phoneLeonida
                        if (phone == null) notes += "Leonida import is still required. Nothing was downloaded."
                        else notes += uploadFile(ui.host, phone, UploadMode.NEW)
                    }
                    PlanAction.KEEP, PlanAction.BLOCKED -> Unit
                }
            }
            val failed = notes.any { note ->
                note.contains("Nothing was") || note.contains("Refused") || note.contains("Could not") ||
                    note.contains("did not") || note.contains("not assume")
            }
            edit {
                it.copy(
                    busy = false,
                    progress = null,
                    banner = if (notes.isEmpty()) "Plan finished. Existing files were kept. Nothing was launched." else notes.joinToString(" "),
                    tab = if (failed) Tab.SETUP else it.tab,
                )
            }
            if (!failed) prefs.edit().putBoolean("wizardDone", true).apply()
            confirmAndProbe()
        }
    }

    private suspend fun transferPinned(host: String, asset: PinnedAsset, mode: UploadMode): String = withContext(Dispatchers.IO) {
        val approved = approveHttpsUrl(asset.httpsUrl)
            ?: return@withContext "Refused ${asset.filename}: the URL is not a pinned GitHub release."
        val fetched = try {
            val client = OkHttpClient.Builder().followRedirects(false).followSslRedirects(false).callTimeout(60, TimeUnit.SECONDS).build()
            client.newCall(Request.Builder().url(approved.url).build()).execute().use { response ->
                val body = response.body?.bytes() ?: ByteArray(0)
                dev.leonidaremote.loader.FetchedBody(response.code, approved.url, body)
            }
        } catch (e: Exception) {
            return@withContext "Could not download ${asset.filename}. ${e.message}. Nothing was uploaded."
        }
        when (val accepted = acceptPinnedDownload(asset, fetched)) {
            is DownloadResult.Rejected -> accepted.reason
            is DownloadResult.Ready -> uploadBytes(host, accepted.filename, accepted.bytes, mode, accepted.sha256, published = true)
        }
    }

    private suspend fun uploadFile(host: String, phone: PhoneFile, mode: UploadMode): String =
        uploadBytes(host, phone.name, phone.file.readBytes(), mode, phone.sha256, published = false)

    private suspend fun uploadBytes(
        host: String,
        name: String,
        bytes: ByteArray,
        mode: UploadMode,
        hash: String,
        published: Boolean,
    ): String {
        val slots = _ui.value.payloads.mapNotNull { it.slot }.toSet()
        val outcome = coordinator.upload(host, _ui.value.managerPort, name, ByteSource.of(bytes), mode, slots) { sent, total ->
            edit { it.copy(progress = "Uploading $name $sent / $total") }
        }
        val hashNote = if (published) {
            " Published SHA-256 matched the pinned release digest."
        } else {
            " Local SHA-256 $hash was calculated on this phone and is not an independently published checksum."
        }
        val text = outcome.first.detail + hashNote
        val uploaded = outcome.first as? LoaderOutcome.Uploaded
        val slot = uploaded?.verifiedSlot
        if (slot != null) {
            prefs.edit().putString("slot", slot).apply()
            edit { it.copy(selectedIdentity = slot) }
        }
        return text
    }

    fun selectPayload(identity: String) {
        edit { it.copy(selectedIdentity = identity) }
        prefs.edit().putString("slot", identity).apply()
    }

    fun launchDebugger() = launchStored(ComponentId.PS5DEBUG_NG, leonida = false)
    fun launchLeonida() = launchStored(ComponentId.LEONIDA_LOADER, leonida = true)

    private fun launchStored(id: ComponentId, leonida: Boolean) {
        val ui = _ui.value
        if (ui.simulator) {
            edit { it.copy(banner = "Simulator mode does not transmit payloads. Nothing was sent.") }
            return
        }
        val matches = ui.payloads.filter { it.launchIdentity != null && dev.leonidaremote.loader.matchPayload(id, it) }
        val selected = matches.firstOrNull { it.launchIdentity == ui.selectedIdentity }
        val payload = when {
            selected != null -> selected
            matches.size == 1 -> matches.single()
            else -> null
        }
        if (ui.residence == ElfResidence.PHONE_STORAGE) {
            val phone = if (leonida) ui.phoneLeonida else ui.phoneDebugger
            if (phone == null) {
                edit { it.copy(banner = "Import a file before using phone transmission. Nothing was sent.") }
                return
            }
            work = viewModelScope.launch {
                val outcome = withContext(Dispatchers.IO) {
                    val source = ByteSource.of(phone.file.readBytes())
                    val progress: (Long, Long) -> Unit = { sent, total ->
                        edit { it.copy(progress = "Sending ${phone.name} $sent / $total") }
                    }
                    if (leonida) {
                        coordinator.sendPhoneElf(ui.host, ui.loaderPort, source, true, ui.phoneResendAck, progress)
                    } else {
                        coordinator.sendDebuggerElf(ui.host, ui.loaderPort, source, true, ui.phoneResendAck, progress)
                    }
                }
                val wrote = outcome is LoaderOutcome.BytesDelivered ||
                    (outcome is LoaderOutcome.Interrupted && outcome.bytesSent > 0L)
                edit {
                    it.copy(
                        banner = outcome.detail,
                        progress = null,
                        sawPhoneBytes = it.sawPhoneBytes || wrote,
                        phoneResendAck = if (wrote) false else it.phoneResendAck,
                    )
                }
            }
            return
        }
        if (matches.size > 1 && payload == null) {
            edit { it.copy(banner = "More than one stored file matches. Select the Payload Manager identity. Nothing was sent.") }
            return
        }
        if (payload?.launchIdentity == null) {
            edit { it.copy(banner = "No stored ${id.name} identity was returned by Payload Manager. Nothing was sent.") }
            return
        }
        work = viewModelScope.launch {
            val outcome = withContext(Dispatchers.IO) {
                coordinator.launchStored(
                    ui.host,
                    ui.managerPort,
                    payload,
                    explicitConfirm = true,
                    apiLevel = ui.probe?.apiLevel,
                    apiEnabled = ui.probe?.apiEnabled,
                    requireStoryMode = leonida,
                )
            }
            edit { it.copy(banner = outcome.detail, progress = null) }
        }
    }

    fun refreshUpdates() {
        edit { it.copy(offers = checkUpdates(it.checklist, it.menuInUse || it.storyReady), banner = if (it.menuInUse || it.storyReady) "Updates stay off while story mode or the menu is marked in use." else "Update check compared installed versions with pinned releases. Nothing was downloaded.") }
    }

    fun applyOffer(offer: UpdateOffer) {
        val ui = _ui.value
        if (ui.menuInUse || ui.storyReady) {
            edit { it.copy(banner = "The menu is marked in use. The update was not downloaded or launched.") }
            return
        }
        if (offer.kind == UpdateKind.ALREADY_PINNED || offer.kind == UpdateKind.NEWER_THAN_PIN) {
            edit { it.copy(banner = offer.detail) }
            return
        }
        work = viewModelScope.launch {
            edit { it.copy(busy = true) }
            val mode = if (offer.kind == UpdateKind.ROLLBACK) UploadMode.KEEP_BOTH else UploadMode.NEW
            val note = transferPinned(ui.host, offer.available, mode)
            edit { it.copy(busy = false, progress = null, banner = note + " It was not launched.") }
        }
    }

    fun activateMod(mod: ModDefinition) {
        viewModelScope.launch {
            val ui = _ui.value
            if (!mod.onWire) {
                if (ui.simulator && mod.kind == dev.leonidaremote.bridge.ModKind.TOGGLE) {
                    val next = ui.modState[mod.id] != true
                    buzz()
                    edit {
                        it.copy(
                            modState = it.modState + (mod.id to next),
                            modBanner = "Phone demo only. Nothing was sent.",
                        )
                    }
                } else if (ui.simulator) {
                    buzz()
                    edit { it.copy(modBanner = "Phone demo only. Nothing was sent.") }
                } else {
                    edit { it.copy(modBanner = "This control is not on the bridge list. Nothing was sent.") }
                }
                return@launch
            }
            if (ui.simulator || ui.bridgeToken.isBlank() || ui.host.isBlank()) {
                val current = simulator.status().state[mod.id]
                val status = simulator.execute(
                    CommandEnvelope(mod.id, if (mod.kind == dev.leonidaremote.bridge.ModKind.TOGGLE) current != true else null),
                )
                buzz()
                edit { it.copy(modState = mergedModState(it.modState, status.state), modBanner = bridgeMessage(status, true)) }
                return@launch
            }
            val body = if (mod.kind == dev.leonidaremote.bridge.ModKind.TOGGLE) {
                val codec = dev.leonidaremote.bridge.ProtocolCodec()
                codec.encodeCommand(CommandEnvelope(mod.id, ui.modState[mod.id] != true))
            } else {
                dev.leonidaremote.bridge.ProtocolCodec().encodeCommand(CommandEnvelope(mod.id))
            }
            val call = withContext(Dispatchers.IO) {
                bridge.command("http://${ui.host}:8765", ui.bridgeToken, body)
            }
            when (call) {
                is dev.leonidaremote.bridge.BridgeCall.Confirmed -> {
                    buzz()
                    edit { it.copy(modState = mergedModState(it.modState, call.status.state), modBanner = bridgeMessage(call.status, false)) }
                }
                is dev.leonidaremote.bridge.BridgeCall.Rejected -> edit {
                    it.copy(modBanner = "Bridge rejected the command (HTTP ${call.code}). ${call.message} State was not changed.")
                }
                is dev.leonidaremote.bridge.BridgeCall.Transport -> edit {
                    it.copy(modBanner = "No confirmation. The control was not changed. ${call.message}")
                }
            }
        }
    }

    fun refreshBridge() {
        val ui = _ui.value
        if (ui.simulator || ui.bridgeToken.isBlank()) {
            edit {
                it.copy(
                    modState = mergedModState(it.modState, simulator.status().state),
                    modBanner = bridgeMessage(simulator.status(), true),
                )
            }
            return
        }
        viewModelScope.launch {
            val call = withContext(Dispatchers.IO) { bridge.status("http://${ui.host}:8765", ui.bridgeToken) }
            when (call) {
                is dev.leonidaremote.bridge.BridgeCall.Confirmed -> edit {
                    it.copy(modState = mergedModState(it.modState, call.status.state), modBanner = bridgeMessage(call.status, false))
                }
                is dev.leonidaremote.bridge.BridgeCall.Rejected -> edit { it.copy(modBanner = "Status rejected (HTTP ${call.code}). ${call.message}") }
                is dev.leonidaremote.bridge.BridgeCall.Transport -> edit { it.copy(modBanner = "Bridge did not answer. ${call.message}") }
            }
        }
    }

    private fun buzz() {
        if (!_ui.value.haptics) return
        val vibrator = getApplication<Application>().getSystemService(Vibrator::class.java) ?: return
        if (Build.VERSION.SDK_INT >= 29) vibrator.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_CLICK))
        else vibrator.vibrate(VibrationEffect.createOneShot(20, 80))
    }

    fun mods(): List<ModDefinition> = Catalog.all
}

private fun mergedModState(current: Map<String, Boolean>, wire: Map<String, Boolean>): Map<String, Boolean> {
    val local = current.filterKeys { id -> Catalog.find(id)?.onWire != true }
    return wire + local
}

private fun securePrefs(app: Application): SharedPreferences = try {
    val master = MasterKeys.getOrCreate(MasterKeys.AES256_GCM_SPEC)
    EncryptedSharedPreferences.create(
        "leonida-secure",
        master,
        app,
        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
    )
} catch (_: Exception) {
    app.getSharedPreferences("leonida", android.content.Context.MODE_PRIVATE)
}
