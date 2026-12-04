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
import dev.leonidaremote.research.*
import kotlinx.coroutines.*
import java.util.concurrent.atomic.AtomicBoolean

@Composable
internal fun V05SettingsPage(ui: AppUi, category: String, onBack: () -> Unit) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val current by rememberUpdatedState(ui)
    val auth = remember(ui.host, ui.originalRelease) { AtomicBoolean(false) }
    var consent by remember(ui.host, ui.originalRelease) { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var sample by remember(ui.host, ui.originalRelease, category) { mutableStateOf<V05SettingsSnapshot?>(null) }
    var message by remember { mutableStateOf("Confirm offline story mode to read settings.") }
    val settings = remember(category) { V05Setting.entries.filter { it.category == category } }
    DisposableEffect(owner, auth) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
                auth.set(false); consent = false; sample = null
            }
        }
        owner.lifecycle.addObserver(observer)
        onDispose { auth.set(false); owner.lifecycle.removeObserver(observer) }
    }
    fun run(setting: V05Setting? = null, value: Int = 0) {
        if (busy || !consent || !ui.hostConfirmed || ui.simulator || ui.busy || ui.discovering) return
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
                    ManagerLan.wifi(context)?.network == wifi.network && ManagerLan.onSubnet(context, host)
                check(allowed()) { "Confirm your PS5 connection and offline story mode" }
                val result = withContext(Dispatchers.IO) {
                    SocketPipe(host, timeoutMs = 3500, socket = wifi.network.socketFactory.createSocket()).use {
                        val engine = V05Settings(release, MenuDiagnostics(it).v05SettingsIO())
                        if (setting == null) engine.read(settings, ::allowed)
                        else engine.change(requireNotNull(prior), setting, value, ::allowed)
                    }
                }
                if (allowed()) {
                    sample = if (setting == null) result else prior!!.copy(values = prior.values + result.values)
                    message = if (setting == null) "Original settings read." else "Setting readback confirmed. Verify the effect in game."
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
            Text("Mappings verified against your original v0.5b. Gameplay effects still require physical testing. Close the PS5 menu before editing.", color = Muted)
            Row {
                Checkbox(consent, { consent = it; auth.set(it); if (!it) sample = null }, enabled = !busy && ui.hostConfirmed && !ui.simulator)
                Text("I am in offline story mode", color = Muted)
            }
            if (!ui.hostConfirmed) Text("Connect to your PS5 in Setup to read or edit settings.", color = Muted)
            Text(message, color = Muted)
            GhostButton("Refresh settings", { run() }, enabled = consent && !busy && ui.hostConfirmed && !ui.simulator)
        }
        items(settings, key = { it.feature }) { setting ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(setting.label, color = Cyan, modifier = Modifier.weight(1f))
                FavoriteStar(FavoriteGroup.LIVE, setting.feature, setting.label)
                Switch(sample?.values?.get(setting) == 1, { run(setting, if (it) 1 else 0) },
                    enabled = consent && !busy && sample?.values?.containsKey(setting) == true && ui.hostConfirmed && !ui.simulator)
            }
        }
    }
}
