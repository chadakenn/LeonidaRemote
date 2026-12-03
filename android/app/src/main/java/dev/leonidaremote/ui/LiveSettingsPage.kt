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
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.leonidaremote.AppModel
import dev.leonidaremote.AppUi
import dev.leonidaremote.research.B1Setting

@Composable
internal fun LiveSettingsPage(model: AppModel, ui: AppUi, initialCategory: String = "Player", initialSetting: B1Setting? = null, onBack: () -> Unit) {
    val research by model.research.ui.collectAsState()
    var confirmed by remember(ui.host, ui.hostConfirmed) { mutableStateOf(false) }
    val categories = remember { B1Setting.values().groupBy { it.category } }
    var category by remember(initialCategory) { mutableStateOf(initialCategory.takeIf { it in categories } ?: "Player") }
    DisposableEffect(ui.host, ui.hostConfirmed) {
        onDispose { model.research.clearLiveSettings() }
    }
    BackHandler { if (!research.busy) onBack() }
    val available = confirmed && ui.hostConfirmed && !ui.busy && !ui.discovering && !research.busy
    val snapshot = research.settingsSnapshot?.takeIf { research.settingsHost == ui.host }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        PageHeading(Icons.Outlined.Settings, "Live controls")
        GhostButton("Back", onBack, enabled = !research.busy)
        if (initialSetting != null) Text("Selected: ${initialSetting.label}", color = Cyan)
        Text("${B1Setting.values().size} original settings · v0.4b1 · Experimental", color = Cyan)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(confirmed, { confirmed = it; if (!it) model.research.clearLiveSettings() },
                enabled = ui.hostConfirmed && !research.busy)
            Text("I am in offline story mode", color = Muted)
        }
        Text("Close the original menu before phone commands. These controls read and change the original setting, not a saved preset. Gameplay effects still need checking.", color = Muted, fontSize = 12.sp)
        categories.keys.chunked(2).forEach { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                pair.forEach { name ->
                    FilterChip(category == name, { category = name; model.research.clearLiveSettings() },
                        { Text(name) }, modifier = Modifier.weight(1f), enabled = !research.busy, colors = chipColors())
                }
            }
        }
        Section(category) {
            NeonButton(if (research.busy) "Working…" else "Read category", { model.research.readLiveSettings(category) },
                modifier = Modifier.fillMaxWidth(), enabled = available)
            Text(research.settingsMessage, color = Muted, fontSize = 12.sp)
            categories.getValue(category).sortedBy { if (it == initialSetting) 0 else 1 }.forEach { setting ->
                val value = snapshot?.values?.get(setting)
                if (setting.values.size == 2) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(setting.label)
                            Text(value?.let { setting.values[it] } ?: "Unknown", color = if (value == null) Muted else Cyan, fontSize = 12.sp)
                        }
                        Switch(checked = value == 1, onCheckedChange = { model.research.changeLiveSetting(setting, if (it) 1 else 0) },
                            enabled = available && value != null)
                    }
                } else {
                    Text(setting.label + " · " + (value?.let { setting.values[it] } ?: "Unknown"))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        setting.values.forEachIndexed { index, label ->
                            FilterChip(value == index, { model.research.changeLiveSetting(setting, index) }, { Text(label) },
                                enabled = available && value != null, colors = chipColors())
                        }
                    }
                }
            }
        }
        Text("God Mode is on the Mods homepage. Spawn options configure future spawns only. Character, vehicle and weapon spawning, animation playback and one-shot actions are not enabled by this page.", color = Muted, fontSize = 12.sp)
    }
}
