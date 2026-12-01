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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.outlined.DirectionsRun
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.DirectionsCar
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import dev.leonidaremote.AppModel
import dev.leonidaremote.Tab
import dev.leonidaremote.bridge.Catalog
import dev.leonidaremote.bridge.ModCategory
import dev.leonidaremote.bridge.ModDefinition
import dev.leonidaremote.bridge.ModKind
import dev.leonidaremote.loader.ElfResidence
import dev.leonidaremote.loader.Presence
import dev.leonidaremote.loader.StartupAction
import dev.leonidaremote.research.DisplayLibraries

private data class QuickAction(val id: String, val title: String, val subtitle: String, val icon: ImageVector)

private val QuickActions = listOf(
    QuickAction("player.god", "God Mode", "Invincibility for your player.", Icons.Outlined.Shield),
    QuickAction("player.never_wanted", "Never Wanted", "Prevent police from seeking you.", Icons.Outlined.Star),
    QuickAction("player.super_jump", "Super Jump", "Jump much higher than normal.", Icons.AutoMirrored.Outlined.DirectionsRun),
    QuickAction("vehicle.god", "Vehicle God Mode", "Make your current vehicle indestructible.", Icons.Outlined.DirectionsCar),
    QuickAction("world.teleport_waypoint", "Teleport to Waypoint", "Instantly move your player to the set waypoint.", Icons.Outlined.LocationOn),
)

private val QuickIds = QuickActions.map { it.id }.toSet()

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
    val uploadElf = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) model.uploadSelectedElf(uri)
    }
    val importLog = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) model.research.importLog(uri)
    }
    val density = LocalDensity.current
    val keyboardOpen = WindowInsets.ime.getBottom(density) > 0
    val navInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val barHeight = 63.dp
    val collapsePx = remember { mutableFloatStateOf(0f) }
    val collapseMax = with(density) { (164.dp - 92.dp).toPx() }
    androidx.compose.runtime.LaunchedEffect(ui.tab) { collapsePx.floatValue = 0f }
    val collapseScroll = remember(collapseMax) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (available.y >= 0f || collapseMax <= 0f) return Offset.Zero
                val previous = collapsePx.floatValue
                val next = (previous - available.y).coerceIn(0f, collapseMax)
                val used = next - previous
                collapsePx.floatValue = next
                return Offset(0f, -used)
            }

            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (available.y <= 0f || collapseMax <= 0f) return Offset.Zero
                val previous = collapsePx.floatValue
                val next = (previous - available.y).coerceIn(0f, collapseMax)
                val used = previous - next
                collapsePx.floatValue = next
                return Offset(0f, used)
            }
        }
    }
    MaterialTheme(colorScheme = darkColorScheme(primary = Purple, secondary = Cyan, background = Bg, surface = Card)) {
        Box(Modifier.fillMaxSize().background(Bg)) {
            Column(Modifier.fillMaxSize()) {
                LeonidaHeader(if (ui.managerOpen) 1f else collapsePx.floatValue / collapseMax)
                Box(
                    Modifier.weight(1f).fillMaxWidth().nestedScroll(collapseScroll).imePadding()
                        .padding(bottom = if (keyboardOpen) 0.dp else barHeight + navInset + 8.dp),
                ) {
                    if (ui.managerOpen) ManagerPage(ui, model::closeManager, { model.setTab(Tab.SETUP) })
                    else when (ui.tab) {
                        Tab.SETUP -> SetupPage(model, ui, { importLeonida.launch(arrayOf("*/*")) })
                        Tab.DASHBOARD -> DashboardPage(model, ui)
                        Tab.PAYLOADS -> PayloadPage(model, ui, { importLeonida.launch(arrayOf("*/*")) }, { importDebug.launch(arrayOf("*/*")) }, { uploadElf.launch(arrayOf("*/*")) })
                        Tab.MODS -> ModsPage(model, ui)
                        Tab.UPDATES -> UpdatePage(model, ui)
                        Tab.RESEARCH -> ResearchPage(model) { importLog.launch(it) }
                        Tab.SETTINGS -> SettingsPage(model, ui)
                    }
                }
            }
            if (!keyboardOpen) {
                LeonidaBottomBar(
                    ui.tab,
                    { model.setTab(it) },
                    Modifier.align(Alignment.BottomCenter).navigationBarsPadding().requiredHeight(barHeight),
                )
            }
        }
    }
}

