package dev.leonidaremote.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import android.content.Intent
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.border
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Science
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.leonidaremote.AppModel
import dev.leonidaremote.Tab

private val CardShape = RoundedCornerShape(16.dp)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ResearchPage(model: AppModel, importLog: (Array<String>) -> Unit) {
    val ui by model.research.ui.collectAsState()
    val context = LocalContext.current
    val categories = listOf("all") + (ui.catalog?.features?.map { it.category }?.distinct().orEmpty())
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 14.dp, end = 14.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            PageHeading(Icons.Outlined.Science, "Research")
            GhostButton("Back to setup", { model.setTab(Tab.SETUP) })
            Text(ui.banner, color = Muted, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))
            Text("Read only. A match does not turn mods on.", color = Warn, fontSize = 12.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
                NeonButton("Identify menu", model.research::identifyMenu, enabled = !ui.busy)
                NeonButton("Sample readiness", model.research::sampleReadiness, enabled = !ui.busy)
            }
            ui.locate?.let { Text("Menu check: ${it.status}. A match does not change the game.", color = Color.White) }
            ui.readiness?.let { Text("Readiness: ${it.status}. Live controls stay off.", color = Color.White) }
            Text("God mode observation: ${ui.sync.status}. requested=${ui.sync.requested}. tracked=${ui.sync.tracked}. effect=${ui.sync.observedGameEffect}.", color = Cyan, fontSize = 13.sp)
            Text("Stale or unknown is not OFF. Tracked state is not verified invulnerability.", color = Muted, fontSize = 12.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NeonButton("Import loader.log", { importLog(arrayOf("text/*", "*/*")) }, enabled = !ui.busy)
                NeonButton("Observe God mode", model.research::observeGodMode, enabled = !ui.busy)
            }
            ui.logSummary?.let { Text(it, color = Muted, fontFamily = FontFamily.Monospace, fontSize = 11.sp) }
            Text("PS5 validation", color = Purple, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 10.dp))
            Text(ui.validationDetail, color = Color.White, fontSize = 13.sp)
            Text("Result: ${ui.validationStatus}. This does not enable live controls.", color = Muted, fontSize = 12.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
                NeonButton("Record this stage", model.research::recordValidationStage, enabled = !ui.busy)
                GhostButton("Reset", model.research::resetValidation, enabled = !ui.busy)
            }
            ui.validationJson?.let { json ->
                NeonButton("Share report", {
                    val send = Intent(Intent.ACTION_SEND).apply {
                        type = "application/json"
                        putExtra(Intent.EXTRA_TEXT, json)
                    }
                    context.startActivity(Intent.createChooser(send, "Validation report"))
                }, modifier = Modifier.padding(top = 6.dp))
            }
        }
        item {
            Text("Typed simulator", color = Purple, fontWeight = FontWeight.Bold)
            Text(ui.simLine, color = Color.White, fontSize = 13.sp)
            Text("These 13 controls update an in-phone session only. They are not bridge commands and not console writes.", color = Muted, fontSize = 12.sp)
        }
        items(model.research.specs(), key = { "spec-${it.id}" }) { spec ->
            Column(
                Modifier.fillMaxWidth().background(Card, CardShape).border(1.dp, Line, CardShape).clickable { model.research.simulate(spec) }.padding(10.dp),
            ) {
                Text(spec.id, color = Color.White, fontWeight = FontWeight.Bold)
                Text(
                    when (spec.kind) {
                        "integer" -> "integer ${spec.minimum}–${spec.maximum} step ${spec.step}. Simulated."
                        "choice" -> "choice preset, not a verified remote argument. Simulated."
                        "action" -> "action. A value is rejected. Simulated."
                        else -> "toggle. Simulated separately from player and vehicle god mode."
                    },
                    color = Muted,
                    fontSize = 12.sp,
                )
            }
        }
        item {
            Text("Static catalog", color = Purple, fontWeight = FontWeight.Bold)
            Text("Preview metadata from the pinned v0.3 beta profile. Rows cannot be executed.", color = Muted, fontSize = 12.sp)
            OutlinedTextField(ui.query, model.research::setQuery, label = { Text("Search catalog") }, modifier = Modifier.fillMaxWidth(), singleLine = true, colors = fieldColors())
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                categories.forEach { category ->
                    FilterChip(ui.category == category, { model.research.setCategory(category) }, { Text(category, fontSize = 11.sp) })
                }
            }
        }
        items(model.research.features(), key = { it.id }) { feature ->
            Column(Modifier.fillMaxWidth().background(Card, CardShape).border(1.dp, Line, CardShape).padding(10.dp)) {
                Text(feature.label, color = Color.White, fontWeight = FontWeight.Bold)
                Text("${feature.id} · ${feature.kind} · ${feature.category}", color = Cyan, fontFamily = FontFamily.Monospace, fontSize = 11.sp)
                Text("live_enabled=${feature.liveEnabled}. evidence=${feature.evidence}.", color = if (feature.liveEnabled) Warn else Muted, fontSize = 12.sp)
                if (feature.symbols.isNotEmpty()) Text(feature.symbols.joinToString(), color = Muted, fontSize = 11.sp)
            }
        }
        item {
            val characters = ui.characters
            Text("Character preview", color = Purple, fontWeight = FontWeight.Bold)
            if (characters == null) {
                Text("No character preview loaded.", color = Muted)
            } else {
                Text(
                    "${characters.modelCount} model labels, ${characters.uniqueDisplayNames} unique names. " +
                        "Animations advertised ${characters.animationAdvertisedCount}; full records decoded=${characters.fullAnimationRecordsDecoded}.",
                    color = Color.White,
                    fontSize = 13.sp,
                )
                Text("Wardrobe groups on offer: " + characters.wardrobeGroups.filter { it != "Body (do not offer)" }.joinToString(), color = Muted, fontSize = 12.sp)
                Text("Excluded: Body (do not offer).", color = Warn, fontSize = 12.sp)
                characters.modelCategories.forEach { Text("${it.label} · ${it.count}", color = Muted, fontSize = 12.sp) }
            }
        }
        item {
            val selections = ui.selections
            Text("Vehicle and weather preview", color = Purple, fontWeight = FontWeight.Bold)
            if (selections == null) {
                Text("No selection preview loaded.", color = Muted)
            } else {
                Text("Weather labels are display metadata. A row index is not a remote command.", color = Muted, fontSize = 12.sp)
                Text(selections.weatherPresets.joinToString(), color = Color.White, fontSize = 12.sp)
                Text("Customization: " + selections.customizationGroups.joinToString(), color = Muted, fontSize = 12.sp)
            }
        }
        items(ui.selections?.vehicleClasses.orEmpty(), key = { "veh-${it.label}" }) { klass ->
            Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                Text("${klass.label} · ${klass.count}", color = Color.White)
                val names = if (klass.staticNames.isEmpty()) "no static names" else klass.staticNames.joinToString()
                Text("$names. ${klass.runtimeNamesPending} runtime names pending and not invented.", color = Muted, fontSize = 12.sp)
            }
        }
    }
}
