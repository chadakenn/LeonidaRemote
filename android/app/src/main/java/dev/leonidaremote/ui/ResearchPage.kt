package dev.leonidaremote.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Science
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.leonidaremote.AppModel
import dev.leonidaremote.Tab

@Composable
fun ResearchPage(model: AppModel, importLog: (Array<String>) -> Unit) {
    val ui by model.research.ui.collectAsState()
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        PageHeading(Icons.Outlined.Science, "Diagnostics")
        GhostButton("Back to setup", { model.setTab(Tab.SETUP) })
        Text("Supported menu: v0.4b1", color = Cyan)
        Text(ui.banner, color = Muted, fontSize = 13.sp)
        NeonButton("Identify menu", model.research::identifyMenu, enabled = !ui.busy)
        ui.locate?.let {
            Text(if (it.status == "menu_identified" && it.menuVersion == "v0.4b1") "Leonida v0.4b1 identified"
                else if (it.status == "menu_identified") "Unsupported older menu: ${it.menuVersion}"
                else "Menu check: ${it.status.replace('_', ' ')}", color = Color.White)
        }
        Text("God Mode validation · v0.4b1", color = Cyan)
        Text(ui.b1GodMessage, color = Muted, fontSize = 13.sp)
        if (ui.b1GodValues.isNotBlank()) Text(ui.b1GodValues, color = Cyan)
        if (ui.b1GodStage < 3) NeonButton(
            when (ui.b1GodStage) { 0 -> "Record OFF"; 1 -> "Record ON"; else -> "Record final OFF" },
            model.research::recordB1God, enabled = !ui.busy)
        GhostButton("Reset God Mode test", model.research::resetB1God, enabled = !ui.busy)
        Text("Read-only test. No phone writes, no new payload launch. Hook counters remain unmapped.", color = Warn, fontSize = 12.sp)
        GhostButton("Import loader.log", { importLog(arrayOf("text/*", "*/*")) }, enabled = !ui.busy)
        ui.logSummary?.let { Text(it, color = Muted, fontSize = 12.sp) }
    }
}