@Composable
private fun SetupPage(model: AppModel, ui: dev.leonidaremote.AppUi, importLeonida: () -> Unit) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        var details by remember { mutableStateOf(false) }
        var manualAddress by remember { mutableStateOf(false) }
        PageHeading(Icons.Outlined.Settings, "Setup")
        val legacyManagerBanner = ui.banner.startsWith("An older Payload Manager answered /version")
        Text(if (legacyManagerBanner && !details) "Payload Manager ${ui.probe?.version ?: "detected"} connected." else ui.banner, color = Muted, fontSize = 13.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            GhostButton("Diagnostics", { model.setTab(Tab.RESEARCH) })
            GhostButton("Settings", { model.setTab(Tab.SETTINGS) })
        }
        Section("Connect your PS5") {
            NeonButton(if (ui.discovering) "Searching…" else "Find my PS5", model::discoverPs5, enabled = !ui.busy && !ui.discovering)
            ui.discoveryMessage?.let { message ->
                Text(if (ui.hostConfirmed && !ui.discovering && ui.host in ui.discoveredHosts) "PS5 found. Address saved." else message, color = Muted, fontSize = 12.sp)
            }
            if (ui.savedHosts.isNotEmpty()) {
                Text("Saved consoles", color = Purple, fontWeight = FontWeight.SemiBold)
                ui.savedHosts.sorted().forEach { host ->
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        GhostButton(if (host == ui.host) "$host • Selected" else "Select $host", { model.setHost(host) }, enabled = !ui.busy && !ui.discovering)
                        if (host != ui.host) GhostButton("Forget", { model.forgetSavedHost(host) }, enabled = !ui.busy)
                    }
                }
            }
            val newHosts = ui.discoveredHosts.distinct().filterNot { it in ui.savedHosts }
            if (newHosts.isNotEmpty() && ui.savedHosts.isNotEmpty()) Text("Newly discovered consoles", color = Purple, fontWeight = FontWeight.SemiBold)
            newHosts.forEach { host ->
                GhostButton(if (host == ui.host) "$host • Selected" else "Select $host", { model.setHost(host) }, enabled = !ui.busy && !ui.discovering)
            }
            if (ui.host.isNotBlank() && ui.host !in ui.discoveredHosts && ui.host !in ui.savedHosts) {
                Text("PS5 address: ${ui.host}", color = Cyan, fontSize = 13.sp)
            }
            if (ui.host.isNotBlank()) {
                NeonButton(if (ui.busy) "Connecting…" else if (ui.hostConfirmed) "Check connection" else "Save and connect", model::confirmAndProbe, enabled = !ui.busy && !ui.discovering)
            }
            GhostButton(if (manualAddress) "Hide manual address" else "Enter IP manually", { manualAddress = !manualAddress })
            if (manualAddress) {
                OutlinedTextField(ui.host, model::setHost, enabled = !ui.busy && !ui.discovering, label = { Text("PS5 IP address") }, modifier = Modifier.fillMaxWidth(), singleLine = true, colors = fieldColors())
                Text("Find the IP address in your PS5 network settings.", color = Muted, fontSize = 12.sp)
            }
            Text(startupLabel(ui), color = Color.White, fontSize = 13.sp)
            if (details) Text(ui.startupDetail, color = Muted, fontSize = 12.sp)
            if (ui.storyPrompt) {
                Text("Confirm you can control your character and other game patches are off.", color = Warn, fontSize = 12.sp)
                NeonButton("Confirm and continue", model::confirmStartupOnce, enabled = !ui.busy)
            }
        }
        Section("Connection status") {
            if (ui.checklist.isEmpty()) Text("Connect your PS5 to check its status.", color = Muted)
            ui.checklist.filter { details || it.id != dev.leonidaremote.loader.ComponentId.OPTIONAL_BRIDGE }.forEach { row ->
                val tone = when (row.presence) {
                    Presence.MISSING, Presence.INCOMPATIBLE -> Warn
                    Presence.NOT_REQUIRED, Presence.UNKNOWN -> Muted
                    else -> Cyan
                }
                Text("${componentLabel(row.id)} · ${presenceLabel(row.presence)}", color = tone, fontWeight = FontWeight.Bold)
                if (details) {
                    Text(row.detail, color = Color.White, fontSize = 13.sp)
                    row.version?.let { Text("Version $it", color = Muted, fontSize = 12.sp) }
                }
            }
        }
        GhostButton(if (details) "Hide technical details" else "Show technical details", { details = !details })
        Section("Install Leonida") {
            if (details) CheckRow("Also store the compatible ELF loader", ui.storeElfldr, model::setStoreElfldr)
            NeonButton("Import Leonida ELF", importLeonida)
            ui.phoneLeonida?.let { Text("Imported: ${it.name}", color = Cyan, fontSize = 13.sp); if (details) Text(it.sha256, color = Muted, fontFamily = FontFamily.Monospace, fontSize = 11.sp) }
            ui.plan?.steps?.forEach { step ->
                Text("${planLabel(step.action)} · ${componentLabel(step.id)}", color = Purple, fontWeight = FontWeight.SemiBold)
                if (details) Text(step.detail, color = Color.White, fontSize = 13.sp)
                if (details) step.asset?.let {
                    Text("${it.filename} · ${it.version} · ${it.license}", color = Muted, fontSize = 11.sp)
                    Text(it.httpsUrl, color = Cyan, fontSize = 11.sp)
                }
            }
            ui.plan?.blockedReason?.let { Text(it, color = Warn) }
            CheckRow("Allow the listed files to be stored on my PS5", ui.planConfirmed, model::setPlanConfirmed)
            NeonButton("Install files", model::runConfirmedPlan, enabled = ui.plan != null && ui.planConfirmed && !ui.busy)
            if (ui.busy) GhostButton("Cancel transfer", model::cancelTransfer)
            ui.progress?.let { Text(it, color = Cyan) }
        }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun DashboardPage(model: AppModel, ui: dev.leonidaremote.AppUi) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        var advanced by remember { mutableStateOf(false) }
        PageHeading(Icons.Outlined.GridView, "Dashboard")
        ConnectionCard(ui) { connect(model, ui) }
        NeonButton("Payload Manager", model::openManager, enabled = !ui.busy && !ui.discovering)
        Section("Automatic startup") {
            Text(startupLabel(ui), color = Color.White)
            ui.progress?.let { Text(it, color = Cyan, fontSize = 12.sp) }
            if (ui.hostConfirmed) Text(if (ui.debugger?.foregroundTitle == "PPSA38500") "GTA VI detected" else "Game not confirmed", color = Muted)
            if (ui.startupAction == StartupAction.READY) {
                Text("Leonida was verified. Remote controls still require validation.", color = Muted, fontSize = 12.sp)
                NeonButton("Open mods", { model.setTab(Tab.MODS) })
            }
            if (ui.storyPrompt) Text("Enter story mode and disable other game patches before continuing.", color = Warn, fontSize = 12.sp)
            if (ui.storyPrompt) {
                Text("Confirm once per session.", color = Muted, fontSize = 12.sp)
                NeonButton("Confirm and continue", model::confirmStartupOnce, enabled = !ui.busy)
            }
        }
        GhostButton(if (advanced) "Hide troubleshooting" else "Troubleshooting", { advanced = !advanced })
        if (advanced) Section("Manual controls") {
            Text("Use manual launch only if Leonida is not already running.", color = Muted, fontSize = 12.sp)
            CheckRow("ps5debug answered with protocol 1.3", ui.ps5debugAck, model::setDebugAck)
            CheckRow("I can control the character in story mode", ui.storyReady, model::setStory)
            CheckRow("Other game patches are off. Their absence is not detected.", ui.patchAck, model::setPatchAck)
            NeonButton("Start ps5debug", model::launchDebugger, enabled = !ui.busy && ui.hostConfirmed && ui.debugger?.reachable != true)
            NeonButton("Launch Leonida", model::launchLeonida, enabled = !ui.busy && ui.hostConfirmed && ui.storyReady && ui.ps5debugAck && ui.patchAck && ui.startupAction != StartupAction.READY && ui.startupAction != StartupAction.WAIT_MENU)
            if (ui.busy) GhostButton("Cancel", model::cancelTransfer)
            if (ui.residence == ElfResidence.PHONE_STORAGE && ui.sawPhoneBytes) {
                CheckRow("I confirm another phone transfer this session", ui.phoneResendAck, model::setPhoneResendAck)
            }
            Text("Acceptance from Payload Manager is not the menu-loaded notice.", color = Muted, fontSize = 12.sp)
            GhostButton("Open diagnostics", { model.setTab(Tab.RESEARCH) })
        }
        if (advanced) Section("Debugger") {
            Text(ui.startupDetail, color = Muted, fontSize = 12.sp)
            val d = ui.debugger
            Text(d?.detail ?: "No read-only debugger query yet.", color = Color.White)
            d?.firmwareLabel?.let { Text("Firmware reported $it", color = Cyan) }
        }
        Spacer(Modifier.height(8.dp))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PayloadPage(model: AppModel, ui: dev.leonidaremote.AppUi, importLeonida: () -> Unit, importDebug: () -> Unit, uploadElf: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(horizontal = 14.dp)) {
        PageHeading(Icons.Outlined.Code, "Payloads")
        if (ui.sharedPayload != null) {
            Text("A shared file is ready to upload. Confirm the console before sending.", color = Cyan, fontSize = 13.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NeonButton("Upload shared file", model::uploadSharedPayload, enabled = ui.hostConfirmed && !ui.busy && !ui.discovering)
                GhostButton("Discard", model::discardSharedPayload)
            }
        }
        NeonButton("Open Payload Manager", model::openManager, enabled = !ui.busy && !ui.discovering)
        NeonButton(if (ui.uploading) "Uploading…" else "Upload ELF to PS5", uploadElf, enabled = !ui.busy)
        Text("Choose a file to store on your PS5. Existing files are kept. Upload does not launch the file.", color = Muted, fontSize = 12.sp, modifier = Modifier.padding(vertical = 4.dp))
        ui.uploadMessage?.let { Text(it, color = Color.White, fontSize = 13.sp, modifier = Modifier.padding(vertical = 4.dp)) }
        if (!ui.hostConfirmed) GhostButton("Connect PS5", { model.setTab(Tab.SETUP) })
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                ui.residence == ElfResidence.PS5_STORAGE,
                { model.setResidence(ElfResidence.PS5_STORAGE) },
                { Text("PS5 storage") },
                colors = chipColors(),
            )
            FilterChip(
                ui.residence == ElfResidence.PHONE_STORAGE,
                { model.setResidence(ElfResidence.PHONE_STORAGE) },
                { Text("Phone") },
                colors = chipColors(),
            )
        }
        Text(
            "Use PS5 storage for normal startup. Phone storage is for direct file transfers.",
            color = Muted,
            fontSize = 12.sp,
            modifier = Modifier.padding(vertical = 8.dp),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            NeonButton("Import Leonida", importLeonida, enabled = !ui.busy)
            GhostButton("Import debugger", importDebug, enabled = !ui.busy)
        }
        ui.phoneLeonida?.let { Text("Imported on phone: ${it.name}", color = Cyan, fontSize = 12.sp) }
        ui.phoneDebugger?.let { Text("Imported on phone: ${it.name}", color = Cyan, fontSize = 12.sp) }
        Text(ui.banner, color = Muted, fontSize = 12.sp)
        if (ui.residence == ElfResidence.PHONE_STORAGE && ui.sawPhoneBytes) {
            CheckRow("Allow another transfer this session", ui.phoneResendAck, model::setPhoneResendAck)
        }
        ui.progress?.let { Text(it, color = Cyan, modifier = Modifier.padding(top = 6.dp)) }
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(top = 8.dp, bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (ui.recentUploads.isNotEmpty()) item {
                Text("Recent confirmed uploads", color = Purple, fontWeight = FontWeight.Bold)
                ui.recentUploads.forEach { Text(it, color = Muted, fontSize = 12.sp) }
                Text("History only; check stored payloads for current files.", color = Muted, fontSize = 11.sp)
            }
            items(ui.payloads, key = { it.launchIdentity ?: it.filename }) { payload ->
                val selected = payload.launchIdentity == ui.selectedIdentity
                Column(
                    Modifier.fillMaxWidth().background(CardRaised, RoundedCornerShape(16.dp)).border(1.dp, if (selected) Cyan else Line, RoundedCornerShape(16.dp)).clickable { payload.launchIdentity?.let(model::selectPayload) }.padding(12.dp),
                ) {
                    Text(payload.label, color = Color.White, fontWeight = FontWeight.Bold)
                    Text(payload.filename, color = Muted, fontSize = 12.sp)
                    if (selected) Text("Selected", color = Cyan, fontSize = 12.sp)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ModsPage(model: AppModel, ui: dev.leonidaremote.AppUi) {
    var category by remember { mutableStateOf<ModCategory?>(null) }
    var libraries by remember { mutableStateOf<DisplayLibraries?>(null) }
    var studio by remember { mutableStateOf(StudioPage.NONE) }
    var savedSettings by remember { mutableStateOf(false) }
    if (savedSettings) {
        SavedSettingsPage(model, ui.host, ui.hostConfirmed) { savedSettings = false }
        return
    }
    if (studio != StudioPage.NONE) {
        when (studio) {
            StudioPage.CHARACTER -> CharacterStudioPage { studio = StudioPage.NONE }
            StudioPage.ANIMATION -> AnimationStudioPage(libraries, { libraries = it }) { studio = StudioPage.NONE }
            StudioPage.WEAPONS -> WeaponsStudioPage(libraries, { libraries = it }) { studio = StudioPage.NONE }
            StudioPage.MENU -> MenuStudioPage(model, ui, { studio = StudioPage.WEAPONS }) { studio = StudioPage.NONE }
            StudioPage.NONE -> Unit
        }
        return
    }
    val favoritesOnly = ui.query == "fav:"
    fun matches(mod: ModDefinition): Boolean {
        val terms = ui.query.trim().split(Regex("""\s+""")).filter { it.isNotBlank() }
        return (category == null || mod.category == category) &&
            if (favoritesOnly) mod.id in ui.favorites else terms.all { term ->
                mod.title.contains(term, true) || mod.id.contains(term, true) || mod.category.name.contains(term, true)
            }
    }
    val featured = QuickActions.mapNotNull { action -> Catalog.find(action.id)?.let { action to it } }
        .filter { matches(it.second) }
        .sortedByDescending { it.second.id in ui.favorites }
    val more = model.mods().filter { it.id !in QuickIds && matches(it) }.sortedByDescending { it.id in ui.favorites }
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item {
            Column(Modifier.padding(horizontal = 14.dp)) {
                ConnectionCard(ui) { connect(model, ui) }
            }
        }
        item {
            Column(Modifier.padding(horizontal = 14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NeonButton("Character Studio", { studio = StudioPage.CHARACTER }, Modifier.weight(1f))
                    NeonButton("Animation Studio", { studio = StudioPage.ANIMATION }, Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NeonButton("Weapons Studio", { studio = StudioPage.WEAPONS }, Modifier.weight(1f))
                    NeonButton("All menus", { studio = StudioPage.MENU }, Modifier.weight(1f))
                }
                NeonButton("Saved mod settings", { savedSettings = true }, Modifier.fillMaxWidth())
            }
        }
        item {
            Row(Modifier.padding(start = 16.dp, end = 16.dp, top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.Person, contentDescription = null, tint = Cyan, modifier = Modifier.size(28.dp))
                Text("Mods", color = Color.White, fontWeight = FontWeight.Black, fontSize = 26.sp, modifier = Modifier.padding(start = 8.dp))
                Box(
                    Modifier.padding(start = 10.dp, top = 8.dp).weight(1f).height(3.dp).background(
                        Brush.horizontalGradient(listOf(Purple, Color.Transparent)),
                    ),
                )
            }
        }
        item {
            Column(Modifier.padding(horizontal = 14.dp)) {
                OutlinedTextField(ui.query, model::setQuery, label = { Text("Search all mods") }, modifier = Modifier.fillMaxWidth(), singleLine = true, colors = fieldColors())
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(favoritesOnly, { model.setQuery(if (favoritesOnly) "" else "fav:") }, { Text("Favorites (${ui.favorites.size})") }, colors = chipColors())
                    if (ui.query.isNotBlank()) GhostButton("Clear", { model.setQuery(""); category = null })
                }
                if (featured.isEmpty() && more.isEmpty()) Text("No matching mods.", color = Muted)
            }
            Text("Quick Actions", color = Color(0xFFC4BED6), fontSize = 16.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(start = 16.dp, top = 2.dp))
            Text(ui.modBanner, color = Muted, fontSize = 12.sp, modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 2.dp))
        }
        items(featured, key = { it.second.id }) { (action, mod) ->
            QuickRow(action, mod, ui.modState[mod.id] == true, mod.id in ui.favorites, mod.onWire && ui.hostConfirmed && ui.bridgeToken.isNotBlank(), { model.activateMod(mod) }, { model.toggleFavorite(mod.id) })
        }
        item {
            Column(Modifier.padding(horizontal = 14.dp)) {
                Text("More controls", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp, modifier = Modifier.padding(top = 6.dp))
                Text("Browse available features. Remote controls are still being verified.", color = Muted, fontSize = 12.sp)
                Row(Modifier.horizontalScroll(rememberScrollState()).padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(category == null, { category = null }, { Text("All") }, colors = chipColors())
                    ModCategory.entries.forEach { entry ->
                        FilterChip(category == entry, { category = entry }, { Text(entry.name.lowercase().replaceFirstChar { it.uppercase() }) }, colors = chipColors())
                    }
                }
                if (ui.bridgeToken.isNotBlank()) NeonButton("Refresh mod status", model::refreshBridge, modifier = Modifier.padding(top = 8.dp))
            }
        }
        items(
            more,
            key = { it.id },
        ) { mod ->
            MoreRow(mod, ui.modState[mod.id] == true, mod.id in ui.favorites, mod.onWire && ui.hostConfirmed && ui.bridgeToken.isNotBlank(), { model.activateMod(mod) }, { model.toggleFavorite(mod.id) })
        }
    }
}

@Composable
private fun QuickRow(
    action: QuickAction,
    mod: ModDefinition,
    on: Boolean,
    favorite: Boolean,
    available: Boolean,
    onActivate: () -> Unit,
    onFavorite: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 14.dp).background(CardRaised, RoundedCornerShape(18.dp)).border(1.dp, Color(0xFF322C4E), RoundedCornerShape(18.dp)).padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconWell(action.icon)
        Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
            Text(action.title, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(action.subtitle, color = Color(0xFF9A93B0), fontSize = 12.sp, maxLines = 2)
        }
        IconButton(onClick = onFavorite, modifier = Modifier.size(48.dp)) {
            Icon(if (favorite) Icons.Filled.Star else Icons.Outlined.StarBorder, contentDescription = if (favorite) "Remove favorite" else "Add favorite", tint = if (favorite) Purple else Muted)
        }
        if (!available) {
            Text("Unavailable", color = Muted, fontSize = 11.sp)
        } else if (mod.kind == ModKind.TOGGLE) {
            Switch(checked = on, onCheckedChange = { onActivate() }, colors = cyanSwitchColors())
        } else {
            TeleportButton(onActivate)
        }
    }
}

