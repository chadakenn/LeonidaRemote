package dev.leonidaremote.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.leonidaremote.AppModel
import dev.leonidaremote.AppUi

@Composable
internal fun LiveGodCard(model: AppModel, ui: AppUi) {
    val research by model.research.ui.collectAsState()
    var confirmed by remember(ui.host, ui.hostConfirmed) { mutableStateOf(false) }
    DisposableEffect(ui.host, ui.hostConfirmed) {
        onDispose { model.research.clearLiveGod() }
    }
    val available = ui.hostConfirmed && !ui.busy && !ui.discovering && !research.busy
    val sample = research.liveGod?.takeIf { research.liveGodHost == ui.host }
    Section("Live God Mode · Experimental") {
        Text("Story mode only. Close the original menu and do not change it during a phone command.", color = Muted, fontSize = 12.sp)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked = confirmed, onCheckedChange = {
                confirmed = it
                if (!it) model.research.clearLiveGod()
            }, enabled = ui.hostConfirmed && !research.busy)
            Text("I am in offline story mode", color = Muted, fontSize = 13.sp)
        }
        Text(if (sample == null) "State: unknown" else if (sample.requested == 1) "God Mode: ON · 1/1" else "God Mode: OFF · 0/0", color = Cyan)
        Text(research.liveGodMessage, color = Muted, fontSize = 12.sp)
        GhostButton(if (research.busy) "Working…" else "Read current state", model.research::readLiveGod,
            enabled = confirmed && available)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            NeonButton("Turn ON", { model.research.setLiveGod(true) }, Modifier.weight(1f),
                enabled = confirmed && available && sample?.requested == 0)
            NeonButton("Turn OFF", { model.research.setLiveGod(false) }, Modifier.weight(1f),
                enabled = confirmed && available && sample?.requested == 1)
        }
        Text("State readback is not proof of invincibility. Verify on the TV. On failure, check the original menu and read again.", color = Warn, fontSize = 12.sp)
    }
}
