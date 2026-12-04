package dev.leonidaremote.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.leonidaremote.AppModel
import dev.leonidaremote.AppUi
import dev.leonidaremote.bridge.Catalog
import dev.leonidaremote.bridge.ModKind
import dev.leonidaremote.research.MenuDestination
import dev.leonidaremote.research.MenuPage
import dev.leonidaremote.research.MenuParity
import dev.leonidaremote.research.MenuRow
import dev.leonidaremote.research.parseMenuInventory

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MenuStudioPage(model: AppModel, ui: AppUi, onOpenWeapons: () -> Unit, onBack: () -> Unit) {
    var v04b by remember { mutableStateOf(false) }
    if (v04b) {
        V04bCatalogPage { v04b = false }
        return
    }
    val context = LocalContext.current
    val inventory = remember {
        parseMenuInventory(context.assets.open("profiles/static-menu-inventory.json").bufferedReader().use { it.readText() })
    }
    val summary = remember(inventory) { MenuParity.audit(inventory) }
    var stack by remember { mutableStateOf(listOf("kMain")) }
    var query by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("Browse the original Leonida menus.") }
    val table = stack.last()
    val page = inventory.page(table)
    val visible = page.rows.filter { query.isBlank() || it.label.contains(query, ignoreCase = true) }
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 14.dp, end = 14.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item {
            PageHeading(Icons.Outlined.GridView, pageTitle(table))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (stack.size > 1) GhostButton("Back", { stack = stack.dropLast(1) })
                GhostButton("Back to mods", onBack)
            }
            Text(
                "${summary.pages} menus • ${summary.rows} entries",
                color = Muted,
                fontSize = 13.sp,
                modifier = Modifier.padding(top = 8.dp),
            )
            GhostButton("Browse v0.4b catalog", { v04b = true })
            Text("Current catalog: v0.3 beta", color = Muted, fontSize = 12.sp)
            Text(message, color = Warn, fontSize = 12.sp)
            Text(ui.modBanner, color = Cyan, fontSize = 12.sp)
            OutlinedTextField(
                query,
                { query = it },
                label = { Text("Search this menu") },
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                singleLine = true,
                colors = fieldColors(),
            )
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                inventory.pages.forEach { entry ->
                    FilterChip(
                        table == entry.table,
                        {
                            stack = listOf(entry.table)
                            query = ""
                        },
                        { Text(pageTitle(entry.table), fontSize = 11.sp) },
                        colors = chipColors(),
                    )
                }
            }
        }
        items(visible, key = { "${table}-${it.ordinal}" }) { row ->
            MenuRowCard(page, row, ui, model, onOpenWeapons) { next, note ->
                if (next != null) stack = stack + next
                if (note != null) message = note
            }
        }
    }
}

@Composable
private fun MenuRowCard(
    page: MenuPage,
    row: MenuRow,
    ui: AppUi,
    model: AppModel,
    onOpenWeapons: () -> Unit,
    onNavigate: (String?, String?) -> Unit,
) {
    if (row.kind == "heading") {
        Text(row.label, color = Purple, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 4.dp))
        return
    }
    if (row.kind == "other") {
        Text(row.label, color = Muted, fontSize = 13.sp)
        return
    }
    val bridgeId = MenuParity.bridgeId(page.table, row)
    val mod = bridgeId?.let { Catalog.find(it) }
    val available = mod?.onWire == true && ui.hostConfirmed && ui.bridgeToken.isNotBlank()
    Row(
        Modifier.fillMaxWidth().background(Card, RoundedCornerShape(14.dp)).border(1.dp, Line, RoundedCornerShape(14.dp)).padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(row.label, color = Color.White, fontWeight = FontWeight.SemiBold)
            Text(rowCaption(page.table, row, available), color = Muted, fontSize = 12.sp)
        }
        when {
            available && mod != null && mod.kind == ModKind.TOGGLE -> Switch(
                checked = ui.modState[mod.id] == true,
                onCheckedChange = { model.activateMod(mod) },
                colors = cyanSwitchColors(),
            )
            available && mod != null -> NeonButton("Run", { model.activateMod(mod) })
            row.kind == "toggle" || row.kind == "action" -> Text("Unavailable", color = Muted, fontSize = 11.sp)
            row.kind == "slider" -> Box(
                Modifier.padding(start = 8.dp).width(72.dp).height(6.dp).background(Color(0xFF2A2444), RoundedCornerShape(4.dp)),
            )
            row.kind == "submenu" -> GhostButton("Open", {
                when (val destination = MenuParity.destination(page.table, row)) {
                    is MenuDestination.Page -> onNavigate(destination.table, null)
                    MenuDestination.Weapons -> onOpenWeapons()
                    null -> onNavigate(null, "This list is available on the PS5 menu only.")
                }
            })
        }
    }
}

private fun rowCaption(table: String, row: MenuRow, bridged: Boolean): String {
    val caution = when (row.label) {
        "60 FPS mode", "Custom FOV (experimental)" -> " Experimental. Left off."
        else -> ""
    }
    val kind = when (row.kind) {
        "toggle" -> if (bridged) "Switch • waits for confirmation" else "Switch • remote control not ready"
        "action" -> if (bridged) "Action • waits for confirmation" else "Action • remote control not ready"
        "slider" -> "Adjustment range not verified"
        "selector" -> "Choices not yet verified"
        "submenu" -> if (MenuParity.destination(table, row) == null) {
            "PS5 menu only"
        } else {
            "Open menu"
        }
        else -> "Unavailable"
    }
    return kind + caution
}

private fun pageTitle(table: String) = when (table) {
    "kMain" -> "Main menu"
    "kSelf" -> "Self"
    "kStats" -> "Stats"
    "kWantedPage" -> "Wanted"
    "kTeleport" -> "Teleport"
    "kPlayer" -> "Player model"
    "kAnim" -> "Animations"
    "kPdBodyguard" -> "Bodyguards"
    "kVehicle" -> "Vehicle"
    "kWeapon" -> "Weapons"
    "kWorld" -> "World"
    "kFun" -> "Fun"
    "kMisc" -> "Misc"
    "kDebug" -> "Debug"
    "kPreview" -> "Preview"
    "kNotify" -> "Notifications"
    "kEsp" -> "ESP"
    "kTextures" -> "Textures"
    "kNested" -> "Nested"
    "kSpawner" -> "Spawner"
    "kWeatherPage" -> "Weather"
    "kTime" -> "Time"
    "kWater" -> "Water"
    "kPostFx" -> "Post effects"
    "kVehPaint" -> "Paint"
    "kOfp" -> "Outfit presets"
    "kLayout" -> "Menu layout"
    "kHotkeys" -> "Hotkeys"
    else -> table
}