@Composable
private fun MoreRow(mod: ModDefinition, on: Boolean, favorite: Boolean, available: Boolean, onActivate: () -> Unit, onFavorite: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 14.dp).background(CardRaised, RoundedCornerShape(18.dp)).border(1.dp, Line, RoundedCornerShape(18.dp)).padding(horizontal = 10.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconWell(iconFor(mod.category))
        Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
            Text(mod.title, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
            Text(mod.detail, color = Muted, fontSize = 12.sp)
            if (!available) Text("Remote control not ready", color = Muted, fontSize = 11.sp)
        }
        IconButton(onClick = onFavorite, modifier = Modifier.size(48.dp)) {
            Icon(if (favorite) Icons.Filled.Star else Icons.Outlined.StarBorder, contentDescription = if (favorite) "Unpin favorite" else "Pin favorite", tint = if (favorite) Purple else Muted, modifier = Modifier.size(18.dp))
        }
        if (!available) {
            Text("Unavailable", color = Muted, fontSize = 11.sp)
        } else if (mod.kind == ModKind.TOGGLE) {
            Switch(checked = on, onCheckedChange = { onActivate() }, colors = cyanSwitchColors())
        } else {
            NeonButton("Run", onActivate)
        }
    }
}

@Composable
private fun IconWell(icon: ImageVector) {
    Box(
        Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)).background(Brush.linearGradient(listOf(Color(0xFF5A348C), Color(0xFF2A1848)))),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = Color(0xFFE4D4FF), modifier = Modifier.size(22.dp))
    }
}

