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
import dev.leonidaremote.research.ReleaseInstallation
import dev.leonidaremote.research.SupportedRelease
import dev.leonidaremote.bridge.Catalog
import dev.leonidaremote.bridge.CommandEnvelope
import dev.leonidaremote.bridge.HttpBridgeApi
import dev.leonidaremote.bridge.ModDefinition
import dev.leonidaremote.bridge.bridgeMessage
import dev.leonidaremote.bridge.newBridgeClient
import dev.leonidaremote.loader.ByteSource
import dev.leonidaremote.loader.ComponentId
import dev.leonidaremote.loader.ComponentStatus
import dev.leonidaremote.loader.DebuggerSnapshot
import dev.leonidaremote.loader.DownloadResult
import dev.leonidaremote.loader.ElfResidence
import dev.leonidaremote.loader.InstallPlan
import dev.leonidaremote.loader.InstallationReport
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
import dev.leonidaremote.loader.installationReport
import dev.leonidaremote.loader.sha256Hex
import dev.leonidaremote.ui.LeonidaRoot
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKeys
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.collect
import dev.leonidaremote.loader.decideStartup
import dev.leonidaremote.loader.lanRefusal
import dev.leonidaremote.loader.matchPayload
import dev.leonidaremote.loader.StartupAction
import dev.leonidaremote.loader.StartupInput
import dev.leonidaremote.research.LeonidaBuild
import dev.leonidaremote.research.MenuDiagnostics
import dev.leonidaremote.research.SocketPipe
import dev.leonidaremote.research.classifyReadiness
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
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
    private val incomingPayload = MutableStateFlow<Uri?>(null)
    private val incomingInvitation = MutableStateFlow<String?>(null)
    private val incomingCommunity = MutableStateFlow<Uri?>(null)

    @Suppress("DEPRECATION")
    private fun acceptShare(intent: android.content.Intent?) {
        if (intent?.action == android.content.Intent.ACTION_VIEW && intent.data?.scheme == "leonidaremote") {
            incomingInvitation.value = intent.dataString?.take(1024)
            setIntent(android.content.Intent(this, MainActivity::class.java))
            return
        }
        val stream = when (intent?.action) {
            android.content.Intent.ACTION_SEND -> intent.getParcelableExtra<Uri>(android.content.Intent.EXTRA_STREAM)
            android.content.Intent.ACTION_VIEW -> intent.data
            else -> null
        }
        if (stream?.scheme == "content" && communityXmlShare(intent, stream)) {
            incomingCommunity.value = stream
            setIntent(android.content.Intent(this, MainActivity::class.java))
            return
        }
        if (intent?.action != android.content.Intent.ACTION_SEND) return
        if (stream?.scheme == "content") incomingPayload.value = stream
        // Do not replay the external intent after rotation or returning to the app.
        setIntent(android.content.Intent(this, MainActivity::class.java))
    }

    private fun communityXmlShare(intent: android.content.Intent?, uri: Uri): Boolean {
        val type = intent?.type?.substringBefore(';')?.lowercase()
        if (type == "text/xml" || type == "application/xml") return true
        if (type == "application/x-elf" || type == "application/x-executable") return false
        val name = runCatching {
            contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
        }.getOrNull()
        return name?.endsWith(".xml", ignoreCase = true) == true
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        acceptShare(intent)
    }
    override fun onCreate(savedInstanceState: android.os.Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) acceptShare(intent)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        setContent {
            val model: AppModel = viewModel()
            androidx.compose.runtime.LaunchedEffect(model) {
                incomingPayload.collect { uri ->
                    if (uri != null) {
                        model.queueSharedPayload(uri)
                        incomingPayload.value = null
                    }
                }
            }
            androidx.compose.runtime.LaunchedEffect(model) {
                incomingInvitation.collect { link ->
                    if (link != null) { model.openVice(link); incomingInvitation.value = null }
                }
            }
            androidx.compose.runtime.LaunchedEffect(model) {
                incomingCommunity.collect { uri ->
                    if (uri != null) { model.openSharedCommunity(uri); incomingCommunity.value = null }
                }
            }
            LeonidaRoot(model)
        }
    }
}

enum class Tab { SETUP, DASHBOARD, PAYLOADS, MODS, ONLINE, UPDATES, RESEARCH, SETTINGS }

data class PhoneFile(val name: String, val size: Long, val sha256: String, val file: File)

data class AppUi(
    val tab: Tab = Tab.SETUP,
    val host: String = "",
    val hostConfirmed: Boolean = false,
    val simulator: Boolean = false,
    val managerPort: Int = 8084,
    val loaderPort: Int = 9021,
    val residence: ElfResidence = ElfResidence.PS5_STORAGE,
    val busy: Boolean = false,
    val banner: String = "Connect your phone and PS5 to the same Wi-Fi network.",
    val probe: ProbeSnapshot? = null,
    val debugger: DebuggerSnapshot? = null,
    val loaderOpen: Boolean? = null,
    val checklist: List<ComponentStatus> = emptyList(),
    val plan: InstallPlan? = null,
    val payloads: List<ManagedPayload> = emptyList(),
    val selectedIdentity: String? = null,
    val phoneLeonida: PhoneFile? = null,
    val communityOpen: Boolean = false,
    val communityImport: android.net.Uri? = null,
    val communityImportRevision: Long = 0,
    val viceOpen: Boolean = false,
    val viceInvitation: String? = null,
    val viceInvitationRevision: Long = 0,
    val originalRelease: dev.leonidaremote.compatibility.VerifiedRelease? = null,
    val originalFile: File? = null,
    val originalImportMessage: String = "Import your original Leonida ZIP or ELF. Its version is detected automatically.",
    val runningMenuVersion: String? = null,
    val favoriteCatalogsByRelease: Map<String, Map<String, String>> = emptyMap(),
    val studioResourceMessage: String = "Import the original ZIP or ELF once. Nothing is sent to PS5.",
    val phoneDebugger: PhoneFile? = null,
    val progress: String? = null,
    val ps5debugAck: Boolean = false,
    val storyReady: Boolean = false,
    val patchAck: Boolean = false,
    val menuInUse: Boolean = false,
    val storeElfldr: Boolean = false,
    val planConfirmed: Boolean = false,
    val installMessage: String? = null,
    val offers: List<UpdateOffer> = emptyList(),
    val modState: Map<String, Boolean> = emptyMap(),
    val modBanner: String = "Remote controls are not yet available. You can browse the menu.",
    val bridgeToken: String = "",
    val bridgeBase: String = "",
    val quickSlots: List<String> = listOf("player.god", "player.never_wanted", "vehicle.repair", "world.teleport_waypoint"),
    val favorites: Set<String> = emptySet(),
    val query: String = "",
    val phoneResendAck: Boolean = false,
    val sawPhoneBytes: Boolean = false,
    val haptics: Boolean = true,
    val startupDetail: String = "Startup has not contacted the console.",
    val storyPrompt: Boolean = false,
    val uploadMessage: String? = null,
    val uploading: Boolean = false,
    val startupAction: StartupAction? = null,
    val managerOpen: Boolean = false,
    val configTransferBusy: Boolean = false,
    val releaseInstallerOpen: Boolean = false,
    val releaseReady: Boolean = false,
    val releaseVersion: String? = null,
    val releaseLoaderVersion: String? = null,
    val releaseFilename: String? = null,
    val releaseHasLanguage: Boolean = false,
    val releaseIgnored: List<String> = emptyList(),
    val releaseMessage: String = "Choose the original Leonida release ZIP.",
    val discovering: Boolean = false,
    val discoveredHosts: List<String> = emptyList(),
    val discoveryMessage: String? = null,
    val savedHosts: Set<String> = emptySet(),
    val recentUploads: List<String> = emptyList(),
    val sharedPayload: Uri? = null,
    val appUpdate: AppReleaseStatus = AppReleaseStatus(),
)

class AppModel(app: Application) : AndroidViewModel(app) {
    private val prefs = securePrefs(app)
    private val http = newBridgeClient()
    private val bridge = HttpBridgeApi(http)
    private val coordinator = LoaderCoordinator(
        api = dev.leonidaremote.loader.HttpManagerApi(dev.leonidaremote.loader.newManagerClient()),
        direct = dev.leonidaremote.loader.SocketDirectSender(),
        gate = { gate() },
        simulator = { _ui.value.simulator },
    )
    private val debuggerClient = ReadOnlyDebugger()
    private val _ui = MutableStateFlow(load())
    val ui: StateFlow<AppUi> = _ui
    private val debuggerLock = Any()
    val research = ResearchHub(
        app,
        viewModelScope,
        simulator = { _ui.value.simulator },
        host = { _ui.value.host },
        hostConfirmed = { _ui.value.hostConfirmed },
        debuggerLock = debuggerLock,
        canLiveGod = { !_ui.value.busy && !_ui.value.discovering && _ui.value.tab == Tab.MODS },
    )
    private var releasePackage: dev.leonidaremote.research.ReleaseZip? = null
    private var work: Job? = null
    private var startupJob: Job? = null
    private var storyPid: Int? = null
    private var heldLaunchPid: Int? = null
    private var launchHoldDetail: String? = null
    private var openedMods: Boolean = false
    private var movedForStory: Boolean = false
    @Volatile private var observedPid: Int? = null

