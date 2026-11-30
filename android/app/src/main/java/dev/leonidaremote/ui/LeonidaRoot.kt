package dev.leonidaremote.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.leonidaremote.AppModel
import dev.leonidaremote.Tab
import dev.leonidaremote.bridge.Catalog
import dev.leonidaremote.bridge.ModCategory
import dev.leonidaremote.loader.ElfResidence
import dev.leonidaremote.loader.Presence

private val Bg = Color(0xFF07060E)
private val Card = Color(0xFF141226)
private val Purple = Color(0xFFC84BFF)
private val Cyan = Color(0xFF3DFFF3)
private val Muted = Color(0xFFB7B0D0)
private val Warn = Color(0xFFFFC36B)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LeonidaRoot(model: AppModel) {
    val ui by model.ui.collectAsState()
    val importLeonida = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) model.importLeonida(uri)
    }
    val importDebug = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) model.importDebugger(uri)
    }
    val importLog = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) model.research.importLog(uri)
    }
    MaterialTheme(colorScheme = darkColorScheme(primary = Purple, secondary = Cyan, background = Bg, surface = Card)) {
        Column(
            Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF120818), Bg))).padding(16.dp),
        ) {
            Text("LEONIDA", color = Cyan, fontWeight = FontWeight.Black, letterSpacing = 2.sp, fontSize = 12.sp)
            Text("Remote", color = Color.White, fontWeight = FontWeight.Black, fontSize = 28.sp)
            Text(ui.banner, color = Muted, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp, bottom = 10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
                Tab.entries.forEach { tab ->
                    FilterChip(selected = ui.tab == tab, onClick = { model.setTab(tab) }, label = { Text(tab.name.lowercase().replaceFirstChar { it.uppercase() }, fontSize = 11.sp) })
                }
            }
            Spacer(Modifier.height(10.dp))
            Box(Modifier.weight(1f)) {
                when (ui.tab) {
                    Tab.SETUP -> SetupPage(model, ui, { importLeonida.launch(arrayOf("*/*")) })
                    Tab.DASHBOARD -> DashboardPage(model, ui)
                    Tab.PAYLOADS -> PayloadPage(model, ui, { importLeonida.launch(arrayOf("*/*")) }, { importDebug.launch(arrayOf("*/*")) })
                    Tab.MODS -> ModsPage(model, ui)
                    Tab.UPDATES -> UpdatePage(model, ui)
                    Tab.RESEARCH -> ResearchPage(model) { importLog.launch(it) }
                    Tab.SETTINGS -> SettingsPage(model, ui)
                }
            }
        }
    }
}

@Composable
private fun SetupPage(model: AppModel, ui: dev.leonidaremote.AppUi, importLeonida: () -> Unit) {
    Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Section("1 · Console") {
            OutlinedTextField(ui.host, model::setHost, label = { Text("PS5 LAN address") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
            Text("Confirm the address before any probe. Discovery does not replace that confirmation.", color = Muted, fontSize = 12.sp)
            Button(onClick = model::confirmAndProbe, enabled = !ui.busy) { Text(if (ui.busy) "Working" else "Confirm and probe") }
        }
        Section("2 · Checklist") {
            if (ui.checklist.isEmpty()) Text("No probe yet.", color = Muted)
            ui.checklist.forEach { row ->
                val tone = when (row.presence) {
                    Presence.MISSING, Presence.INCOMPATIBLE -> Warn
                    Presence.NOT_REQUIRED, Presence.UNKNOWN -> Muted
                    else -> Cyan
                }
                Text("${row.id.name} · ${row.presence}", color = tone, fontWeight = FontWeight.Bold)
                Text("Installed ${row.installed} · running ${row.running}", color = Muted, fontSize = 12.sp)
                Text(row.detail, color = Color.White, fontSize = 13.sp)
                row.version?.let { Text("Version $it", color = Muted, fontFamily = FontFamily.Monospace, fontSize = 12.sp) }
            }
        }
        Section("3 · Install plan") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(ui.storeElfldr, model::setStoreElfldr)
                Text("Also store the pinned elfldr build. It is not launched.", color = Color.White)
            }
            Button(onClick = importLeonida) { Text("Import Leonida ELF") }
            ui.phoneLeonida?.let { Text("${it.name} · ${it.size} bytes · ${it.sha256}", color = Muted, fontFamily = FontFamily.Monospace, fontSize = 11.sp) }
            ui.plan?.steps?.forEach { step ->
                Text("${step.action} · ${step.id.name}", color = Purple, fontWeight = FontWeight.SemiBold)
                Text(step.detail, color = Color.White, fontSize = 13.sp)
                step.asset?.let {
                    Text("${it.filename} · ${it.version} · ${it.license}", color = Muted, fontSize = 11.sp)
                    Text(it.httpsUrl, color = Cyan, fontSize = 11.sp)
                }
            }
            ui.plan?.blockedReason?.let { Text(it, color = Warn) }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(ui.planConfirmed, model::setPlanConfirmed)
                Text("I confirm these transfers. Do not launch Leonida.", color = Color.White)
            }
            Button(onClick = model::runConfirmedPlan, enabled = ui.planConfirmed && !ui.busy, colors = ButtonDefaults.buttonColors(containerColor = Purple)) {
                Text("Run confirmed plan")
            }
            if (ui.busy) Button(onClick = model::cancelTransfer) { Text("Cancel transfer") }
            ui.progress?.let { Text(it, color = Cyan) }
        }
    }
}