@Composable
private fun TeleportButton(onClick: () -> Unit) {
    val shape = RoundedCornerShape(50)
    Row(
        Modifier.clip(shape).background(Brush.horizontalGradient(listOf(Color(0xFFB14CFF), PurpleDeep))).clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
        Text("Teleport", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp, modifier = Modifier.padding(start = 6.dp))
    }
}

private fun iconFor(category: ModCategory): ImageVector = when (category) {
    ModCategory.PLAYER -> Icons.Outlined.Shield
    ModCategory.VEHICLES -> Icons.Outlined.DirectionsCar
    ModCategory.WEAPONS -> Icons.Outlined.Star
    ModCategory.TELEPORTATION -> Icons.Outlined.LocationOn
    ModCategory.WORLD -> Icons.Outlined.GridView
}

@Composable
private fun UpdatePage(model: AppModel, ui: dev.leonidaremote.AppUi) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        PageHeading(Icons.Outlined.Download, "Updates")
        val links = androidx.compose.ui.platform.LocalUriHandler.current
        Section("App updates") {
            Text(ui.appUpdate.message, color = Muted)
            NeonButton(if (ui.appUpdate.checking) "Checking…" else "Check app version", model::checkAppRelease, enabled = !ui.appUpdate.checking)
            GhostButton(if (ui.appUpdate.updateAvailable) "View update on GitHub" else "View releases", { links.openUri(dev.leonidaremote.AppReleaseChecker.releasesUrl) })
        }
        Text("Payload updates", color = Purple, fontWeight = FontWeight.Bold)
        CheckRow("Menu is in use", ui.menuInUse, model::setMenuInUse)
        NeonButton("Check payload updates", model::refreshUpdates)
        if (ui.offers.isEmpty()) Text("No update information yet. Checking does not install anything.", color = Muted)
        ui.offers.forEach { offer ->
            Section(offer.kind.name) {
                Text(offer.detail, color = Color.White)
                Text("${offer.available.filename} · SHA-256 ${offer.available.sha256}", color = Muted, fontSize = 11.sp)
                Text(offer.available.sourcePage, color = Cyan, fontSize = 11.sp)
                Text(offer.available.license, color = Muted, fontSize = 11.sp)
                if (offer.kind == dev.leonidaremote.loader.UpdateKind.PINNED_UPDATE || offer.kind == dev.leonidaremote.loader.UpdateKind.ROLLBACK) {
                    NeonButton(
                        if (offer.kind.name == "ROLLBACK") "Keep both and store older pin" else "Download and store pin",
                        { model.applyOffer(offer) },
                        enabled = !ui.busy && !ui.menuInUse && !ui.storyReady,
                    )
                }
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun SettingsPage(model: AppModel, ui: dev.leonidaremote.AppUi) {
    var managerPort by remember(ui.managerPort) { mutableStateOf(ui.managerPort.toString()) }
    var loaderPort by remember(ui.loaderPort) { mutableStateOf(ui.loaderPort.toString()) }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        PageHeading(Icons.Outlined.Settings, "Settings")
        GhostButton("Back to setup", { model.setTab(Tab.SETUP) })
        val context = androidx.compose.ui.platform.LocalContext.current
        GhostButton("Share diagnostic summary", {
            val send = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(android.content.Intent.EXTRA_TEXT, model.diagnosticReport())
            }
            context.startActivity(android.content.Intent.createChooser(send, "Share diagnostic summary"))
        })
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Haptics", color = Color.White, modifier = Modifier.weight(1f))
            Switch(ui.haptics, model::setHaptics, colors = cyanSwitchColors())
        }
        var advanced by remember { mutableStateOf(false) }
        GhostButton(if (advanced) "Hide advanced settings" else "Advanced settings", { advanced = !advanced })
        if (advanced) {
        OutlinedTextField(ui.bridgeToken, model::setToken, label = { Text("Bridge pairing token") }, modifier = Modifier.fillMaxWidth(), colors = fieldColors())
        OutlinedTextField(managerPort, { managerPort = it }, label = { Text("Payload Manager port") }, modifier = Modifier.fillMaxWidth(), singleLine = true, colors = fieldColors())
        OutlinedTextField(loaderPort, { loaderPort = it }, label = { Text("ELF loader port") }, modifier = Modifier.fillMaxWidth(), singleLine = true, colors = fieldColors())
        NeonButton("Save ports", {
            model.setManagerPort(managerPort)
            model.setLoaderPort(loaderPort)
        })
        Text("Bridge port stays 8765. Cleartext HTTP is for a trusted isolated LAN. Do not port-forward these services. Payload Manager's browser header is not a password. The pairing token is stored with encrypted preferences when the device keystore allows it.", color = Muted, fontSize = 12.sp)
        }
        Text("Leonida starts automatically when your PS5 and compatible game are ready.", color = Muted, fontSize = 12.sp)
        Text("Favorites: ${ui.favorites.size}", color = Muted, fontSize = 12.sp)
        Spacer(Modifier.height(8.dp))
    }
}