    init {
        edit { it.copy(busy = true) }
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    runCatching {
                        dev.leonidaremote.compatibility.CompatibilityPackStore(
                            File(getApplication<Application>().filesDir, "compatibility-packs"), CompatibilityPackTrust.verifier()
                        ).active()?.profiles.orEmpty().let { dev.leonidaremote.compatibility.CompatibilityProfiles.useVerifiedPack(it) }
                    }
                    runCatching { ensurePhoneLeonida() }
                    restoreOriginalRelease()
                    val cacheName = prefs.getString("releaseCache", "verified-release.zip")
                    val cached = File(File(getApplication<Application>().filesDir, "imports"), cacheName?.takeIf { it.matches(Regex("[a-zA-Z0-9_.-]+")) } ?: "verified-release.zip")
                    if (cached.isFile && cached.length() <= 32L * 1024 * 1024) {
                        val pkg = runCatching { cached.inputStream().use { dev.leonidaremote.research.ReleaseZip.read(it) } }.getOrNull()
                        if (pkg != null) {
                            releasePackage = pkg
                            edit { it.copy(releaseReady = true, releaseVersion = pkg.profile.release, releaseLoaderVersion = pkg.profile.loaderVersion,
                                releaseFilename = pkg.filename, releaseHasLanguage = pkg.language != null,
                                releaseIgnored = prefs.getString("releaseIgnored", "")?.lineSequence()?.filter { it.isNotBlank() }?.toList().orEmpty(),
                                releaseMessage = "Saved release restored. Ready to install when connected.") }
                        }
                    }
                }
            } finally {
                edit { it.copy(busy = false) }
                if (_ui.value.hostConfirmed) beginStartup() else discoverPs5Internal(scanManager = false)
            }
        }
    }

    // Preserve the previous single-console settings only for its original host.
    private fun hostString(host: String, key: String, fallback: String? = null): String? {
        val scoped = "$key:$host"
        if (prefs.contains(scoped)) return prefs.getString(scoped, fallback)
        return if (prefs.getString("host", "") == host) prefs.getString(key, fallback) else fallback
    }
    private fun hostInt(host: String, key: String, fallback: Int): Int {
        val scoped = "$key:$host"
        if (prefs.contains(scoped)) return prefs.getInt(scoped, fallback)
        return if (prefs.getString("host", "") == host) prefs.getInt(key, fallback) else fallback
    }

    private fun load(): AppUi {
        val host = prefs.getString("host", "") ?: ""
        return AppUi(
        host = prefs.getString("host", "") ?: "",
        simulator = false,
        hostConfirmed = prefs.getString("host", "")?.let { lanRefusal(it, false) == null } == true,
        managerPort = hostInt(host, "managerPort", 8084),
        loaderPort = hostInt(host, "loaderPort", 9021),
        residence = if (hostString(host, "residence", "ps5") == "phone") ElfResidence.PHONE_STORAGE else ElfResidence.PS5_STORAGE,
        selectedIdentity = hostString(host, "slot"),
        tab = if (!prefs.getString("host", "").isNullOrBlank()) Tab.DASHBOARD else Tab.SETUP,
        bridgeToken = prefs.getString("token", "") ?: "",
        favorites = prefs.getStringSet("favorites", emptySet()) ?: emptySet(),
        haptics = prefs.getBoolean("haptics", true),
        savedHosts = (prefs.getStringSet("savedHosts", emptySet()) ?: emptySet()).toSet() + listOfNotNull(prefs.getString("host", null)?.takeIf { it.isNotBlank() }),
        recentUploads = recentFor(host),
        )
    }

    private fun edit(block: (AppUi) -> AppUi) {
        _ui.update(block)
    }

    private fun gate() = LaunchGate(_ui.value.ps5debugAck, _ui.value.storyReady, _ui.value.patchAck)

    fun discoverPs5() = discoverPs5Internal(scanManager = true)

    private fun discoverPs5Internal(scanManager: Boolean) {
        if (_ui.value.busy || _ui.value.discovering) return
        edit { it.copy(discovering = true, discoveredHosts = emptyList(), discoveryMessage = "Looking for your PS5…") }
        viewModelScope.launch {
            try {
                val hosts = withContext(Dispatchers.IO) {
                    synchronized(debuggerLock) {
                        val debuggerHosts = findPs5OnWifi()
                        if (debuggerHosts.isNotEmpty() || !scanManager) debuggerHosts
                        else {
                            edit { it.copy(discoveryMessage = "Looking for Payload Manager on your Wi-Fi…") }
                            ManagerLan.discover(getApplication<Application>(), _ui.value.managerPort)
                        }
                    }
                }
                edit {
                    it.copy(
                        discovering = false,
                        discoveredHosts = hosts,
                        discoveryMessage = when (hosts.size) {
                            0 -> if (scanManager) "No PS5 found. Start Payload Manager or ps5debug, then try again. Manual IP entry is also available." else "No debugger found. Tap Find my PS5 to look for Payload Manager."
                            1 -> "PS5 found. Tap Save and connect."
                            else -> "Multiple PS5 addresses found. Choose your console."
                        },
                    )
                }
                if (hosts.size == 1 && !_ui.value.hostConfirmed && !_ui.value.busy) setHost(hosts.single())
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                edit { it.copy(discovering = false, discoveryMessage = e.message ?: "Discovery failed. Try again or enter the IP manually.") }
            } finally {
                edit { it.copy(discovering = false) }
            }
        }
    }

    // Use only Wi-Fi's directly connected IPv4 network. No public-IP scans,
    // payload uploads, memory reads, or launch commands are performed here.
    private fun findPs5OnWifi(): List<String> {
        val cm = getApplication<Application>().getSystemService(android.net.ConnectivityManager::class.java)
            ?: throw IllegalStateException("Network information is unavailable.")
        val wifi = (listOfNotNull(cm.activeNetwork) + cm.allNetworks.toList()).distinct().firstOrNull {
            cm.getNetworkCapabilities(it)?.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI) == true
        } ?: throw IllegalStateException("Connect to your home Wi-Fi to find your PS5.")
        val link = cm.getLinkProperties(wifi)?.linkAddresses?.firstOrNull {
            it.address is java.net.Inet4Address && it.prefixLength in 1..30
        } ?: throw IllegalStateException("Wi-Fi has no usable IPv4 address.")
        val local = link.address as java.net.Inet4Address
        fun number(address: java.net.InetAddress): Long = address.address.fold(0L) { n, b -> (n shl 8) or (b.toLong() and 255) }
        val mask = (0xffffffffL shl (32 - link.prefixLength)) and 0xffffffffL
        val subnet = number(local) and mask
        val broadcast = subnet or (mask xor 0xffffffffL)
        val directed = java.net.InetAddress.getByAddress(ByteArray(4) { i -> (broadcast shr (24 - i * 8)).toByte() })
        val magic = byteArrayOf(0xAA.toByte(), 0xAA.toByte(), 0xFF.toByte(), 0xFF.toByte())
        val candidates = linkedSetOf<String>()
        java.net.DatagramSocket().use { socket ->
            wifi.bindSocket(socket)
            socket.broadcast = true
            socket.soTimeout = 250
            for (destination in listOf(directed, java.net.InetAddress.getByName("255.255.255.255")).distinct()) {
                runCatching { socket.send(java.net.DatagramPacket(magic, magic.size, destination, 1010)) }
            }
            val deadline = android.os.SystemClock.elapsedRealtime() + 1800
            while (android.os.SystemClock.elapsedRealtime() < deadline && candidates.size < 8) {
                val data = ByteArray(16)
                val packet = java.net.DatagramPacket(data, data.size)
                try {
                    socket.receive(packet)
                } catch (_: java.net.SocketTimeoutException) {
                    continue
                }
                val sender = packet.address
                val ip = sender.hostAddress ?: continue
                if (sender is java.net.Inet4Address && sender != local &&
                    (number(sender) and mask) == subnet &&
                    number(sender) != subnet && number(sender) != broadcast &&
                    dev.leonidaremote.loader.isPrivateLanHost(ip) &&
                    packet.length == magic.size && data.copyOf(packet.length).contentEquals(magic)) {
                    candidates.add(ip)
                }
            }
        }
        // An echo is only a candidate. Confirm the debugger's read-only
        // version response before showing it as a discovered address.
        return candidates.filter { ip ->
            runCatching {
                wifi.socketFactory.createSocket().use { socket ->
                    socket.connect(InetSocketAddress(ip, 744), 1200)
                    socket.soTimeout = 1500
                    socket.getOutputStream().write(dev.leonidaremote.loader.DebugCommands.packet(dev.leonidaremote.loader.DebugCommands.VERSION))
                    socket.getOutputStream().flush()
                    val input = java.io.DataInputStream(socket.getInputStream())
                    val length = Integer.reverseBytes(input.readInt())
                    if (length != 3) false else {
                        val version = ByteArray(length)
                        input.readFully(version)
                        version.contentEquals("1.3".toByteArray(Charsets.US_ASCII))
                    }
                }
            }.getOrDefault(false)
        }
    }

    private fun recentFor(host: String): List<String> =
        (prefs.getString("recentUploads:$host", "") ?: "").lineSequence().filter { it.isNotBlank() }.take(8).toList()

    fun forgetSavedHost(host: String) {
        if (_ui.value.busy || host == _ui.value.host) return
        val next = _ui.value.savedHosts - host
        prefs.edit().putStringSet("savedHosts", next).apply()
        edit { it.copy(savedHosts = next) }
    }

    fun queueSharedPayload(uri: Uri) {
        if (uri.scheme != "content" || _ui.value.busy) return
        edit { it.copy(sharedPayload = uri, tab = Tab.PAYLOADS, managerOpen = false, releaseInstallerOpen = false) }
    }

    fun discardSharedPayload() = edit { it.copy(sharedPayload = null) }

    fun uploadSharedPayload() {
        val current = _ui.value
        val uri = current.sharedPayload ?: return
        if (!current.hostConfirmed || current.busy || current.discovering) return
        if (!ManagerLan.onSubnet(getApplication<Application>(), current.host)) {
            edit { it.copy(uploadMessage = "Connect to your PS5 Wi-Fi first.") }
            return
        }
        discardSharedPayload()
        uploadSelectedElf(uri)
    }

    fun checkAppRelease() {
        if (_ui.value.appUpdate.checking) return
        edit { it.copy(appUpdate = AppReleaseStatus(checking = true, message = "Checking GitHub releases…")) }
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) { AppReleaseChecker.check(getApplication<Application>()) }
            edit { it.copy(appUpdate = result) }
        }
    }

    fun diagnosticReport(): String {
        val s = _ui.value
        return buildString {
            appendLine("LeonidaRemote diagnostic summary")
            appendLine("App: ${AppReleaseChecker.installedVersion(getApplication<Application>())}")
            appendLine("Android API: ${Build.VERSION.SDK_INT}")
            appendLine("Console address confirmed: ${s.hostConfirmed}")
            appendLine("Manager detected: ${s.probe?.detected}")
            appendLine("Manager version: ${s.probe?.version}")
            appendLine("Debugger reachable: ${s.debugger?.reachable}")
            appendLine("Debugger protocol: ${s.debugger?.protocolVersion}")
            appendLine("Debugger version: ${s.debugger?.productVersion}")
            appendLine("Game title: ${s.debugger?.foregroundTitle}")
            appendLine("Startup state: ${s.startupAction ?: "UNKNOWN"}")
            appendLine("Stored payload count: ${s.payloads.size}")
            appendLine("Transfer in progress: ${s.uploading}")
            appendLine("No IP addresses, tokens, file contents, or raw logs included.")
        }
    }

    fun setHost(value: String) {
        if (_ui.value.busy || research.ui.value.busy || value.trim() == _ui.value.host) return
        val old = _ui.value
        research.clearLiveGod()
        research.clearLiveSettings()
        if (old.hostConfirmed) persistConsoleSettings(old)
        startupJob?.cancel()
        startupJob = null
        observedPid = null
        openedMods = false
        movedForStory = false
        heldLaunchPid = null
        launchHoldDetail = null
        storyPid = null
        edit {
            it.copy(
                host = value.trim(),
                hostConfirmed = false,
                recentUploads = recentFor(value.trim()),
                managerPort = hostInt(value.trim(), "managerPort", 8084),
                loaderPort = hostInt(value.trim(), "loaderPort", 9021),
                residence = if (hostString(value.trim(), "residence", "ps5") == "phone") ElfResidence.PHONE_STORAGE else ElfResidence.PS5_STORAGE,
                bridgeToken = "",
                menuInUse = false,
                runningMenuVersion = null,
                phoneResendAck = false,
                sawPhoneBytes = false,
                uploadMessage = null,
                probe = null,
                debugger = null,
                loaderOpen = null,
                checklist = emptyList(),
                plan = null,
                payloads = emptyList(),
                selectedIdentity = hostString(value.trim(), "slot"),
                planConfirmed = false,
                ps5debugAck = false,
                storyReady = false,
                patchAck = false,
                storyPrompt = false,
                startupAction = null,
                startupDetail = "Startup has not contacted the console.",
                modState = emptyMap(),
                modBanner = "Remote controls are not yet available. You can browse the menu.",
                banner = "Save and connect to confirm the new IP address.",
            )
        }
    }
    fun setToken(value: String) = edit { it.copy(bridgeToken = value.trim()) }
    fun setQuery(value: String) = edit { it.copy(query = value) }
    fun beginConfigTransfer(): Boolean {
        val current = _ui.value
        if (current.busy || current.discovering || research.ui.value.busy || !current.hostConfirmed) return false
        edit { it.copy(busy = true, configTransferBusy = true) }
        return true
    }

    fun endConfigTransfer() {
        if (_ui.value.configTransferBusy) edit { it.copy(busy = false, configTransferBusy = false) }
    }

    fun openReleaseInstaller() {
        if (_ui.value.busy || _ui.value.discovering) return
        edit { it.copy(tab = Tab.PAYLOADS, managerOpen = false, releaseInstallerOpen = true) }
    }

    fun closeReleaseInstaller() = setTab(Tab.PAYLOADS)

    fun inspectReleaseZip(uri: Uri) {
        if (_ui.value.busy || !_ui.value.releaseInstallerOpen) return
        releasePackage = null
        edit { it.copy(busy = true, configTransferBusy = true, releaseReady = false,
            releaseVersion = null, releaseLoaderVersion = null, releaseFilename = null,
            releaseHasLanguage = false, releaseIgnored = emptyList(), releaseMessage = "Checking ZIP contents…") }
        viewModelScope.launch {
            try {
                val pkg = withContext(Dispatchers.IO) {
                    val app = getApplication<Application>()
                    val input = app.contentResolver.openInputStream(uri) ?: error("Cannot open ZIP")
                    input.use { dev.leonidaremote.research.ReleaseZip.read(it) }
                }
                val phone = withContext(Dispatchers.IO) {
                    val dir = File(getApplication<Application>().filesDir, "imports").apply { mkdirs() }
                    val cache = File(dir, "release-${pkg.profile.loaderSha256}.zip")
                    val temporary = File.createTempFile("release-cache-", ".zip", dir)
                    try {
                        pkg.save(temporary.outputStream())
                        java.nio.file.Files.move(temporary.toPath(), cache.toPath(), java.nio.file.StandardCopyOption.ATOMIC_MOVE,
                            java.nio.file.StandardCopyOption.REPLACE_EXISTING)
                    } finally { temporary.delete() }
                    cache.inputStream().use { originalStore().import(it) }
                    prefs.edit().putString("releaseCache", cache.name).apply()
                    retainOriginalLoader(originalStore().current()!!.release)!!
                }
                prefs.edit().putString("phoneLeonida", phone.name)
                    .putString("releaseIgnored", pkg.ignored.joinToString("\n")).apply()
                releasePackage = pkg
                withContext(Dispatchers.IO) { restoreOriginalRelease() }
                edit { it.copy(releaseReady = true, releaseVersion = pkg.profile.release, releaseLoaderVersion = pkg.profile.loaderVersion,
                                releaseFilename = pkg.filename, releaseHasLanguage = pkg.language != null,
                    releaseIgnored = pkg.ignored, phoneLeonida = phone, planConfirmed = false,
                    releaseMessage = "Leonida ${pkg.profile.release} / Loader ${pkg.profile.loaderVersion} verified. " +
                        (if (pkg.exactOriginalArchive) "Exact original ZIP fingerprint confirmed. " else "Repacked ZIP: original loader and optional template verified. ") +
                        "${pkg.filename} saved on phone. Nothing sent to PS5.") }
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                edit { it.copy(releaseMessage = "ZIP rejected: ${e.message ?: "Cannot read archive"}") }
            } finally { endConfigTransfer() }
        }
    }

    fun installReleaseZip(language: Boolean, ftpPort: Int, gameClosed: Boolean,
        mode: UploadMode = UploadMode.KEEP_BOTH, replaceConfirmed: Boolean = false) {
        val pkg = releasePackage ?: return
        val current = _ui.value
        if (current.simulator || !current.releaseInstallerOpen || !current.releaseReady || !current.hostConfirmed ||
            !ManagerLan.onSubnet(getApplication<Application>(), current.host)) {
            edit { it.copy(releaseMessage = "Connect to your confirmed PS5 on home Wi-Fi first.") }
            return
        }
        if (language && (!gameClosed || pkg.language == null || ftpPort !in listOf(1337, 2121))) return
        if (!beginConfigTransfer()) return
        edit { it.copy(releaseMessage = "Checking stored payloads…", plan = null, planConfirmed = false) }
        viewModelScope.launch {
            var loaderNote = ""
            try {
                val result = storeLeonidaPackage(pkg, current, mode, replaceConfirmed) { sent, total ->
                    edit { it.copy(releaseMessage = "Uploading ${pkg.filename}: ${if (total > 0) sent * 100 / total else 0}%") }
                }
                loaderNote = result.detail
                val status = installationReport(listOf(loaderNote))
                if (status == InstallationReport.INCOMPLETE) {
                    edit { it.copy(releaseMessage = "Installation incomplete. $loaderNote") }
                    return@launch
                }
                val prefix = if (status == InstallationReport.UNVERIFIED) {
                    "Installation finished without content verification. "
                } else {
                    ""
                }
                if (_ui.value.host != current.host || !_ui.value.hostConfirmed) error("Console connection changed")
                selectStoredLeonida(current, result)
                edit { it.copy(releaseMessage = prefix + loaderNote) }
                if (language) {
                    edit { it.copy(releaseMessage = "$prefix$loaderNote Installing optional language template…") }
                    val note = withContext(Dispatchers.IO) {
                        ConsoleConfigFtp.installLanguageIfMissing(getApplication<Application>(), current.host, ftpPort, pkg.language!!, pkg.profile)
                    }
                    edit { it.copy(releaseMessage = "$prefix$loaderNote $note Config untouched. Nothing launched.") }
                } else {
                    edit { it.copy(releaseMessage = "$prefix$loaderNote Language skipped; config untouched. Nothing launched.") }
                }
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                edit { it.copy(releaseMessage = (if (loaderNote.isBlank()) "" else "$loaderNote ") +
                    "Install incomplete: ${e.message ?: "Transfer failed"}. Check console before retrying. Nothing launched by installer.") }
            } finally { endConfigTransfer() }
        }
    }

    private suspend fun storeLeonidaPackage(pkg: dev.leonidaremote.research.ReleaseZip, current: AppUi,
        mode: UploadMode, replaceConfirmed: Boolean, progress: (Long, Long) -> Unit): ReleaseInstallation.Result = withContext(Dispatchers.IO) {
        fun connected() = _ui.value.host == current.host && _ui.value.hostConfirmed && !_ui.value.simulator &&
            ManagerLan.onSubnet(getApplication<Application>(), current.host)
        require(connected()) { "Console connection changed" }
        ReleaseInstallation.install(pkg, current.selectedIdentity, list = {
            require(connected()) { "Console connection changed" }
            val listed = coordinator.listStored(current.host, current.managerPort)
            require(listed is LoaderCoordinator.Listed) { listed.detail }
            listed.inventory
        }, mode = mode, replaceConfirmed = replaceConfirmed, upload = { name, source, slots, replacement ->
            require(connected()) { "Console connection changed" }
            coordinator.uploadLeonida(current.host, current.managerPort, name, source, slots, replacement, progress)
        })
    }

    private fun selectStoredLeonida(current: AppUi, result: ReleaseInstallation.Result) {
        check(_ui.value.host == current.host && _ui.value.hostConfirmed) { "Console connection changed" }
        val selected = result.selected
        if (selected != null) prefs.edit().putString("slot:${current.host}", selected.launchIdentity)
            .putString("residence:${current.host}", "ps5").apply()
        edit { it.copy(payloads = result.inventory.items, selectedIdentity = selected?.launchIdentity,
            residence = if (selected != null) ElfResidence.PS5_STORAGE else it.residence) }
    }

    fun setTab(tab: Tab) {
        if (_ui.value.configTransferBusy) return
        val leavingManager = _ui.value.managerOpen
        edit { it.copy(tab = tab, managerOpen = false, releaseInstallerOpen = false, viceOpen = tab == Tab.ONLINE, viceInvitation = if (tab == Tab.ONLINE) it.viceInvitation else null, communityOpen = false) }
        if (leavingManager) refreshManagerInventory()
    }

    fun openManager() {
        if (_ui.value.busy || _ui.value.discovering) return
        edit { it.copy(tab = Tab.PAYLOADS, managerOpen = true, releaseInstallerOpen = false) }
    }

    fun closeManager() = setTab(Tab.PAYLOADS)

    fun refreshManagerInventory() {
        val current = _ui.value
        if (current.busy || current.discovering || !current.hostConfirmed) return
        edit { it.copy(busy = true, plan = null, planConfirmed = false, banner = "Refreshing stored payloads…") }
        work = viewModelScope.launch {
            try {
                val result = withContext(Dispatchers.IO) {
                    coordinator.listStored(current.host, current.managerPort)
                }
                edit {
                    if (it.host != current.host || !it.hostConfirmed) return@edit it
                    if (result is LoaderCoordinator.Listed) {
                        val items = result.inventory.items
                        it.copy(
                            payloads = items,
                            selectedIdentity = it.selectedIdentity?.takeIf { id -> items.any { item -> item.launchIdentity == id } },
                            banner = "Payload list refreshed.",
                        )
                    } else {
                        it.copy(payloads = emptyList(), selectedIdentity = null, banner = result.detail)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                edit { it.copy(payloads = emptyList(), selectedIdentity = null, banner = "Could not refresh stored payloads.") }
            } finally {
                edit { it.copy(busy = false) }
            }
        }
    }
    fun setSimulator(on: Boolean) {
        edit { it.copy(simulator = on, modBanner = if (on) "Demo mode. These switches stay on this phone." else "LAN mode. A switch still waits for confirmation before anything changes.", startupDetail = if (on) "Demo mode stays on this phone. Startup does not contact the PS5." else it.startupDetail) }
        prefs.edit().putBoolean("simulator", on).apply()
        if (on) startupJob?.cancel() else beginStartup()
    }
    private fun persistConsoleSettings(state: AppUi) {
        if (!state.hostConfirmed || state.host.isBlank()) return
        val host = state.host
        prefs.edit()
            .putInt("managerPort:$host", state.managerPort)
            .putInt("loaderPort:$host", state.loaderPort)
            .putString("residence:$host", if (state.residence == ElfResidence.PHONE_STORAGE) "phone" else "ps5")
            .putString("slot:$host", state.selectedIdentity ?: "")
            .apply()
    }

    fun setResidence(value: ElfResidence) {
        if (_ui.value.busy) return
        edit { it.copy(residence = value) }
        persistConsoleSettings(_ui.value)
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
        persistConsoleSettings(_ui.value)
    }
    fun setLoaderPort(raw: String) {
        val port = raw.toIntOrNull() ?: return
        if (port !in 1..65535) return
        edit { it.copy(loaderPort = port) }
        persistConsoleSettings(_ui.value)
    }
    fun cancelTransfer() {
        if (_ui.value.configTransferBusy) return
        work?.cancel()
        edit {
            it.copy(
                busy = false,
                progress = null,
                installMessage = it.installMessage?.let { "Installation cancelled. Check Payload Manager before retrying; nothing launched." },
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
        if (lanRefusal(host, false) != null && host.isNotBlank()) {
            edit { it.copy(banner = "Enter a valid private PS5 IP address.") }
            return
        }
        if (host.isBlank()) {
            edit { it.copy(banner = "Enter the console address first. Nothing was contacted.") }
            return
        }
        if (_ui.value.busy || _ui.value.discovering) return
        if (!ManagerLan.onSubnet(getApplication<Application>(), host)) {
            edit { it.copy(banner = "Connect to the same Wi-Fi network as your PS5 first.") }
            return
        }
        if (startupJob?.isActive == true && _ui.value.hostConfirmed) {
            edit { it.copy(banner = "Connection check in progress. See Dashboard for the latest status.", tab = Tab.DASHBOARD) }
            return
        }
        edit { it.copy(hostConfirmed = true, busy = true, banner = "Connecting to your PS5…") }
        work = viewModelScope.launch {
            try {
            val result = withContext(Dispatchers.IO) { synchronized(debuggerLock) { probe(host) } }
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
            val saved = (_ui.value.savedHosts + host).toSet()
            persistConsoleSettings(_ui.value)
            prefs.edit().putString("host", host).putStringSet("savedHosts", saved).apply()
            edit { it.copy(savedHosts = saved) }
            beginStartup()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                clearDisconnectedState()
                edit { it.copy(hostConfirmed = false, banner = "Connection check failed. Check your PS5 and try again.") }
            } finally {
                edit { it.copy(busy = false) }
            }
        }
    }

    fun confirmStartupOnce() {
        val pid = observedPid
        if (pid == null || pid <= 0 || !_ui.value.hostConfirmed || !_ui.value.storyPrompt) {
            edit { it.copy(startupDetail = "Story mode was not confirmed because the game process is not known. Nothing was launched.", storyPrompt = false) }
            return
        }
        storyPid = pid
        edit { it.copy(storyReady = true, patchAck = true, storyPrompt = false) }
    }

    fun beginStartup() {
        if (_ui.value.simulator || !_ui.value.hostConfirmed || startupJob?.isActive == true) return
        startupJob = viewModelScope.launch {
            while (isActive && !_ui.value.simulator && _ui.value.hostConfirmed) {
                // Research diagnostics own the debugger while this screen is open.
                if (_ui.value.busy || _ui.value.discovering || _ui.value.tab == Tab.PAYLOADS || _ui.value.tab == Tab.RESEARCH || research.ui.value.busy) {
                    delay(1_000)
                    continue
                }
                if (!ManagerLan.onSubnet(getApplication<Application>(), _ui.value.host)) {
                    clearDisconnectedState()
                    delay(3_000)
                    continue
                }
                val gathered = try {
                    withContext(Dispatchers.IO) { synchronized(debuggerLock) { gatherStartup() } }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    edit {
                        it.copy(
                            startupDetail = "Startup check failed (${e.message ?: "error"}). It will try again. Nothing was launched.",
                            startupAction = null,
                            storyPrompt = false,
                        )
                    }
                    delay(3_000)
                    continue
                }
                if (gathered.pid != null && storyPid != null && gathered.pid != storyPid) {
                    storyPid = null
                    heldLaunchPid = null
                    launchHoldDetail = null
                    edit { it.copy(storyReady = false, patchAck = false, storyPrompt = false) }
                    continue
                }
                if (!_ui.value.hostConfirmed || _ui.value.busy || _ui.value.discovering || _ui.value.tab == Tab.PAYLOADS || _ui.value.tab == Tab.RESEARCH || research.ui.value.busy) continue
                val action = gathered.decision.action
                val detail = if (action == StartupAction.WAIT_MENU && launchHoldDetail != null) {
                    launchHoldDetail!!
                } else {
                    gathered.decision.detail
                }
                val switchForStory = action == StartupAction.ASK_STORY && !movedForStory &&
                    _ui.value.tab != Tab.SETUP && _ui.value.tab != Tab.DASHBOARD
                if (switchForStory) movedForStory = true
                edit {
                    it.copy(
                        startupDetail = detail,
                        startupAction = action,
                        storyPrompt = action == StartupAction.ASK_STORY,
                        ps5debugAck = gathered.debuggerUp,
                        tab = if (switchForStory) Tab.DASHBOARD else it.tab,
                    )
                }
                when (action) {
                    StartupAction.LAUNCH -> {
                        val pid = gathered.pid ?: continue
                        val current = _ui.value
                        val refusal = legacyLaunchRefusal(current)
                        if (refusal != null) {
                            edit { it.copy(startupAction = StartupAction.WAIT_MENU, startupDetail = refusal) }
                            continue
                        }
                        if (storyPid != pid || !current.storyReady || !current.patchAck ||
                            !ManagerLan.onSubnet(getApplication<Application>(), current.host)) {
                            clearDisconnectedState()
                            continue
                        }
                        // Persist the attempt before transmission. A crash, timeout,
                        // or cancellation must not authorize another launch on reopen.
                        heldLaunchPid = pid
                        val recorded = prefs.edit().putInt("startupPid:${current.host.trim()}", pid).commit()
                        if (!recorded) {
                            launchHoldDetail = "Could not record the launch attempt. Nothing was sent."
                            edit { it.copy(startupAction = StartupAction.WAIT_MENU, startupDetail = launchHoldDetail!!) }
                            continue
                        }
                        edit { it.copy(busy = true, ps5debugAck = true) }
                        val deferred = async(Dispatchers.IO) { deliverLeonida(current.copy(ps5debugAck = true)) }
                        work = deferred
                        val outcome = try {
                            deferred.await()
                        } catch (e: CancellationException) {
                            if (!isActive) throw e
                            null
                        }
                        if (outcome == null) {
                            if (gathered.pid != null) heldLaunchPid = gathered.pid
                            val note = "Cancelled. Leonida will not be launched again for this game until it restarts."
                            launchHoldDetail = note
                            edit { it.copy(busy = false, progress = null, banner = note, startupDetail = note, storyPrompt = false) }
                        } else {
                            val sent = outcome is LoaderOutcome.RequestAccepted || outcome is LoaderOutcome.BytesDelivered
                            if (gathered.pid != null) {
                                heldLaunchPid = gathered.pid
                                if (sent) {
                                    prefs.edit().putString("startupHost", _ui.value.host.trim()).putInt("startupPid", gathered.pid)
                                        .putInt("startupPid:${_ui.value.host.trim()}", gathered.pid).apply()
                                }
                            }
                            if (!sent) launchHoldDetail = outcome.detail
                            edit { it.copy(busy = false, progress = null, banner = outcome.detail, startupDetail = outcome.detail, storyPrompt = false) }
                        }
                    }
                    StartupAction.READY -> {
                        edit { it.copy(menuInUse = true, banner = gathered.decision.detail, storyPrompt = false) }
                        if (!openedMods) {
                            openedMods = true
                            edit { it.copy(tab = Tab.MODS) }
                        }
                        // Once ready, avoid repeating expensive fingerprint/counter checks.
                        // Check only the foreground identity until the session or network changes.
                        while (isActive && _ui.value.hostConfirmed) {
                            delay(15_000)
                            val now = _ui.value
                            if (now.busy || now.discovering || now.tab == Tab.PAYLOADS || now.tab == Tab.RESEARCH || research.ui.value.busy) continue
                            val sameSession = withContext(Dispatchers.IO) {
                                if (!ManagerLan.onSubnet(getApplication<Application>(), now.host)) false
                                else synchronized(debuggerLock) {
                                    runCatching {
                                        SocketPipe(now.host, timeoutMs = 4000).use {
                                            val identity = MenuDiagnostics(it).foreground()
                                            identity.pid == gathered.pid && identity.title == LeonidaBuild.TITLE && identity.appVersion == LeonidaBuild.APP_VERSION
                                        }
                                    }.getOrDefault(false)
                                }
                            }
                            if (!sameSession) {
                                clearDisconnectedState()
                                break
                            }
                        }
                    }
                    StartupAction.OFFLINE -> break
                    else -> delay(5_000)
                }
                if (action == StartupAction.LAUNCH) delay(3_000)
            }
        }
    }

    private fun clearDisconnectedState() {
        observedPid = null
        storyPid = null
        // Preserve the held launch PID so a transient network loss never
        // authorizes a second launch into the same process.
        edit {
            it.copy(
                probe = null, debugger = null, loaderOpen = null,
                checklist = emptyList(), payloads = emptyList(), plan = null,
                storyReady = false, patchAck = false, ps5debugAck = false,
                storyPrompt = false, startupAction = StartupAction.WAIT_DEBUGGER,
                planConfirmed = false,
                startupDetail = "Waiting for your PS5 connection. Retrying automatically.",
                modState = emptyMap(),
            )
        }
    }

    @Synchronized
    private fun gatherStartup(): GatheredStartup {
        val ui = _ui.value
        ensurePhoneLeonida()
        val host = ui.host.trim()
        val offline = ui.simulator || !ui.hostConfirmed || lanRefusal(host, false) != null
        val bundle = if (offline) null else probe(host)
        if (bundle != null) {
            edit {
                if (it.host != host || !it.hostConfirmed) return@edit it
                it.copy(
                    hostConfirmed = true,
                    probe = bundle.probe,
                    debugger = bundle.debugger,
                    loaderOpen = bundle.loaderOpen,
                    checklist = bundle.checklist,
                    payloads = bundle.payloads,
                    plan = bundle.plan,
                )
            }
        }
        val current = _ui.value
        val debuggerUp = bundle?.debugger?.reachable == true && bundle.debugger.compatibleProtocol
        var pid: Int? = null
        var title: String? = null
        var version: String? = null
        var menuFailed = false
        var menuError: String? = null
        var menuIdentified = false
        var menuVersion: String? = null
        val hookReady = false
        if (debuggerUp) {
            val identity = runCatching { SocketPipe(host).use { MenuDiagnostics(it).foreground() } }.getOrNull()
            pid = identity?.pid?.takeIf { it > 0 }
            title = identity?.title
            version = identity?.appVersion
            if (title == LeonidaBuild.TITLE && version == LeonidaBuild.APP_VERSION) {
                val locate = runCatching { SocketPipe(host).use { MenuDiagnostics(it).locate() } }
                menuFailed = locate.isFailure
                menuError = locate.exceptionOrNull()?.let { "${it.javaClass.simpleName}: ${it.message.orEmpty()}" }
                val report = locate.getOrNull()
                menuIdentified = report?.status == "menu_identified"
                menuVersion = report?.menuVersion
                if (menuIdentified && menuVersion != null) observeOriginalVersion(menuVersion)
                else if (report != null) edit { it.copy(runningMenuVersion = null) }
                if (report != null && report.status !in listOf("menu_identified", "expected_code_mapping_missing")) {
                    menuFailed = true
                    menuError = report.status
                }
                // Legacy fingerprints are recognized solely to refuse duplicate launches.
                if (menuIdentified && !SupportedRelease.acceptsMenu(menuVersion) && menuVersion != "v0.5b") {
                    menuIdentified = false
                    menuFailed = true
                    menuError = "Leonida $menuVersion has no reviewed profile. Nothing was launched."
                }
            }
        }
        val matches = leonidaChoices(current)
        val remembered = prefs.getInt("startupPid:$host", -1).takeIf { it > 0 }
            ?: prefs.getInt("startupPid", -1).takeIf { it > 0 && prefs.getString("startupHost", null) == host }
        val decision = decideStartup(
            StartupInput(
                simulator = current.simulator,
                host = host,
                managerDetected = bundle?.probe?.detected == true,
                debuggerReachable = debuggerUp,
                foregroundPid = pid,
                foregroundTitle = title,
                foregroundVersion = version,
                menuCheckFailed = menuFailed,
                menuIdentified = menuIdentified,
                hookReady = hookReady,
                storyConfirmed = current.storyReady && current.patchAck && pid != null && storyPid == pid,
                residencePhone = current.residence == ElfResidence.PHONE_STORAGE,
                phoneFile = current.phoneLeonida?.let { ReleaseInstallation.profile(it.sha256) != null &&
                    it.sha256 == selectedReleaseProfile(current)?.loaderSha256 } == true,
                storedMatches = matches.size,
                storedSelected = matches.any { it.launchIdentity == current.selectedIdentity },
                launchPid = heldLaunchPid ?: remembered,
                launchProfileAllowed = ReleaseInstallation.launchRefusal(
                    current.originalRelease?.profile?.loaderSha256 ?: current.phoneLeonida?.sha256, null) == null,
            ),
        )
        if (_ui.value.host == host && _ui.value.hostConfirmed) observedPid = pid
        val detailedDecision = if (decision.action == StartupAction.WAIT_DEBUGGER) {
            decision.copy(detail = "Debugger check did not complete. Retrying automatically. " +
                (bundle?.debugger?.detail ?: "No debugger reply was recorded.") +
                " Leonida has not been sent by this check.")
        } else if (decision.action == StartupAction.WAIT_GAME && debuggerUp && pid == null) {
            decision.copy(detail = "Debugger protocol confirmed, but the foreground game query did not complete. Retrying. Nothing was launched.")
        } else if (decision.action == StartupAction.WAIT_MENU && (SupportedRelease.acceptsMenu(menuVersion) || menuVersion == "v0.5b")) {
            decision.copy(detail = "Leonida $menuVersion identified. No new launch. Available controls validate their own runtime state.")
        } else if (decision.action == StartupAction.WAIT_MENU && menuFailed) {
            decision.copy(detail = "Menu check failed: ${menuError ?: "unknown error"}. Retrying; no new launch.")
        } else decision
        return GatheredStartup(detailedDecision, debuggerUp, pid)
    }

    private fun ensurePhoneLeonida() {
        if (_ui.value.phoneLeonida != null) return
        val name = prefs.getString("phoneLeonida", null) ?: return
        if (!ReleaseInstallation.storedName(name)) return
        val file = File(getApplication<Application>().filesDir, "imports/$name")
        if (!file.isFile || file.length() !in 4..(16L * 1024 * 1024)) return
        val hash = sha256Hex(file.readBytes())
        val profile = ReleaseInstallation.profile(hash)
        if (profile == null || file.length() != profile.loaderSize.toLong() || ReleaseInstallation.filename(profile) != name) {
            prefs.edit().remove("phoneLeonida").apply()
            return
        }
        edit { it.copy(phoneLeonida = PhoneFile(name, file.length(), hash, file)) }
    }

    private data class GatheredStartup(val decision: dev.leonidaremote.loader.StartupDecision, val debuggerUp: Boolean, val pid: Int?)

    private data class ProbeBundle(
        val probe: ProbeSnapshot?,
        val debugger: DebuggerSnapshot?,
        val loaderOpen: Boolean?,
        val checklist: List<ComponentStatus>,
        val payloads: List<ManagedPayload>,
        val plan: InstallPlan?,
        val banner: String,
    )

    @Synchronized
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
        val supportedInventory = inventory?.copy(items = inventory.items.filter { !matchPayload(ComponentId.LEONIDA_LOADER, it) ||
            ReleaseInstallation.choices(selectedReleaseProfile(_ui.value), listOf(it)).isNotEmpty() })
        val checklist = evaluateChecklist(
            SetupObservation(
                managerDetected = snap.detected,
                managerVersion = snap.version,
                managerApiLevel = snap.apiLevel,
                managerApiEnabled = snap.apiEnabled,
                inventory = supportedInventory,
                loaderTcpAccepted = loaderOpen,
                debugger = debugger,
                processes = processes,
            ),
        )
        val local = _ui.value
        val plan = buildInstallPlan(checklist, local.storeElfldr, local.phoneLeonida != null, needsLeonidaUpload(local.phoneLeonida, inventory?.items.orEmpty()))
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

    // Picking a file through Upload ELF explicitly requests a storage transfer,
    // not a launch. No game, debugger, or story-mode gate is needed.
    fun uploadSelectedElf(uri: Uri) {
        val ui = _ui.value
        if (ui.busy) return
        if (!ui.hostConfirmed || !ManagerLan.onSubnet(getApplication<Application>(), ui.host)) {
            edit { it.copy(uploadMessage = "Confirm your PS5 IP address in Setup first.") }
            return
        }
        edit { it.copy(busy = true, uploading = true, uploadMessage = "Preparing file…", progress = null) }
        work = viewModelScope.launch {
            var staged: PhoneFile? = null
            try {
                val file = withContext(Dispatchers.IO) { stageUpload(uri) }
                staged = file
                edit { it.copy(uploadMessage = "Connecting to Payload Manager…") }
                val result = withContext(Dispatchers.IO) {
                    val listed = coordinator.listStored(ui.host, ui.managerPort)
                    if (listed !is LoaderCoordinator.Listed) {
                        return@withContext Triple<LoaderOutcome, dev.leonidaremote.loader.PayloadInventory?, Set<String>>(listed, null, emptySet())
                    }
                    val slots = listed.inventory.items.mapNotNull { it.slot }.toSet()
                    val source = ByteSource(file.size) { file.file.inputStream() }
                    val progress: (Long, Long) -> Unit = { sent, total ->
                        val percent = if (total > 0) sent * 100 / total else 0
                        edit { it.copy(progress = "Uploading ${file.name}: $percent%") }
                    }
                    val first = coordinator.upload(ui.host, ui.managerPort, file.name, source, UploadMode.NEW, slots, progress)
                    // A conflict from the preflight check sends no bytes.
                    // Keep both files instead of overwriting or prompting.
                    val completed = if (first.first is LoaderOutcome.NeedsReplace) {
                        coordinator.upload(ui.host, ui.managerPort, file.name, source, UploadMode.KEEP_BOTH, slots, progress)
                    } else first
                    Triple(completed.first, completed.second, slots)
                }
                val outcome = result.first
                val inventory = result.second
                val uploaded = outcome as? LoaderOutcome.Uploaded
                val stored = inventory?.items?.singleOrNull {
                    uploaded?.verifiedSlot != null && it.slot == uploaded.verifiedSlot &&
                        it.slot !in result.third
                }
                val recognized = stored != null && SupportedRelease.acceptsStoredName(stored.filename) && stored.filename.equals(file.name, ignoreCase = true) &&
                    SupportedRelease.acceptsHash(file.sha256)
                val retained = if (recognized) withContext(Dispatchers.IO) {
                    runCatching {
                        val dir = File(getApplication<Application>().filesDir, "imports").apply { mkdirs() }
                        val dest = File(dir, file.name)
                        file.file.copyTo(dest, overwrite = true)
                        file.copy(file = dest)
                    }.getOrNull()
                } else null
                if (retained != null && stored != null) {
                    prefs.edit().putString("phoneLeonida", retained.name)
                        .putString("residence:${ui.host}", "ps5")
                        .putString("slot:${ui.host}", stored.launchIdentity ?: "").apply()
                }
                val recent = if (stored != null) (listOf(stored.filename) + recentFor(ui.host)).distinct().take(8) else recentFor(ui.host)
                if (stored != null) prefs.edit().putString("recentUploads:${ui.host}", recent.joinToString("\n")).apply()
                edit {
                    it.copy(
                        recentUploads = recent,
                        payloads = inventory?.items ?: it.payloads,
                        phoneLeonida = retained ?: it.phoneLeonida,
                        residence = if (retained != null) ElfResidence.PS5_STORAGE else it.residence,
                        selectedIdentity = if (retained != null) stored?.launchIdentity else it.selectedIdentity,
                        uploadMessage = if (stored != null) {
                            "Uploaded ${stored.filename} to your PS5. It was not launched."
                        } else if (uploaded != null) {
                            "Upload accepted, but a new stored file could not be confirmed. Check the PS5 payload list before retrying."
                        } else outcome.detail,
                        planConfirmed = false,
                    )
                }
                rebuildPlan()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                edit { it.copy(uploadMessage = "Upload failed: ${e.message ?: "Unknown error"}. Check the PS5 payload list before retrying.") }
            } finally {
                staged?.file?.delete()
                edit { it.copy(busy = false, uploading = false, progress = null) }
            }
        }
    }

    private fun stageUpload(uri: Uri): PhoneFile {
        val app = getApplication<Application>()
        val resolver = app.contentResolver
        val raw = resolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { if (it.moveToFirst()) it.getString(0) else null }
        val name = raw?.let { dev.leonidaremote.loader.safeElfFilename(it) }
            ?: throw IllegalArgumentException("Choose a valid .elf or .bin file")
        val temp = File.createTempFile("payload-", ".tmp", app.cacheDir)
        try {
            val limit = 128L * 1024 * 1024
            val input = resolver.openInputStream(uri) ?: throw IllegalArgumentException("Cannot open the selected file")
            input.use { src ->
                temp.outputStream().use { dest ->
                    val buffer = ByteArray(64 * 1024)
                    var total = 0L
                    while (true) {
                        val n = src.read(buffer)
                        if (n < 0) break
                        total += n
                        if (total > limit) throw IllegalArgumentException("Payload exceeds the 128 MB upload limit")
                        dest.write(buffer, 0, n)
                    }
                }
            }
            val header = ByteArray(4)
            java.io.DataInputStream(temp.inputStream()).use { it.readFully(header) }
            if (!header.contentEquals(byteArrayOf(0x7f, 0x45, 0x4c, 0x46))) {
                throw IllegalArgumentException("Selected file is not an ELF executable")
            }
            val source = ByteSource(temp.length()) { temp.inputStream() }
            return PhoneFile(name, source.size, sha256Hex(source), temp)
        } catch (e: Exception) {
            temp.delete()
            throw e
        }
    }

    private val cachedOriginalStore by lazy { dev.leonidaremote.compatibility.OriginalReleaseStore(
        File(getApplication<Application>().filesDir, "original-releases")) }
    private fun originalStore() = cachedOriginalStore

    private fun retainOriginalLoader(release: dev.leonidaremote.compatibility.VerifiedRelease): PhoneFile? {
        val filename = ReleaseInstallation.filename(release.profile)
        val dir = File(getApplication<Application>().filesDir, "imports").apply { mkdirs() }
        val target = File(dir, filename)
        if (!target.isFile || target.length() != release.profile.loaderSize.toLong() ||
            sha256Hex(ByteSource(target.length()) { target.inputStream() }) != release.profile.loaderSha256) {
            val staged = File.createTempFile("original-loader-", ".tmp", dir)
            try {
                staged.outputStream().use { release.copyLoaderTo(it) }
                java.nio.file.Files.move(staged.toPath(),target.toPath(),java.nio.file.StandardCopyOption.ATOMIC_MOVE,
                    java.nio.file.StandardCopyOption.REPLACE_EXISTING)
            } finally { staged.delete() }
        }
        prefs.edit().putString("phoneLeonida",filename).apply()
        return PhoneFile(filename,target.length(),release.profile.loaderSha256,target)
    }

    private fun observeOriginalVersion(version: String) {
        if (_ui.value.runningMenuVersion == version) return
        val selected = runCatching { originalStore().selectDetectedVersion(version) }.getOrNull()
        val phone = selected?.release?.let { retainOriginalLoader(it) }
        edit { it.copy(phoneLeonida = phone, runningMenuVersion = version, originalRelease = selected?.release, originalFile = selected?.source,
            originalImportMessage = if (selected != null) "Leonida $version detected on your PS5. Matching resources selected automatically."
                else "Leonida $version detected on your PS5. Import its original ZIP or ELF to browse your resources.") }
    }

    /** Restore by fingerprint, including the previous local-only compatibility browser import. */
    private fun restoreOriginalRelease() {
        try {
            val store = originalStore()
            var selected = store.current() ?: run {
                val old = File(getApplication<Application>().filesDir, "compatibility-source.local")
                    .takeIf { it.isFile } ?: _ui.value.phoneLeonida?.file
                old?.inputStream()?.use { store.import(it) }
            }
            // Retain only the v0.4b1 loader that owned legacy favorites. Re-importing another
            // phone ELF would replace that release's saved archive with the extracted loader.
            val legacy = _ui.value.phoneLeonida?.file
            if (legacy?.isFile == true) {
                val keep = selected?.release?.profile?.release
                selected = legacy.inputStream().use { store.retainLegacyFavoriteSource(it, keep) } ?: selected
            }
            _ui.value.runningMenuVersion?.let { selected = store.selectDetectedVersion(it) }
            val retained = selected?.release?.let { retainOriginalLoader(it) }
            val identities = dev.leonidaremote.compatibility.CompatibilityProfiles.all().mapNotNull { profile ->
                store.cachedVersion(profile.release)?.let { cached ->
                    profile.release to dev.leonidaremote.compatibility.V05Resources.favoriteCatalogs(cached.release)
                }
            }.toMap()
            edit { it.copy(originalRelease = selected?.release, originalFile = selected?.source,
                phoneLeonida = retained ?: it.phoneLeonida,
                favoriteCatalogsByRelease = identities,
                originalImportMessage = selected?.let { s -> "${s.release.profile.release} detected. Resources are saved on this phone." }
                    ?: "Import your original Leonida ZIP or ELF. Its version is detected automatically.") }
        } catch (e: Exception) {
            edit { it.copy(originalRelease = null, originalFile = null,
                originalImportMessage = "Saved original could not be verified. Import the original ZIP or ELF again.") }
        }
    }

    fun refreshOriginalRelease() {
        viewModelScope.launch { withContext(Dispatchers.IO) { restoreOriginalRelease() } }
    }

    /** One local import for all releases. Importing never installs, launches or sends a command. */
    fun importStudioResources(uri: Uri) {
        if (_ui.value.busy || _ui.value.discovering || research.ui.value.busy) return
        edit { it.copy(busy = true, configTransferBusy = true,
            studioResourceMessage = "Checking original resources…", originalImportMessage = "Checking original resources…") }
        viewModelScope.launch {
            try {
                val imported = withContext(Dispatchers.IO) {
                    val app = getApplication<Application>()
                    val selected = app.contentResolver.openInputStream(uri)?.use { originalStore().import(it) }
                        ?: error("Cannot open selected original")
                    val phone = retainOriginalLoader(selected.release)
                    selected to phone
                }
                val (selected, phone) = imported
                if (phone != null) prefs.edit().putString("phoneLeonida", phone.name).apply()
                research.clearLiveGod()
                research.clearLiveSettings()
                edit { it.copy(originalRelease = selected.release, originalFile = selected.source,
                    phoneLeonida = phone ?: it.phoneLeonida, planConfirmed = false,
                    studioResourceMessage = "${selected.release.profile.release} detected. Resources saved on this phone.",
                    originalImportMessage = "${selected.release.profile.release} detected. Resources saved on this phone.") }
                withContext(Dispatchers.IO) { restoreOriginalRelease() }
                if (_ui.value.runningMenuVersion != null && _ui.value.runningMenuVersion != selected.release.profile.release) {
                    edit { it.copy(originalImportMessage = "${selected.release.profile.release} saved. The matching ${it.runningMenuVersion} resources are selected for your running PS5.") }
                }
                rebuildPlan()
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                edit { it.copy(studioResourceMessage = "Original rejected: ${e.message}",
                    originalImportMessage = "Original rejected: ${e.message}. Previous resources were kept.") }
            } finally { endConfigTransfer() }
        }
    }

    fun importLeonida(uri: Uri) = importStudioResources(uri)
    fun importDebugger(uri: Uri) = import(uri, debugger = true)

    private fun import(uri: Uri, debugger: Boolean) {
        viewModelScope.launch {
            val file = try {
                withContext(Dispatchers.IO) {
                    if (debugger) copyImport(uri) else {
                        val staged = stageUpload(uri)
                        try {
                            require(SupportedRelease.acceptsHash(staged.sha256)) { "Only the original Leonida v0.4b1 ELF is supported." }
                            val dir = File(getApplication<Application>().filesDir, "imports").apply { mkdirs() }
                            val target = File(dir, SupportedRelease.filename)
                            staged.file.copyTo(target, overwrite = true)
                            staged.copy(name = SupportedRelease.filename, file = target)
                        } finally { staged.file.delete() }
                    }
                }
            } catch (e: CancellationException) { throw e }
              catch (e: Exception) {
                edit { it.copy(banner = e.message ?: "Import failed.") }
                return@launch
            }
            if (file == null) {
                edit { it.copy(banner = "Could not import the file. Select a readable .elf file and try again.") }
                return@launch
            }
            if (!debugger) prefs.edit().putString("phoneLeonida", file.name).apply()
            edit {
                if (debugger) it.copy(phoneDebugger = file, banner = "Imported ${file.name} to your phone.")
                else it.copy(phoneLeonida = file, planConfirmed = false, banner = "Leonida v0.4b1 recognized. Install the file on your PS5 in Setup.")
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

    private fun needsLeonidaUpload(file: PhoneFile?, items: List<ManagedPayload>): Boolean =
        file != null && ReleaseInstallation.profile(file.sha256) != null && items.none { it.filename.equals(file.name, ignoreCase = true) }

    private fun selectedReleaseProfile(ui: AppUi) = ui.originalRelease?.profile
        ?: ReleaseInstallation.profile(ui.phoneLeonida?.sha256)

    private fun leonidaChoices(ui: AppUi): List<ManagedPayload> {
        return ReleaseInstallation.choices(selectedReleaseProfile(ui), ui.payloads)
    }

    private fun rebuildPlan() {
        val ui = _ui.value
        if (ui.checklist.isEmpty()) return
        edit { it.copy(plan = buildInstallPlan(it.checklist, it.storeElfldr, it.phoneLeonida != null, needsLeonidaUpload(it.phoneLeonida, it.payloads))) }
    }

    fun runConfirmedPlan(mode: UploadMode = UploadMode.KEEP_BOTH, replaceConfirmed: Boolean = false) {
        val ui = _ui.value
        val plan = ui.plan
        if (plan == null) {
            edit { it.copy(banner = "Probe the console before installing anything.") }
            return
        }
        if (plan.blockedReason != null) {
            edit { it.copy(installMessage = "Installation blocked: ${plan.blockedReason}") }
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
        if (mode == UploadMode.REPLACE && !replaceConfirmed) {
            edit { it.copy(installMessage = "Confirm replacement or choose Keep both. Nothing was transferred.") }
            return
        }
        work = viewModelScope.launch {
            edit { it.copy(busy = true, installMessage = "Checking installation plan...") }
            val notes = mutableListOf<String>()
            var installFailed = false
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
                        else if (ReleaseInstallation.profile(phone.sha256) == null) notes += "Unsupported Leonida version. Nothing was uploaded."
                        else try {
                            val pkg = withContext(Dispatchers.IO) {
                                val original = phone.file.inputStream().use { dev.leonidaremote.research.ReleaseZip.fromLoader(it) }
                                require(original.profile.loaderSha256 == phone.sha256 && original.profile.loaderSha256 == selectedReleaseProfile(ui)?.loaderSha256) {
                                    "Selected original fingerprint changed"
                                }
                                original
                            }
                            val result = storeLeonidaPackage(pkg, ui, mode, replaceConfirmed) { sent, total ->
                                edit { it.copy(progress = "Uploading ${pkg.filename}: ${if (total > 0) sent * 100 / total else 0}%") }
                            }
                            selectStoredLeonida(ui, result)
                            notes += result.detail
                        } catch (e: CancellationException) { throw e }
                        catch (e: Exception) { installFailed = true; notes += "Leonida installation failed: ${e.message}. Check Payload Manager before retrying." }
                    }
                    PlanAction.KEEP, PlanAction.BLOCKED -> Unit
                }
            }
            val status = if (installFailed) InstallationReport.INCOMPLETE else installationReport(notes)
            val prefix = when (status) {
                InstallationReport.INCOMPLETE -> "Installation incomplete. "
                InstallationReport.UNVERIFIED -> "Installation finished without content verification. "
                InstallationReport.COMPLETE -> "Installation complete. "
            }
            edit {
                it.copy(
                    busy = false,
                    progress = null,
                    installMessage = prefix + notes.joinToString(" "),
                    banner = if (notes.isEmpty()) "Plan finished. Existing files were kept. Nothing was launched." else notes.joinToString(" "),
                    tab = if (status == InstallationReport.INCOMPLETE) Tab.SETUP else it.tab,
                )
            }
            if (status != InstallationReport.INCOMPLETE) prefs.edit().putBoolean("wizardDone", true).apply()
            confirmAndProbe()
        }
    }

    private suspend fun transferPinned(host: String, asset: PinnedAsset, mode: UploadMode): String = withContext(Dispatchers.IO) {
        val approved = approveHttpsUrl(asset.httpsUrl)
            ?: return@withContext "Refused ${asset.filename}: the URL is not a pinned GitHub release."
        val fetched = try {
            val client = OkHttpClient.Builder().followRedirects(false).followSslRedirects(false)
                .retryOnConnectionFailure(false).callTimeout(60, TimeUnit.SECONDS).build()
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
            prefs.edit().putString("slot:$host", slot).apply()
            edit { it.copy(selectedIdentity = slot) }
        }
        return text
    }

    fun selectPayload(identity: String) {
        if (_ui.value.busy || !_ui.value.hostConfirmed || _ui.value.payloads.none { it.launchIdentity == identity }) return
        edit { it.copy(selectedIdentity = identity) }
        persistConsoleSettings(_ui.value)
    }

    fun launchDebugger() = launchStored(ComponentId.PS5DEBUG_NG, leonida = false)
    fun launchLeonida() = launchStored(ComponentId.LEONIDA_LOADER, leonida = true)

    private fun legacyLaunchRefusal(state: AppUi): String? = ReleaseInstallation.launchRefusal(
        state.originalRelease?.profile?.loaderSha256 ?: state.phoneLeonida?.sha256, state.runningMenuVersion)

    private suspend fun deliverLeonida(ui: AppUi): LoaderOutcome {
        legacyLaunchRefusal(_ui.value)?.let { return LoaderOutcome.NotSent(it) }
        if (ui.simulator || !ui.hostConfirmed || !ManagerLan.onSubnet(getApplication<Application>(), ui.host)) return LoaderOutcome.NotSent("Console connection unavailable. Nothing was sent.")
        return try {
            if (ui.residence == ElfResidence.PHONE_STORAGE) {
                val phone = ui.phoneLeonida
                    ?: return LoaderOutcome.NotSent("Import a file before using phone transmission. Nothing was sent.")
                val bytes = phone.file.readBytes()
                if (ReleaseInstallation.profile(sha256Hex(bytes)) == null || sha256Hex(bytes) != selectedReleaseProfile(ui)?.loaderSha256)
                    return LoaderOutcome.NotSent("Selected original loader fingerprint does not match. Nothing was sent.")
                coordinator.sendPhoneElf(
                    ui.host,
                    ui.loaderPort,
                    ByteSource.of(bytes),
                    explicitConfirm = true,
                    acknowledgeResend = false,
                ) { sent, total ->
                    edit { it.copy(progress = "Sending ${phone.name} $sent / $total") }
                }
            } else {
                val matches = leonidaChoices(ui)
                val selected = matches.firstOrNull { it.launchIdentity == ui.selectedIdentity }
                val payload = when {
                    selected != null -> selected
                    matches.size == 1 -> matches.single()
                    else -> null
                }
                if (payload?.launchIdentity == null) {
                    LoaderOutcome.NotSent("No stored Leonida identity was returned by Payload Manager. Nothing was sent.")
                } else {
                    coordinator.launchStored(
                        ui.host,
                        ui.managerPort,
                        payload,
                        explicitConfirm = true,
                        apiLevel = ui.probe?.apiLevel,
                        apiEnabled = ui.probe?.apiEnabled,
                        requireStoryMode = true,
                    )
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            LoaderOutcome.NotSent("Leonida was not launched (${e.message ?: "error"}).")
        }
    }

    private fun launchStored(id: ComponentId, leonida: Boolean) {
        val ui = _ui.value
        if (ui.busy || !ui.hostConfirmed || !ManagerLan.onSubnet(getApplication<Application>(), ui.host)) return
        if (leonida) {
            legacyLaunchRefusal(ui)?.let { refusal -> edit { it.copy(banner = refusal) }; return }
            edit { it.copy(tab = Tab.DASHBOARD, banner = "Use automatic startup to verify the game and launch Leonida once.") }
            beginStartup()
            return
        }
        if (ui.debugger?.reachable == true) {
            edit { it.copy(banner = "ps5debug is already responding. No second copy was sent.") }
            return
        }
        if (ui.simulator) {
            edit { it.copy(banner = "Simulator mode does not transmit payloads. Nothing was sent.") }
            return
        }
        val matches = if (leonida) leonidaChoices(ui) else ui.payloads.filter { it.launchIdentity != null && dev.leonidaremote.loader.matchPayload(id, it) }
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
            if (!mod.onWire || ui.simulator || ui.bridgeToken.isBlank() || !ui.hostConfirmed || ui.host.isBlank()) {
                edit { it.copy(modBanner = "Remote control is not available. No changes were made to the game.") }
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
        if (ui.simulator || ui.bridgeToken.isBlank() || !ui.hostConfirmed) {
            edit { it.copy(modState = emptyMap(), modBanner = "Remote control is not available. No game state has been confirmed.") }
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

    fun openCommunity() { edit { it.copy(communityOpen = true, viceOpen = false, viceInvitation = null, tab = Tab.MODS) } }
    fun closeCommunity() { edit { it.copy(communityOpen = false, communityImport = null) } }
    fun openSharedCommunity(uri: android.net.Uri) {
        if (uri.scheme != "content") return
        edit { it.copy(communityOpen = true, communityImport = uri, communityImportRevision = it.communityImportRevision + 1,
            viceOpen = false, tab = Tab.MODS) }
    }
    fun consumeCommunityImport() { edit { it.copy(communityImport = null) } }
    fun openVice(invitation: String? = null) { edit { it.copy(viceOpen = true, viceInvitation = invitation,
        viceInvitationRevision = it.viceInvitationRevision + 1, communityOpen = false, tab = Tab.ONLINE) } }
    fun closeVice() { edit { it.copy(viceOpen = false, viceInvitation = null, tab = Tab.MODS) } }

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
