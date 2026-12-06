package dev.leonidaremote.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import dev.leonidaremote.AppUi
import dev.leonidaremote.ManagerLan
import dev.leonidaremote.compatibility.CapabilityRegistry
import dev.leonidaremote.research.*
import kotlinx.coroutines.*
import java.util.concurrent.atomic.AtomicBoolean

private data class SettingsPageRow(val feature: String, val label: String, val category: String)
private data class SettingsPageSample(
    val values: Map<String, Int>,
    val v05: V05SettingsSnapshot? = null,
    val v06: V06SettingsSnapshot? = null,
)

@Composable
internal fun V05SettingsPage(ui: AppUi, category: String, onBack: () -> Unit) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val current by rememberUpdatedState(ui)
    val auth = remember(ui.host, ui.originalRelease) { AtomicBoolean(false) }
    var consent by remember(ui.host, ui.originalRelease) { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var sample by remember(ui.host, ui.originalRelease, category) { mutableStateOf<SettingsPageSample?>(null) }
    var message by remember(ui.host, ui.originalRelease, category) { mutableStateOf("Confirm offline story mode to read settings.") }
    val v06 = ui.originalRelease?.profile?.commandAdapter == "v06-settings"
    val settings = remember(ui.originalRelease, category) {
        val registry = CapabilityRegistry(ui.originalRelease?.profile)
        val rows = if (v06) V06Setting.entries.map { SettingsPageRow(it.feature, it.label, it.category) }
            else V05Setting.entries.map { SettingsPageRow(it.feature, it.label, it.category) }
        rows.filter { it.category == category && registry.feature(it.feature).status in setOf("verified", "experimental") }
    }
    DisposableEffect(owner, auth) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
                auth.set(false); consent = false; sample = null
            }
        }
        owner.lifecycle.addObserver(observer)
        onDispose { auth.set(false); owner.lifecycle.removeObserver(observer) }
    }
    fun run(setting: SettingsPageRow? = null, value: Int = 0) {
        if (busy || !consent || !ui.hostConfirmed || ui.simulator || ui.busy || ui.discovering ||
            settings.isEmpty() || !owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) return
        val release = ui.originalRelease ?: return
        val host = ui.host
        val prior = sample
        if (setting != null && prior == null) return
        busy = true
        scope.launch {
            try {
                val wifi = ManagerLan.wifi(context) ?: error("Wi-Fi unavailable")
                fun allowed() = auth.get() && current.hostConfirmed && current.host == host && !current.simulator &&
                    !current.busy && !current.discovering && current.originalRelease == release &&
                    owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) &&
                    ManagerLan.wifi(context)?.network == wifi.network && ManagerLan.onSubnet(context, host)
                check(allowed()) { "Confirm your PS5 connection and offline story mode" }
                val result = withContext(Dispatchers.IO) {
                    SocketPipe(host, timeoutMs = 3500, socket = wifi.network.socketFactory.createSocket()).use {
                        if (v06) {
                            val engine = V06Settings(release, MenuDiagnostics(it).v06SettingsIO())
                            val selected = V06Setting.entries.filter { row -> settings.any { it.feature == row.feature } }
                            val result = if (setting == null) engine.read(selected, ::allowed)
                                else engine.change(requireNotNull(prior?.v06), selected.single { it.feature == setting.feature }, value, ::allowed)
                            val merged = if (setting == null) result else requireNotNull(prior?.v06).let {
                                it.copy(values = it.values + result.values)
                            }
                            SettingsPageSample(merged.values.mapKeys { it.key.feature }, v06 = merged)
                        } else {
                            val engine = V05Settings(release, MenuDiagnostics(it).v05SettingsIO())
                            val selected = V05Setting.entries.filter { row -> settings.any { it.feature == row.feature } }
                            val result = if (setting == null) engine.read(selected, ::allowed)
                                else engine.change(requireNotNull(prior?.v05), selected.single { it.feature == setting.feature }, value, ::allowed)
                            val merged = if (setting == null) result else requireNotNull(prior?.v05).let {
                                it.copy(values = it.values + result.values)
                            }
                            SettingsPageSample(merged.values.mapKeys { it.key.feature }, v05 = merged)
                        }
                    }
                }
                if (allowed()) {
                    sample = result
                    message = if (setting == null) "Original settings read." else if (v06) "Original script state confirmed. Verify the effect in game." else "Setting readback confirmed. Verify the effect in game."
                } else sample = null
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                sample = null; consent = false; auth.set(false)
                message = e.message ?: "Request failed. Check the game before trying again."
            } finally { busy = false }
        }
    }
    LaunchedEffect(consent) { if (consent) run() }
    fun back() { auth.set(false); consent = false; sample = null; onBack() }
    BackHandler { back() }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            PageHeading(Icons.Outlined.Settings, "$category settings")
            GhostButton("Back to mods", { back() })
            Text("Experimental PS5 testing", color = Warn)
            Text("Mappings verified against your original ${ui.originalRelease?.profile?.release ?: "release"}. Every request validates the running menu before reading or writing. Gameplay effects still require physical testing. Close the PS5 menu before editing.", color = Muted)
            Row {
                Checkbox(consent, { consent = it; auth.set(it); if (!it) sample = null }, enabled = !busy && ui.hostConfirmed && !ui.simulator)
                Text(if (v06) "I am in offline story mode with no ViceOnline session" else "I am in offline story mode", color = Muted)
            }
            if (!ui.hostConfirmed) Text("Connect to your PS5 in Setup to read or edit settings.", color = Muted)
            Text(message, color = Muted)
            GhostButton("Refresh settings", { run() }, enabled = consent && !busy && ui.hostConfirmed && !ui.simulator)
        }
        items(settings, key = { it.feature }) { setting ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(setting.label, color = Cyan, modifier = Modifier.weight(1f))
                FavoriteStar(FavoriteGroup.LIVE, setting.feature, setting.label)
                Switch(sample?.values?.get(setting.feature) == 1, { run(setting, if (it) 1 else 0) },
                    enabled = consent && !busy && sample?.values?.containsKey(setting.feature) == true && ui.hostConfirmed && !ui.simulator)
            }
        }
    }
}