private fun startupLabel(ui: dev.leonidaremote.AppUi): String {
    if (!ui.hostConfirmed) return "Connect to your PS5 to get started."
    return when (ui.startupAction) {
        StartupAction.OFFLINE -> "PS5 connection unavailable."
        StartupAction.WAIT_DEBUGGER -> "Waiting for ps5debug. Retrying automatically."
        StartupAction.WAIT_MANAGER -> "Waiting for Payload Manager."
        StartupAction.WAIT_GAME -> "Open GTA VI and enter story mode."
        StartupAction.WRONG_GAME -> "This game version is not supported."
        StartupAction.ASK_STORY -> "Confirm story mode to continue."
        StartupAction.NEED_ELF -> if (ui.startupDetail.startsWith("More than one")) "Select a Leonida file in Payloads." else "Import or install Leonida first."
        StartupAction.LAUNCH -> if (ui.busy) "Starting Leonida…" else ui.startupDetail
        StartupAction.WAIT_MENU -> if (ui.startupDetail.startsWith("Menu check failed") || ui.startupDetail.startsWith("The menu check did not finish")) "Checking Leonida. Retrying automatically." else ui.startupDetail
        StartupAction.READY -> "Leonida identified. Game hooks verified."
        null -> if (ui.startupDetail.startsWith("Startup check failed")) "Connection check failed. Retrying automatically." else "Checking your PS5…"
    }
}

