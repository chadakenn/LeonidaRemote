package dev.leonidaremote

import android.app.Application
import android.net.Uri
import dev.leonidaremote.loader.lanRefusal
import dev.leonidaremote.research.AdapterRequest
import dev.leonidaremote.research.CatalogFeature
import dev.leonidaremote.research.CharacterPreview
import dev.leonidaremote.research.ConsoleValidation
import dev.leonidaremote.research.ValidationSample
import dev.leonidaremote.research.LocateReport
import dev.leonidaremote.research.MenuDiagnostics
import dev.leonidaremote.research.ReadinessReport
import dev.leonidaremote.research.SelectionPreview
import dev.leonidaremote.research.SimulatorAdapter
import dev.leonidaremote.research.SocketPipe
import dev.leonidaremote.research.Spec
import dev.leonidaremote.research.StateSync
import dev.leonidaremote.research.StaticCatalog
import dev.leonidaremote.research.SyncView
import dev.leonidaremote.research.classifyReadiness
import dev.leonidaremote.research.parseCharacterPreview
import dev.leonidaremote.research.parseLoaderLog
import dev.leonidaremote.research.parseSelectionPreview
import dev.leonidaremote.research.parseStaticCatalog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

data class ResearchUi(
    val banner: String = "Preview data only. Demo results stay on this phone. Live commands are off.",
    val settingsSnapshot: dev.leonidaremote.research.B1SettingsSnapshot? = null,
    val settingsHost: String? = null,
    val settingsMessage: String = "Select a category and read current values.",
    val b1GodStage: Int = 0,
    val b1GodMessage: String = "Turn God Mode OFF in the original menu, close it, then record OFF.",
    val b1GodValues: String = "",
    val liveGod: dev.leonidaremote.research.B1GodSample? = null,
    val liveGodHost: String? = null,
    val liveGodMessage: String = "Confirm story mode and read the current state first.",
    val validationStatus: String = "Not started",
    val validationDetail: String = "Use the original Leonida menu on the PS5. This phone only reads.",
    val validationJson: String? = null,
    val catalog: StaticCatalog? = null,
    val selections: SelectionPreview? = null,
    val characters: CharacterPreview? = null,
    val category: String = "all",
    val query: String = "",
    val locate: LocateReport? = null,
    val readiness: ReadinessReport? = null,
    val sync: SyncView = SyncView(status = "disconnected"),
    val logSummary: String? = null,
    val simLine: String = "The typed simulator has not been used.",
    val busy: Boolean = false,
)