@Composable
private fun DashboardPage(model: AppModel, ui: dev.leonidaremote.AppUi) {
    Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Section("Quick launch") {
            Text("Foreground game: ${ui.debugger?.foregroundName ?: "not reported"} · ${ui.debugger?.foregroundTitle ?: ""}", color = Muted)
            Text("Story-mode control is a separate confirmation. Seeing a game does not enable Leonida.", color = Warn, fontSize = 12.sp)
            CheckRow("ps5debug is running (this app cannot detect that by itself)", ui.ps5debugAck, model::setDebugAck)
            CheckRow("I can control the character in story mode", ui.storyReady, model::setStory)
            CheckRow("Other game patches are off. Their absence is not detected.", ui.patchAck, model::setPatchAck)
            Button(onClick = model::launchDebugger, enabled = !ui.busy) { Text("Launch ps5debug explicitly") }
            Button(onClick = model::launchLeonida, enabled = !ui.busy && ui.storyReady && ui.ps5debugAck && ui.patchAck) {
                Text("Launch Leonida")
            }
            if (ui.busy) Button(onClick = model::cancelTransfer) { Text("Cancel") }
            if (ui.residence == ElfResidence.PHONE_STORAGE && ui.sawPhoneBytes) {
                CheckRow("I confirm another phone transfer this session", ui.phoneResendAck, model::setPhoneResendAck)
            }
            Text("Acceptance from Payload Manager is not the menu-loaded notice.", color = Muted, fontSize = 12.sp)
            Text("Quick actions stay on this phone until a bridge confirms them.", color = Muted, fontSize = 12.sp)
            val quick = ui.favorites.mapNotNull { Catalog.find(it) }.ifEmpty { ui.quickSlots.mapNotNull { Catalog.find(it) } }
            quick.forEach { mod ->
                Button(onClick = { model.activateMod(mod) }, enabled = !ui.busy) { Text(mod.title) }
            }
        }
        Section("Debugger") {
            val d = ui.debugger
            Text(d?.detail ?: "No read-only debugger query yet.", color = Color.White)
            d?.firmwareLabel?.let { Text("Firmware reported $it", color = Cyan) }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PayloadPage(model: AppModel, ui: dev.leonidaremote.AppUi, importLeonida: () -> Unit, importDebug: () -> Unit) {
    Column(Modifier.fillMaxSize()) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(ui.residence == ElfResidence.PS5_STORAGE, { model.setResidence(ElfResidence.PS5_STORAGE) }, { Text("PS5 storage") })
            FilterChip(ui.residence == ElfResidence.PHONE_STORAGE, { model.setResidence(ElfResidence.PHONE_STORAGE) }, { Text("Phone") })
        }
        Text("PS5 storage is preferred after you configure Payload Manager. Phone mode sends the ELF to port ${ui.loaderPort} and does not prove the loader protocol.", color = Muted, fontSize = 12.sp, modifier = Modifier.padding(vertical = 8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = importLeonida) { Text("Import Leonida") }
            Button(onClick = importDebug) { Text("Import debugger") }
        }
        if (ui.residence == ElfResidence.PHONE_STORAGE && ui.sawPhoneBytes) {
            CheckRow("Confirm a second phone send. The first one is not retried by itself.", ui.phoneResendAck, model::setPhoneResendAck)
        }
        ui.progress?.let { Text(it, color = Cyan, modifier = Modifier.padding(top = 6.dp)) }
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(top = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(ui.payloads, key = { it.launchIdentity ?: it.filename }) { payload ->
                val selected = payload.launchIdentity == ui.selectedIdentity
                Column(
                    Modifier.fillMaxWidth().background(Card, RoundedCornerShape(16.dp)).border(1.dp, if (selected) Cyan else Color(0xFF3A3458), RoundedCornerShape(16.dp)).clickable { payload.launchIdentity?.let(model::selectPayload) }.padding(12.dp),
                ) {
                    Text(payload.label, color = Color.White, fontWeight = FontWeight.Bold)
                    Text(payload.launchIdentity ?: "No identity", color = Cyan, fontFamily = FontFamily.Monospace, fontSize = 12.sp)
                    Text("${payload.kind ?: "entry"} · ${payload.filename}", color = Muted, fontSize = 12.sp)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ModsPage(model: AppModel, ui: dev.leonidaremote.AppUi) {
    var category by remember { mutableStateOf<ModCategory?>(null) }
    Column(Modifier.fillMaxSize()) {
        Text(ui.modBanner, color = Muted, fontSize = 12.sp)
        OutlinedTextField(ui.query, model::setQuery, label = { Text("Search mods") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FilterChip(category == null, { category = null }, { Text("All") })
            ModCategory.entries.forEach { entry ->
                FilterChip(category == entry, { category = entry }, { Text(entry.name.lowercase().replaceFirstChar { it.uppercase() }) })
            }
            FilterChip(false, { model.setQuery(if (ui.query == "fav:") "" else "fav:") }, { Text("Favorites ${ui.favorites.size}") })
        }
        Button(onClick = model::refreshBridge) { Text("Refresh bridge status") }
        LazyColumn(Modifier.weight(1f)) {
            items(
                model.mods().filter { mod ->
                    (category == null || mod.category == category) &&
                        (if (ui.query.startsWith("fav:")) mod.id in ui.favorites else ui.query.isBlank() || mod.title.contains(ui.query, true) || mod.id.contains(ui.query, true))
                },
            ) { mod ->
                val on = ui.modState[mod.id] == true
                val favorite = mod.id in ui.favorites
                Column(
                    Modifier.fillMaxWidth().padding(vertical = 6.dp).background(Card, RoundedCornerShape(16.dp)).clickable { model.activateMod(mod) }.padding(12.dp),
                ) {
                    Text(mod.title, color = Color.White, fontWeight = FontWeight.Bold)
                    Text(mod.id, color = Cyan, fontFamily = FontFamily.Monospace, fontSize = 11.sp)
                    Text(if (mod.onWire) "Protocol v1" else "Phone only · not sent", color = if (on) Cyan else Muted, fontSize = 12.sp)
                    Text(mod.detail, color = Muted, fontSize = 12.sp)
                    Text(
                        if (favorite) "Unpin favorite" else "Pin favorite",
                        color = Purple,
                        modifier = Modifier.clickable { model.toggleFavorite(mod.id) }.padding(top = 4.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun UpdatePage(model: AppModel, ui: dev.leonidaremote.AppUi) {
    Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        CheckRow("Menu is in use", ui.menuInUse, model::setMenuInUse)
        Button(onClick = model::refreshUpdates) { Text("Check pinned updates") }
        if (ui.offers.isEmpty()) Text("No offers loaded. A check does not download or launch anything.", color = Muted)
        ui.offers.forEach { offer ->
            Section(offer.kind.name) {
                Text(offer.detail, color = Color.White)
                Text("${offer.available.filename} · SHA-256 ${offer.available.sha256}", color = Muted, fontSize = 11.sp)
                Text(offer.available.sourcePage, color = Cyan, fontSize = 11.sp)
                Text(offer.available.license, color = Muted, fontSize = 11.sp)
                if (offer.kind == dev.leonidaremote.loader.UpdateKind.PINNED_UPDATE || offer.kind == dev.leonidaremote.loader.UpdateKind.ROLLBACK) {
                    Button(onClick = { model.applyOffer(offer) }, enabled = !ui.busy && !ui.menuInUse && !ui.storyReady) {
                        Text(if (offer.kind.name == "ROLLBACK") "Keep both and store older pin" else "Download and store pin")
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsPage(model: AppModel, ui: dev.leonidaremote.AppUi) {
    var managerPort by remember(ui.managerPort) { mutableStateOf(ui.managerPort.toString()) }
    var loaderPort by remember(ui.loaderPort) { mutableStateOf(ui.loaderPort.toString()) }
    Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Simulator", color = Color.White, modifier = Modifier.weight(1f))
            Switch(ui.simulator, model::setSimulator)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Haptics", color = Color.White, modifier = Modifier.weight(1f))
            Switch(ui.haptics, model::setHaptics)
        }
        OutlinedTextField(ui.bridgeToken, model::setToken, label = { Text("Bridge pairing token") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(managerPort, { managerPort = it }, label = { Text("Payload Manager port") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
        OutlinedTextField(loaderPort, { loaderPort = it }, label = { Text("ELF loader port") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
        Button(onClick = {
            model.setManagerPort(managerPort)
            model.setLoaderPort(loaderPort)
        }) { Text("Save ports") }
        Text("Bridge port stays 8765. Cleartext HTTP is for a trusted isolated LAN. Do not port-forward these services. Payload Manager's browser header is not a password. The pairing token is stored with encrypted preferences when the device keystore allows it.", color = Muted, fontSize = 12.sp)
        Text("Story-mode confirmation is forgotten when the app process ends and never launches Leonida by itself. Discovery does not replace confirming the address.", color = Warn, fontSize = 12.sp)
        Text("Favorites: ${ui.favorites.size}. Quick actions: ${ui.quickSlots.joinToString()}", color = Muted, fontSize = 12.sp)
    }
}

@Composable
private fun Section(title: String, body: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().background(Card, RoundedCornerShape(18.dp)).padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(title, color = Purple, fontWeight = FontWeight.Bold)
        body()
    }
}

@Composable
private fun CheckRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Checkbox(checked, onChange)
        Text(label, color = Color.White, fontSize = 13.sp)
    }
}