private fun componentLabel(id: dev.leonidaremote.loader.ComponentId): String = when (id) {
    dev.leonidaremote.loader.ComponentId.ELF_LOADER -> "ELF loader"
    dev.leonidaremote.loader.ComponentId.PAYLOAD_MANAGER -> "Payload Manager"
    dev.leonidaremote.loader.ComponentId.PS5DEBUG_NG -> "ps5debug"
    dev.leonidaremote.loader.ComponentId.LEONIDA_LOADER -> "Leonida"
    dev.leonidaremote.loader.ComponentId.OPTIONAL_BRIDGE -> "Optional bridge"
}
private fun presenceLabel(presence: Presence): String = when (presence) {
    Presence.MISSING -> "Not detected"
    Presence.INSTALLED -> "Stored"
    Presence.REACHABLE -> "Reachable"
    Presence.SEEN -> "Detected"
    Presence.INCOMPATIBLE -> "Incompatible"
    Presence.UNKNOWN -> "Not confirmed"
    Presence.NOT_REQUIRED -> "Not needed"
}
private fun planLabel(action: dev.leonidaremote.loader.PlanAction): String = when (action) {
    dev.leonidaremote.loader.PlanAction.KEEP -> "Keep"
    dev.leonidaremote.loader.PlanAction.IMPORT -> "Upload"
    dev.leonidaremote.loader.PlanAction.DOWNLOAD_AND_UPLOAD -> "Download and store"
    dev.leonidaremote.loader.PlanAction.BLOCKED -> "Needs attention"
}

private fun connect(model: AppModel, ui: dev.leonidaremote.AppUi) {
    if (ui.simulator || ui.host.isBlank() || !ui.hostConfirmed) {
        model.setTab(Tab.SETUP)
    } else {
        model.confirmAndProbe()
    }
}

@Composable
internal fun CheckRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Checkbox(
            checked,
            onChange,
            colors = CheckboxDefaults.colors(checkedColor = PurpleDeep, uncheckedColor = Muted, checkmarkColor = Color.White),
        )
        Text(label, color = Color.White, fontSize = 13.sp)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun chipColors() = FilterChipDefaults.filterChipColors(
    containerColor = Card,
    labelColor = Muted,
    selectedContainerColor = PurpleDeep,
    selectedLabelColor = Color.White,
)