class ResearchHub(
    private val app: Application,
    private val scope: CoroutineScope,
    private val simulator: () -> Boolean,
    private val host: () -> String,
    private val hostConfirmed: () -> Boolean,
    private val debuggerLock: Any,
    private val canLiveGod: () -> Boolean = { false },
) {
    private val _ui = MutableStateFlow(ResearchUi())
    val ui: StateFlow<ResearchUi> = _ui
    private val sync = StateSync()
    private val adapter = SimulatorAdapter()
    private var logSession: dev.leonidaremote.research.LoaderSession? = null
    private var ticker: Job? = null
    private val b1GodSamples = mutableListOf<dev.leonidaremote.research.B1GodSample>()
    private var b1GodHost: String? = null
    private val validationObserved = linkedMapOf<String, List<ValidationSample>>()

    init {
        edit { it.copy(banner = "Leonida v0.4b1 diagnostics. No game changes.") }
    }

    fun setCategory(value: String) = edit { it.copy(category = value) }
    fun setQuery(value: String) = edit { it.copy(query = value) }

    fun features(): List<CatalogFeature> {
        val ui = _ui.value
        val rows = ui.catalog?.features.orEmpty()
        return rows.filter { feature ->
            (ui.category == "all" || feature.category == ui.category) &&
                (ui.query.isBlank() || feature.label.contains(ui.query, true) || feature.id.contains(ui.query, true))
        }
    }

    fun specs(): List<Spec> = dev.leonidaremote.research.CommandSpecs.all.values.toList()

    fun simulate(spec: Spec) {
        val value: Any? = when (spec.kind) {
            "toggle" -> adapter.status().state[spec.id] != true
            "integer" -> spec.minimum
            "choice" -> spec.choices?.firstOrNull()
            else -> AdapterRequest.ABSENT
        }
        val result = try {
            adapter.execute(
                AdapterRequest(
                    id = spec.id,
                    session = adapter.session,
                    requestId = UUID.randomUUID().toString().replace("-", "").take(16),
                    value = value ?: AdapterRequest.ABSENT,
                ),
            )
        } catch (e: Exception) {
            edit { it.copy(simLine = "Simulator rejected ${spec.id}. ${e.message} Nothing was sent.") }
            return
        }
        edit {
            it.copy(
                simLine = "Simulated ${result.id} revision ${result.revision}. outcome=${result.outcome}. " +
                    "applied_to_console=${result.appliedToConsole}. This is not a console observation.",
            )
        }
    }

    fun importLog(uri: Uri) {
        scope.launch(Dispatchers.IO) {
            try {
                val bytes = app.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                    ?: return@launch
                if (bytes.size > 2_000_000) {
                    edit { it.copy(banner = "That log is too large. Nothing was read from the debugger.") }
                    return@launch
                }
                val session = parseLoaderLog(bytes.toString(Charsets.UTF_8))
                logSession = session
                edit {
                    it.copy(
                        logSummary = "Log session pid ${session.pid}, title ${session.title}, image ${session.imageBase.toString(16)}. Not identified yet.",
                        banner = "Loader log parsed. No debugger query was made.",
                    )
                }
            } catch (e: Exception) {
                logSession = null
                edit { it.copy(banner = "Log rejected. ${e.message} Nothing was read from the debugger.") }
            }
        }
    }

    fun identifyMenu() = live("Menu identification") { pipe ->
        val report = MenuDiagnostics(pipe).locate()
        edit { it.copy(locate = report, banner = locateText(report)) }
    }

    @Volatile private var liveGodConsent = false

    fun clearLiveGod() {
        liveGodConsent = false
        edit { it.copy(liveGod = null, liveGodHost = null, liveGodMessage = "Read current state before changing God Mode.") }
    }

    fun readLiveGod() {
        if (_ui.value.busy) return
        liveGodConsent = true
        liveGodOperation(null)
    }
    fun setLiveGod(enabled: Boolean) = liveGodOperation(enabled)

    private fun liveGodOperation(enabled: Boolean?) {
        if (_ui.value.busy) return
        val target = host().trim()
        fun allowed() = liveGodConsent && !simulator() && hostConfirmed() && host().trim() == target &&
            canLiveGod() && ManagerLan.onSubnet(app, target)
        val old = _ui.value
        val expected = old.liveGod
        if (!allowed() || (enabled != null && (old.liveGodHost != target || expected == null))) {
            clearLiveGod()
            return
        }
        edit { it.copy(busy = true, liveGod = null, liveGodMessage = if (enabled == null)
            "Reading current game state…" else "Changing requested state; checking original mod…") }
        scope.launch {
            try {
                val sample = debuggerRead {
                    if (!allowed()) error("Console session changed")
                    val wifi = ManagerLan.wifi(app) ?: error("Wi-Fi unavailable")
                    SocketPipe(target, socket = wifi.network.socketFactory.createSocket()).use { pipe ->
                        val diagnostics = MenuDiagnostics(pipe)
                        if (enabled == null) diagnostics.b1GodSample()
                        else diagnostics.setB1God(requireNotNull(expected), enabled, ::allowed)
                    }
                }
                if (!allowed()) error("Session changed")
                if (sample.requested != sample.tracked) error("Requested and tracked state disagree")
                edit { it.copy(liveGod = sample, liveGodHost = target,
                    liveGodMessage = if (enabled == null) "Current state read from mod." else "Both mod state fields confirmed. Check the effect on your PS5.") }
            } catch (e: kotlinx.coroutines.CancellationException) { throw e }
            catch (e: Exception) {
                liveGodConsent = false
                edit { it.copy(liveGod = null, liveGodHost = null, liveGodMessage =
                    "${e.message ?: "Communication failed"}. State unknown. Check original menu before reading again.") }
            } finally { edit { it.copy(busy = false) } }
        }
    }

    @Volatile private var settingsConsent = false
    fun clearLiveSettings() {
        settingsConsent = false
        edit { it.copy(settingsSnapshot = null, settingsHost = null, settingsMessage = "Select a category to load current values.") }
    }

    fun readLiveSettings(category: String) {
        if (_ui.value.busy) return
        val settings = dev.leonidaremote.research.B1Setting.values().filter { it.category == category }
        if (settings.isEmpty()) return
        settingsConsent = true
        liveSettingsOperation(settings, null, null)
    }

    fun changeLiveSetting(setting: dev.leonidaremote.research.B1Setting, value: Int) {
        if (_ui.value.busy || !setting.accepts(value)) return
        liveSettingsOperation(listOf(setting), setting, value)
    }

    private fun liveSettingsOperation(settings: List<dev.leonidaremote.research.B1Setting>,
        setting: dev.leonidaremote.research.B1Setting?, value: Int?) {
        val target = host().trim()
        fun allowed() = settingsConsent && !simulator() && hostConfirmed() && host().trim() == target &&
            canLiveGod() && ManagerLan.onSubnet(app, target)
        val old = _ui.value
        val expected = old.settingsSnapshot
        if (!allowed() || (setting != null && (old.settingsHost != target || expected?.values?.containsKey(setting) != true))) {
            clearLiveSettings()
            return
        }
        edit { it.copy(busy = true, settingsSnapshot = null,
            settingsMessage = if (setting == null) "Reading category…" else "Changing ${setting.label}…") }
        scope.launch {
            try {
                val sample = debuggerRead {
                    if (!allowed()) error("Console session changed")
                    val wifi = ManagerLan.wifi(app) ?: error("Wi-Fi unavailable")
                    SocketPipe(target, socket = wifi.network.socketFactory.createSocket()).use { pipe ->
                        val diagnostics = MenuDiagnostics(pipe)
                        if (setting == null) diagnostics.readB1Settings(settings, ::allowed)
                        else {
                            val before = requireNotNull(expected)
                            diagnostics.changeB1Setting(before, setting, requireNotNull(value), ::allowed)
                            // Refresh the category: original settings may interact with each other.
                            val refreshed = diagnostics.readB1Settings(before.values.keys.toList(), ::allowed)
                            if (refreshed.identity != before.identity || refreshed.values[setting] != value)
                                error("Setting did not persist. Check original menu.")
                            refreshed
                        }
                    }
                }
                if (!allowed()) error("Session changed")
                edit { it.copy(settingsSnapshot = sample, settingsHost = target,
                    settingsMessage = if (setting == null) "Current values read from original mod." else "${setting.label}: value confirmed. Verify gameplay on TV.") }
            } catch (e: kotlinx.coroutines.CancellationException) { throw e }
            catch (e: Exception) {
                settingsConsent = false
                edit { it.copy(settingsSnapshot = null, settingsHost = null,
                    settingsMessage = "${e.message ?: "Communication failed"}. State unknown. Close the original menu and use Refresh values.") }
            } finally { edit { it.copy(busy = false) } }
        }
    }

    fun resetB1God() {
        if (_ui.value.busy) return
        b1GodSamples.clear()
        b1GodHost = null
        edit { it.copy(b1GodStage = 0, b1GodValues = "", b1GodMessage = "Turn God Mode OFF in the original menu, close it, then record OFF.") }
    }

    fun recordB1God() {
        if (_ui.value.busy || b1GodSamples.size >= 3) return
        val refusal = blocked()
        if (refusal != null) {
            edit { it.copy(b1GodMessage = refusal) }
            return
        }
        val target = host().trim()
        if (b1GodHost != null && b1GodHost != target) {
            resetB1God()
            edit { it.copy(b1GodMessage = "Console changed. Start the OFF test again.") }
            return
        }
        val stage = b1GodSamples.size
        edit { it.copy(busy = true, b1GodMessage = "Reading candidate state. No writes or launches.") }
        scope.launch {
            try {
                val sample = debuggerRead {
                    SocketPipe(target).use { MenuDiagnostics(it).b1GodSample() }
                }
                if (!hostConfirmed() || host().trim() != target ||
                    b1GodSamples.firstOrNull()?.let { it.identity != sample.identity } == true) {
                    b1GodSamples.clear()
                    b1GodHost = null
                    edit { it.copy(b1GodStage = 0, b1GodValues = "", b1GodMessage = "Session changed. Restart OFF test.") }
                    return@launch
                }
                val expected = if (stage == 1) 1 else 0
                val observed = "requested=${sample.requested}, tracked=${sample.tracked}"
                if (sample.requested != expected || sample.tracked != expected) {
                    edit { it.copy(b1GodMessage = "Expected $expected/$expected, observed $observed. Check the original menu, close it, and retry this step.") }
                    return@launch
                }
                b1GodHost = target
                b1GodSamples.add(sample)
                val next = b1GodSamples.size
                val message = when (next) {
                    1 -> "OFF confirmed. Turn God Mode ON in the original menu, close it, then record ON."
                    2 -> "ON confirmed. Turn God Mode OFF again, close the menu, then record final OFF."
                    else -> if (dev.leonidaremote.research.validateB1GodRoundtrip(b1GodSamples))
                        "OFF → ON → OFF observed in one session. Candidate fields verified for this test; phone writes are not enabled."
                        else "Round trip did not validate."
                }
                edit { it.copy(b1GodStage = next, b1GodMessage = message,
                    b1GodValues = b1GodSamples.joinToString(" → ") { "${it.requested}/${it.tracked}" }) }
            } catch (e: kotlinx.coroutines.CancellationException) { throw e }
            catch (e: Exception) { edit { it.copy(b1GodMessage = e.message ?: "Read failed. Retry this step.") } }
            finally { edit { it.copy(busy = false) } }
        }
    }

    fun sampleReadiness() {
        val blocked = blocked()
        if (blocked != null) {
            edit { it.copy(banner = blocked) }
            return
        }
        scope.launch {
            edit { it.copy(busy = true, banner = "Sampling hook counters. No write command is being sent.") }
            val report = debuggerRead {
                try {
                    val samples = List(3) { index ->
                        SocketPipe(host().trim()).use { pipe -> MenuDiagnostics(pipe).readinessSample() }
                            .also { if (index < 2) Thread.sleep(500) }
                    }
                    classifyReadiness(samples)
                } catch (e: Exception) {
                    ReadinessReport(
                        status = "diagnostic_failed",
                        hookActivityObserved = false,
                        error = e.message ?: "diagnostic failed",
                    )
                }
            }
            edit {
                it.copy(
                    busy = false,
                    readiness = report,
                    banner = "Readiness: ${report.status}. Live controls stay off. " +
                        "This is not a successful mod. ${report.error.orEmpty()}",
                )
            }
        }
    }

    fun observeGodMode() {
        val session = logSession
        if (session == null) {
            edit { it.copy(banner = "Import a fresh loader.log first. Nothing was read.") }
            return
        }
        val blocked = blocked()
        if (blocked != null) {
            edit { it.copy(banner = blocked) }
            return
        }
        scope.launch {
            edit { it.copy(busy = true) }
            val generation = sync.connect()
            startTicker()
            val message = debuggerRead {
                try {
                    SocketPipe(host().trim()).use { pipe ->
                        val diagnostics = MenuDiagnostics(pipe)
                        diagnostics.version()
                        val observed = diagnostics.snapshot(session.pid, session.title, session.imageBase)
                        val now = System.nanoTime() / 1_000_000_000.0
                        sync.ingest(generation, 1, observed.observation, now)
                        "God Mode was only read. It is not proof the effect worked, and nothing was written."
                    }
                } catch (e: Exception) {
                    sync.disconnect(generation)
                    "Observation rejected. ${e.message} No mod was changed."
                }
            }
            edit { it.copy(busy = false, sync = sync.view(System.nanoTime() / 1_000_000_000.0), banner = message) }
        }
    }

    private fun live(label: String, block: (SocketPipe) -> Unit) {
        val blocked = blocked()
        if (blocked != null) {
            edit { it.copy(banner = blocked) }
            return
        }
        scope.launch {
            edit { it.copy(busy = true, banner = "$label is read-only. Leonida is not being launched.") }
            debuggerRead {
                try {
                    SocketPipe(host().trim()).use(block)
                } catch (e: Exception) {
                    edit {
                        it.copy(
                            locate = LocateReport(
                                status = "diagnostic_failed",
                                menuFingerprintMatch = false,
                                error = e.message,
                            ),
                            banner = "$label failed. ${e.message} adapter_ready=false. Nothing was written.",
                        )
                    }
                }
            }
            edit { it.copy(busy = false) }
        }
    }

    private suspend fun <T> debuggerRead(block: () -> T): T = withContext(Dispatchers.IO) {
        synchronized(debuggerLock) { block() }
    }

    private fun blocked(): String? {
        if (simulator()) return "Demo mode stays on this phone. It does not read the PS5."
        if (!hostConfirmed()) return "Confirm the console address on Setup first. Nothing was read."
        return lanRefusal(host(), false)
    }

    private fun locateText(report: LocateReport): String = when (report.status) {
        "menu_identified" -> "Leonida ${report.menuVersion ?: "version unknown"} identified. Hook health and remote controls are separate checks."
        "unsupported_game" -> "Foreground title or game version is not the pinned PPSA38500 01.002.001 pair. No signature was read."
        "expected_code_mapping_missing" -> "The expected executable mapping was not listed. That does not prove the menu is absent."
        "menu_fingerprint_mismatch" -> "A mapped window did not match the pinned code hash. No god-mode field was read."
        "session_changed" -> "Foreground identity changed during the read. The result was discarded."
        else -> "Diagnostic ${report.status}. ${report.error.orEmpty()}"
    }

    private fun startTicker() {
        if (ticker?.isActive == true) return
        ticker = scope.launch {
            while (isActive) {
                delay(500)
                edit { it.copy(sync = sync.view(System.nanoTime() / 1_000_000_000.0)) }
            }
        }
    }

    fun resetValidation() {
        validationObserved.clear()
        edit {
            it.copy(
                validationStatus = "Not started",
                validationDetail = "Use the original Leonida menu on the PS5. This phone only reads.",
                validationJson = null,
            )
        }
    }

    fun recordValidationStage() {
        val blocked = blocked()
        if (blocked != null) {
            edit { it.copy(validationDetail = blocked, validationJson = null) }
            return
        }
        val next = ConsoleValidation.phases.firstOrNull { it.first !in validationObserved }
        if (next == null) {
            edit { it.copy(validationDetail = "All three stages are already recorded. Reset to run them again. Nothing is written.") }
            return
        }
        scope.launch {
            edit { it.copy(busy = true, validationDetail = "Reading ${stageLabel(next.first)}. The PS5 menu is not being changed.") }
            val outcome = debuggerRead {
                runCatching {
                    List(3) { index ->
                        SocketPipe(host().trim()).use { pipe -> ConsoleValidation.collect(MenuDiagnostics(pipe)) }
                            .also { if (index < 2) Thread.sleep(500) }
                    }
                }
            }
            outcome.fold(
                onSuccess = { rows ->
                    validationObserved[next.first] = rows
                    val done = ConsoleValidation.phases.all { it.first in validationObserved }
                    val report = if (done) ConsoleValidation.evaluate(validationObserved) else null
                    edit {
                        it.copy(
                            busy = false,
                            validationStatus = report?.status ?: "Stage recorded",
                            validationDetail = if (report == null) nextStagePrompt() else validationPlain(report.status),
                            validationJson = report?.let { value -> ConsoleValidation.sanitizedJson(value, validationObserved) },
                        )
                    }
                },
                onFailure = { error ->
                    edit {
                        it.copy(
                            busy = false,
                            validationStatus = "diagnostic_failed",
                            validationDetail = "That stage was not saved. ${error.message ?: "The read failed."} Nothing was written.",
                        )
                    }
                },
            )
        }
    }

    private fun nextStagePrompt(): String {
        val next = ConsoleValidation.phases.firstOrNull { it.first !in validationObserved }?.first
        return stageLabel(next ?: "done")
    }

    private fun stageLabel(name: String) = when (name) {
        "off_before" -> "Stage 1 of 3. In the original Leonida menu, turn God Mode off, close the menu, and stand in story mode. Then record this stage."
        "on" -> "Stage 2 of 3. Turn God Mode on in the original menu, close it, and keep control of the character. Then record this stage."
        "off_after" -> "Stage 3 of 3. Turn God Mode off again the same way, then record this stage."
        else -> "The three readings are stored. They do not enable live controls."
    }

    private fun validationPlain(status: String) = when (status) {
        "manual_state_roundtrip_observed" -> "The three readings matched. That is not proof God Mode worked, and live controls stay off."
        else -> "Validation result: $status. Live controls stay off."
    }

    private fun edit(block: (ResearchUi) -> ResearchUi) {
        _ui.update(block)
    }
}
