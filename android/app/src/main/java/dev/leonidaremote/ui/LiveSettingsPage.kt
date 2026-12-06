package dev.leonidaremote.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import dev.leonidaremote.AppModel
import dev.leonidaremote.AppUi
import dev.leonidaremote.research.B1Setting

@Composable
internal fun LiveSettingsPage(model: AppModel, ui: AppUi, initialCategory: String? = null, initialSetting: B1Setting? = null, onBack: () -> Unit) {
    val research by model.research.ui.collectAsState()
    val owner = LocalLifecycleOwner.current
    val categories = remember { B1Setting.values().groupBy { it.category } }
    var category by remember(initialCategory) { mutableStateOf(initialCategory?.takeIf { it in categories }) }
    var foreground by remember(owner) { mutableStateOf(owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) }
    var readPending by remember(ui.host, ui.hostConfirmed, initialCategory) { mutableStateOf(true) }
    var godReadPending by remember(ui.host, ui.hostConfirmed) { mutableStateOf(true) }
    DisposableEffect(owner, ui.host, ui.hostConfirmed) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
                foreground = false
                readPending = true
                model.research.clearLiveSettings()
                model.research.clearLiveGod()
            } else if (event == Lifecycle.Event.ON_RESUME) {
                foreground = true
                godReadPending = true
            }
        }
        owner.lifecycle.addObserver(observer)
        onDispose {
            owner.lifecycle.removeObserver(observer)
            model.research.clearLiveSettings()
            model.research.clearLiveGod()
        }
    }
    val selected = category
    val available = foreground && ui.hostConfirmed && !ui.busy && !ui.discovering && !research.busy
    // Automatically read the pinned game session on entry or foreground return. No polling or automatic retry.
    LaunchedEffect(selected, available, readPending, godReadPending) {
        if (selected != null && available && readPending) {
            readPending = false
            model.research.readLiveSettings(selected)
        } else if (selected == "Player" && available && !readPending && godReadPending) {
            godReadPending = false
            model.research.readLiveGod()
        }
    }
    fun back() {
        if (research.busy) return
        model.research.clearLiveSettings()
        model.research.clearLiveGod()
        if (selected != null && initialSetting == null && initialCategory == null) {
            category = null
            godReadPending = true
            readPending = true
        } else onBack()
    }
    BackHandler { back() }
    val snapshot = research.settingsSnapshot?.takeIf {
        research.settingsHost == ui.host && selected != null &&
            it.values.keys.toSet() == categories.getValue(selected).toSet()
    }
    // Each screen gets its own scroll state, starting at the top on category changes.
    key(selected) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            PageHeading(Icons.Outlined.Settings, selected ?: "Live controls")
            GhostButton(if (selected != null && initialCategory == null) "Back to categories" else "Back", { back() }, enabled = !research.busy)
            if (selected == null) {
                Text("${B1Setting.values().size + 1} original settings · v0.4b1", color = Cyan)
                Text("Choose a category. Current values load automatically.", color = Muted, fontSize = 13.sp)
                categories.entries.forEach { (name, settings) ->
                    GhostButton("$name  ·  ${settings.size + if (name == "Player") 1 else 0} settings  ›", {
                        model.research.clearLiveSettings()
                        model.research.clearLiveGod()
                        godReadPending = true
                        readPending = true
                        category = name
                    }, modifier = Modifier.fillMaxWidth(), enabled = !research.busy)
                }
            } else {
                if (!ui.hostConfirmed) Text("Confirm your PS5 connection in Setup.", color = Muted, fontSize = 13.sp)
                if (initialSetting != null) Text("Selected: ${initialSetting.label}", color = Cyan)
                Section(selected) {
                    if (selected == "Player") {
                        val god = research.liveGod?.takeIf { research.liveGodHost == ui.host }
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("God Mode", color = Color.White)
                                Text(if (god == null) "Unknown" else if (god.requested == 1) "On" else "Off", color = if (god == null) Muted else Cyan, fontSize = 12.sp)
                                if (god == null && !research.busy && !godReadPending) Text(research.liveGodMessage, color = Muted, fontSize = 12.sp)
                            }
                            FavoriteStar(FavoriteGroup.LIVE, "god", "God Mode")
                            Switch(checked = god?.requested == 1, onCheckedChange = { model.research.setLiveGod(it) }, enabled = available && god != null)
                        }
                    }
                    if (research.busy || snapshot == null) Text(
                        if (readPending && available) "Loading current values…" else research.settingsMessage,
                        color = Muted, fontSize = 12.sp)
                    else Text(research.settingsMessage, color = Cyan, fontSize = 12.sp)
                    categories.getValue(selected).sortedBy { if (it == initialSetting) 0 else 1 }.forEach { setting ->
                        val value = snapshot?.values?.get(setting)
                        if (setting.values.size == 2) {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(setting.label, color = Color.White)
                                    Text(value?.let { setting.values[it] } ?: if (research.busy) "Reading…" else "Unknown",
                                        color = if (value == null) Muted else Cyan, fontSize = 12.sp)
                                }
                                FavoriteStar(FavoriteGroup.LIVE, setting.name, setting.label)
                                Switch(checked = value == 1, onCheckedChange = { model.research.changeLiveSetting(setting, if (it) 1 else 0) },
                                    enabled = available && value != null)
                            }
                        } else {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Text(setting.label + " · " + (value?.let { setting.values[it] } ?: "Unknown"), color = Color.White, modifier = Modifier.weight(1f))
                                FavoriteStar(FavoriteGroup.LIVE, setting.name, setting.label)
                            }
                            setting.values.withIndex().toList().chunked(2).forEach { choices ->
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    choices.forEach { (index, label) ->
                                        FilterChip(value == index, { model.research.changeLiveSetting(setting, index) }, { Text(label) },
                                            modifier = Modifier.weight(1f), enabled = available && value != null, colors = chipColors())
                                    }
                                }
                            }
                        }
                    }
                    GhostButton("Refresh values", {
                        godReadPending = selected == "Player"
                        readPending = false
                        model.research.readLiveSettings(selected)
                    }, modifier = Modifier.fillMaxWidth(), enabled = available)
                }
                Text("Close the original menu before changing settings. Spawn options affect future spawns.", color = Muted, fontSize = 12.sp)
            }
        }
    }
}
