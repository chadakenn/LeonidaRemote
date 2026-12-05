package dev.leonidaremote.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.leonidaremote.AppModel
import dev.leonidaremote.AppUi
import dev.leonidaremote.research.B1Setting
import dev.leonidaremote.research.B1DirectAction
import dev.leonidaremote.research.B1DirectValue
import dev.leonidaremote.V04bCatalog
import dev.leonidaremote.V04bGroup
import dev.leonidaremote.staticActionRoute
import dev.leonidaremote.research.B1MenuStep
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun V04bCatalogPage(localElf: java.io.File? = null, model: AppModel? = null, ui: AppUi? = null, onOpenStudio: ((StudioPage) -> Unit)? = null, onBack: () -> Unit) {
    val focus = LocalFavoriteFocus.current?.takeIf { it.group == FavoriteGroup.MENU }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var groups by remember { mutableStateOf<List<V04bGroup>>(emptyList()) }
    var query by remember { mutableStateOf("") }
    var selectedSetting by remember { mutableStateOf<B1Setting?>(null) }
    var valueTarget by remember { mutableStateOf<B1DirectValue?>(null) }
    var directAction by remember { mutableStateOf<B1DirectAction?>(null) }
    var trail by remember { mutableStateOf(listOf(0 to "Main menu")) }
    var message by remember { mutableStateOf("Select your original v0.4b1 ELF. Nothing is sent to the PS5.") }
    val selectedValue=valueTarget
    if(selectedValue!=null && ui!=null) {
        DirectValuePage(ui,selectedValue) { valueTarget=null }
        return
    }
    val pendingAction = directAction
    if (pendingAction != null && ui != null) {
        DirectCommandPage(ui, action = pendingAction) { directAction = null }
        return
    }
    val focused = selectedSetting
    if (focused != null && model != null && ui != null) {
        LiveSettingsPage(model, ui, initialCategory = focused.category, initialSetting = focused) { selectedSetting = null }
        return
    }
    val goBack: () -> Unit = { if (query.isNotBlank()) query = "" else if (trail.size > 1) trail = trail.dropLast(1) else onBack() }
    BackHandler(onBack = goBack)
    androidx.compose.runtime.LaunchedEffect(localElf) {
        if (localElf != null && groups.isEmpty() && !busy) {
            busy = true
            try {
                val result = withContext(Dispatchers.IO) { localElf.inputStream().use { V04bCatalog.read(it) } }
                groups = result.second
                message = "${result.first} · ${groups.count { it.rows.isNotEmpty() }} static pages · ${groups.sumOf { it.rows.size }} rows"
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { message = "Saved ELF could not be read. Select the original ELF." }
            finally { busy = false }
        }
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null && !busy) {
            busy = true
            groups = emptyList()
            message = "Reading static menu labels…"
            scope.launch {
                try {
                    val result = withContext(Dispatchers.IO) {
                        val stream = context.contentResolver.openInputStream(uri)
                            ?: throw IllegalArgumentException("Cannot open the selected file")
                        V04bCatalog.read(stream)
                    }
                    groups = result.second
                    message = "${result.first} · ${groups.count { it.rows.isNotEmpty() }} static pages · ${groups.sumOf { it.rows.size }} rows"
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    message = e.message ?: "Unable to read Leonida ELF"
                } finally {
                    busy = false
                }
            }
        }
    }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            PageHeading(Icons.Outlined.GridView, "Leonida v0.4b1 catalog")
            GhostButton(if (focus != null) "Back to favorites" else if (trail.size > 1 || query.isNotBlank()) "Back" else "Back to mods", goBack)
            if (groups.isEmpty()) NeonButton(if (busy) "Reading…" else "Import v0.4b1 ELF", { picker.launch(arrayOf("*/*")) }, enabled = !busy)
            Text(message, color = Cyan, fontSize = 13.sp)
            Text("Mapped settings and direct actions operate without virtual controller input. Other rows are reference-only until their direct adapters are verified.", color = Muted, fontSize = 12.sp)

            Text(trail.joinToString(" / ") { it.second }, color = Cyan)
            OutlinedTextField(query, { query = it.take(256) }, label = { Text("Search all menu labels") }, modifier = Modifier.fillMaxWidth(), singleLine = true, colors = fieldColors())
        }
        val page = groups.firstOrNull { it.id == trail.last().first }
        val visible = if (focus != null) groups.flatMap { g -> g.rows.mapIndexedNotNull { index, row -> if (focus.id == "${g.id}:$index") Triple(g.id, index, row) else null } }
            else if (query.isBlank()) page?.rows.orEmpty().mapIndexed { index, row -> Triple(page!!.id, index, row) }
            else groups.flatMap { g -> g.rows.mapIndexedNotNull { index, row ->
                if (row.label.contains(query.trim(), true)) Triple(g.id, index, row) else null
            } }
        items(visible, key = { "${it.first}-${it.second}" }) { (id, index, row) ->
            if (row.kind == 1 && row.target != null) {
                GhostButton(row.label + "  ›", {
                    val destination = when(row.target) {
                        17,18 -> if(id==66) StudioPage.GUARD_MODELS else StudioPage.CHARACTER
                        38,39 -> StudioPage.VEHICLES
                        47,48 -> StudioPage.WEAPONS
                        20,22,23,24,25,26,27 -> StudioPage.OUTFITS
                        12,14 -> StudioPage.LOCATIONS
                        35 -> StudioPage.EFFECTS
                        65,72,73 -> StudioPage.OBJECTS
                        74,75 -> StudioPage.SPAWN_PEDS
                        76,77 -> StudioPage.ENTITIES
                        70,71 -> StudioPage.ANIMATION
                        else -> null
                    }
                    if(destination!=null && onOpenStudio!=null) onOpenStudio(destination)
                    else trail = if (query.isNotBlank()) listOf(0 to "Main menu", requireNotNull(row.target) to row.label)
                        else trail + (requireNotNull(row.target) to row.label)
                    query = ""
                })
            } else {
                val mapped = if (model != null && ui != null) {
                    if(row.descriptorRva==0x6b4b0 && row.header==2L && row.labelRva==0x7619f) B1Setting.BLACKHOLE
                    else B1Setting.values().singleOrNull { it.matchesDescriptor(row.descriptorRva, row.kind) }
                } else null
                val direct = B1DirectAction.forDescriptor(row.descriptorRva, row.header, row.labelRva)
                val directValue = B1DirectValue.forDescriptor(when {
                    row.descriptorRva==0x6b4f0 && row.header==3L && row.labelRva==0x776f0 -> 0x67820
                    row.descriptorRva==0x6b5f0 && row.header==4L && row.labelRva==0x7aff1 -> 0x68260
                    else -> row.descriptorRva
                },row.header,row.labelRva)
                // These original keyboard entries have a searchable native-library alternative.
                // This is not unrestricted text-to-hash execution; only verified library entries work.
                val searchStudio = when {
                    row.descriptorRva==0x64370 && row.header==0x100350000L && row.labelRva==0x75d08 -> StudioPage.CHARACTER
                    row.descriptorRva==0x672e0 && row.header==0x200350000L && row.labelRva==0x74c6a -> StudioPage.WEAPONS
                    row.descriptorRva==0x69be0 && row.header==0x300350000L && row.labelRva==0x77142 -> StudioPage.ANIMATION
                    row.descriptorRva==0x6a4f0 && row.header==0xc00320000L && row.labelRva==0x75d08 -> StudioPage.GUARD_MODELS
                    row.descriptorRva==0x6a830 && row.header==0x600350000L && row.labelRva==0x73ccb -> StudioPage.GUARD_WEAPONS
                    row.descriptorRva==0x6d790 && row.header==0x2000370000L && row.labelRva==0x7c3ee -> StudioPage.OBJECTS
                    row.descriptorRva==0x6d850 && row.header==0x2100370000L && row.labelRva==0x777a9 -> StudioPage.SPAWN_PEDS
                    else -> null
                }
                val route = remember(groups, id, index) { if (row.kind in listOf(0,2,3,4)) staticActionRoute(groups, id, index) else null }
                Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(row.label, color = if (row.kind == 6) Cyan else Color.White,
                            fontWeight = if (row.kind == 6) FontWeight.Bold else FontWeight.Normal, modifier = Modifier.weight(1f))
                        if (row.descriptorRva==0x67b60 && row.header==2L && ui!=null && model!=null) FavoriteStar(FavoriteGroup.LIVE, "god", "God Mode")
                        else if (mapped != null) FavoriteStar(FavoriteGroup.LIVE, mapped.name, mapped.label)
                        else if (direct != null || directValue != null || searchStudio != null) FavoriteStar(FavoriteGroup.MENU, "$id:$index", row.label)
                    }
                    if (row.kind != 6) Text(when (row.kind) {
                        0 -> "Action · original menu"
                        2 -> "Toggle"
                        3 -> "Slider"
                        4 -> "Choice"
                        else -> "Information"
                    }, color = Muted, fontSize = 12.sp)
                    if (row.descriptorRva==0x67b60 && row.header==2L && ui!=null && model!=null) GhostButton("Open God Mode",onBack)
                    else if (mapped != null) GhostButton("Open live control", { selectedSetting = mapped })
                    else if (direct != null && ui != null) GhostButton("Execute directly", { directAction = direct })
                    else if (directValue != null && ui != null) GhostButton("Open direct setting", { valueTarget=directValue })
                    else if (searchStudio != null && onOpenStudio != null) {
                        GhostButton("Search original library", { onOpenStudio(searchStudio) })
                        Text("Select a verified library entry. Arbitrary typed names are not supported.", color=Muted, fontSize=11.sp)
                    }
                    else if (route != null && ui != null) Text("Direct adapter not mapped yet", color = Muted, fontSize = 11.sp)
                    else if (row.kind in 0..4) Text("Direct execution not mapped yet", color = Muted, fontSize = 11.sp)
                }
            }
        }
        if (query.isBlank() && page?.generatedCount != null) item {
            Text(if (requireNotNull(page.generatedCount) > 0) "Original runtime list: ${page.generatedCount} declared entries."
                else "This page is generated or empty in the static table.", color = Muted)
        }
        if (query.isNotBlank() && visible.isEmpty()) item { Text("No matching labels.", color = Muted) }
    }
}
