package dev.leonidaremote.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.leonidaremote.AppModel
import dev.leonidaremote.AppUi
import dev.leonidaremote.Tab
import dev.leonidaremote.compatibility.UniversalCatalog
import dev.leonidaremote.compatibility.UniversalCatalogEntry
import dev.leonidaremote.research.LeonidaBuild
import dev.leonidaremote.research.V06ModCommands
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

private enum class GameplayCatalog(val title: String, val resource: String, val group: FavoriteGroup?, val category: String? = null) {
    GARMENTS("Garments", "data", FavoriteGroup.WARDROBE, "Garments"),
    OUTFITS("Ready outfits", "data", FavoriteGroup.WARDROBE, "Outfits"),
    VEHICLES("Vehicles", "vehicles", FavoriteGroup.VEHICLE),
    PARTS("Vehicle customization", "data", FavoriteGroup.VEHICLE_PART, "Vehicle parts"),
    ANIMATIONS("Animations", "animations", FavoriteGroup.ANIMATION),
    OBJECTS("Objects", "objects", FavoriteGroup.OBJECT),
    CHARACTERS("Characters", "data", FavoriteGroup.CHARACTER, "Characters"),
    EFFECTS("Effects", "data", FavoriteGroup.EFFECT, "Effects"),
    PLACES("Places", "data", FavoriteGroup.LOCATION, "Places"),
    SECRETS("Secrets", "data", FavoriteGroup.LOCATION, "Secrets"),
    VARIANTS("Wardrobe variants", "data", FavoriteGroup.WARDROBE_VARIANT, "Wardrobe variants"),
}

/** Gameplay-first browsing. Each selection belongs to the automatically verified original. */
@Composable
internal fun UniversalGameplayPage(model: AppModel, ui: AppUi, favorites: ModFavoriteStore) {
    val release = ui.originalRelease ?: return
    val settingsCategories = remember(release) {
        val registry = dev.leonidaremote.compatibility.CapabilityRegistry(release.profile)
        val settings = when (release.profile.commandAdapter) {
            "v05-basic" -> dev.leonidaremote.research.V05Setting.entries.map { it.feature to it.category }
            "v06-settings" -> dev.leonidaremote.research.V06Setting.entries.map { it.feature to it.category }
            else -> emptyList()
        }
        settings.filter { registry.feature(it.first).status in setOf("verified", "experimental") }.toMap()
    }
    var catalog by remember(release.profile.loaderSha256) { mutableStateOf<GameplayCatalog?>(null) }
    var focus by remember(release.profile.loaderSha256) { mutableStateOf<ModFavorite?>(null) }
    var showFavorites by remember { mutableStateOf(false) }
    var settingsCategory by remember { mutableStateOf<String?>(null) }
    var ipls by remember { mutableStateOf(false) }
    var savedSettings by remember { mutableStateOf(false) }
    var player by remember { mutableStateOf(false) }
    var feature by remember { mutableStateOf<String?>(null) }
    var menuFeatures by remember(release) { mutableStateOf<Map<Int,String>>(emptyMap()) }
    LaunchedEffect(release) {
        menuFeatures = withContext(Dispatchers.IO) {
            runCatching {
                val menus=dev.leonidaremote.compatibility.V05OriginalMenu.read(release)
                listOf("weapons","paired","patches").flatMap { name ->
                    dev.leonidaremote.compatibility.V05OriginalMenu.featurePages(menus,name).map { it.id to name }
                }.toMap()
            }.getOrDefault(emptyMap())
        }
    }
    val importOriginal = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) model.importStudioResources(uri)
    }
    val selected = catalog
    if (settingsCategory != null) { V05SettingsPage(ui, requireNotNull(settingsCategory)) { settingsCategory = null }; return }
    if (ipls) { V06StudiosPage(release, focus) { ipls = false; focus = null }; return }
    if (savedSettings) { SavedSettingsPage(model, ui.host, ui.hostConfirmed) { savedSettings = false }; return }
    if (player) { LeonidaPlayerPage(ui) { player = false }; return }
    if (feature != null) {
        V05FeaturePage(release, requireNotNull(feature), focus) { feature = null;focus = null }
        return
    }
    if (selected != null) {
        UniversalGameplayCatalog(ui, release, selected, focus, favorites) { catalog = null; focus = null }
        return
    }
    if (showFavorites) {
        FavoritesPage(favorites, { favorite ->
            if (favorite.group == FavoriteGroup.IPL) { focus = favorite; ipls = true }
            if (favorite.group == FavoriteGroup.LIVE) {
                settingsCategories[favorite.id]?.let { settingsCategory = it }
            }
            if(favorite.group==FavoriteGroup.MENU) {
                menuFeatures[favorite.id.substringBefore(':').toIntOrNull()]?.let { name -> focus=favorite;feature=name }
            }
            val destination = when (favorite.group) {
                FavoriteGroup.WARDROBE -> if (favorite.id.startsWith("GARMENT:")) GameplayCatalog.GARMENTS else GameplayCatalog.OUTFITS
                FavoriteGroup.VEHICLE_PART -> GameplayCatalog.PARTS
                FavoriteGroup.VEHICLE -> GameplayCatalog.VEHICLES
                FavoriteGroup.WARDROBE_VARIANT -> GameplayCatalog.VARIANTS
                FavoriteGroup.ANIMATION -> GameplayCatalog.ANIMATIONS
                FavoriteGroup.OBJECT -> GameplayCatalog.OBJECTS
                FavoriteGroup.CHARACTER -> GameplayCatalog.CHARACTERS
                FavoriteGroup.EFFECT -> GameplayCatalog.EFFECTS
                FavoriteGroup.LOCATION -> if (favorite.id.startsWith("table:3:")) GameplayCatalog.SECRETS else GameplayCatalog.PLACES
                else -> null
            }
            if (destination != null) { focus = favorite; catalog = destination }
        }) { showFavorites = false }
        return
    }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            PageHeading(Icons.Outlined.GridView, "Mods")
            ConnectionCard(ui) { model.setTab(Tab.SETUP) }
            Text("Leonida ${release.profile.release}", color = Cyan)
            NeonButton("Community Studio", { model.openCommunity() }, Modifier.fillMaxWidth())
            NeonButton("Saved mod settings", { savedSettings = true }, Modifier.fillMaxWidth())
            if (release.profile.release == "v0.6") NeonButton("IPLs and interiors", { ipls = true }, Modifier.fillMaxWidth())
            NeonButton("Favorites · ${favorites.availableEntries(release.profile.release, LocalFavoriteCatalogs.current).size}", { showFavorites = true }, Modifier.fillMaxWidth())
            settingsCategories.values.distinct().forEach { category ->
                NeonButton("$category settings", { settingsCategory = category }, Modifier.fillMaxWidth())
            }
            NeonButton("Leonida Player", { player = true }, Modifier.fillMaxWidth())
            Text("Your wardrobe, animation and object favorites stay with verified items across compatible releases.", color = Muted)
        }
        items(GameplayCatalog.entries.filter { it != GameplayCatalog.VEHICLES || release.profile.loaderSha256 == LeonidaBuild.V06_LOADER_SHA256 }) { item ->
            NeonButton(item.title, { catalog = item }, Modifier.fillMaxWidth())
        }
        item {
            NeonButton("Weapon customization", { feature = "weapons" }, Modifier.fillMaxWidth())
            NeonButton("Paired animations", { feature = "paired" }, Modifier.fillMaxWidth())
            NeonButton("Supported patches", { feature = "patches" }, Modifier.fillMaxWidth())
            GhostButton("Change original release", { importOriginal.launch(arrayOf("*/*")) }, enabled = !ui.busy && !ui.discovering)
            Text(ui.originalImportMessage, color = Muted)
        }
    }
}

@Composable
private fun UniversalGameplayCatalog(ui: AppUi, release: dev.leonidaremote.compatibility.VerifiedRelease, catalog: GameplayCatalog,
                                     focus: ModFavorite?, favorites: ModFavoriteStore, onBack: () -> Unit) {
    var rows by remember(release.profile.loaderSha256, catalog) { mutableStateOf<List<UniversalCatalogEntry>>(emptyList()) }
    var message by remember { mutableStateOf("Loading…") }
    var query by remember { mutableStateOf("") }
    var onlyFavorites by remember { mutableStateOf(focus != null) }
    var offset by remember { mutableIntStateOf(0) }
    val identities = LocalFavoriteCatalogs.current
    val commands = rememberV06Command(ui)
    var clipOffset by remember(commands.dictionaryId, commands.clips) { mutableIntStateOf(0) }
    val v06 = release.profile.loaderSha256 == LeonidaBuild.V06_LOADER_SHA256
    val supportCache = remember(release, catalog) { ConcurrentHashMap<String, Boolean>() }
    var supportedIds by remember(release, catalog) { mutableStateOf<Set<String>>(emptySet()) }
    LaunchedEffect(release, catalog) {
        try {
            rows = withContext(Dispatchers.IO) { (if (catalog == GameplayCatalog.VEHICLES) V06ModCommands.vehicles(release)
                else UniversalCatalog.read(release, catalog.resource)).filter {
                catalog.category == null || it.category == catalog.category
            } }
            message = if (v06) "${rows.size} items. Remote actions appear beside selections supported by this release."
                else "${rows.size} items. Browse and save favorites here; apply selections from the original PS5 menu."
        } catch (e: kotlinx.coroutines.CancellationException) { throw e }
        catch (e: Exception) { message = e.message ?: "This catalog is unavailable" }
    }
    val visible = remember(rows, query, onlyFavorites, focus, favorites.entries) {
        val saved = favorites.availableEntries(release.profile.release, identities).filter { it.group == catalog.group }.map { it.id }.toHashSet()
        rows.filter { row -> (focus == null || focus.id == row.id) && (!onlyFavorites || row.id in saved) &&
            row.matchesQuery(query) }
    }
    LaunchedEffect(visible.size) { offset = minOf(offset, maxOf(0, ((visible.size - 1) / 50) * 50)) }
    val displayed = remember(visible, offset) { visible.drop(offset).take(50) }
    LaunchedEffect(release, catalog, displayed) {
        supportedIds = emptySet()
        try {
            if (v06) supportedIds = withContext(Dispatchers.IO) {
                displayed.filter { row -> supportCache.computeIfAbsent(row.id) {
                    V06ModCommands.supports(release, catalog.resource, row.id)
                } }.map { it.id }.toSet()
            }
        } catch (e: kotlinx.coroutines.CancellationException) { throw e }
        catch (e: Exception) { commands.message = e.message ?: "Remote availability could not be verified" }
    }
    fun back() { commands.cancel(); onBack() }
    val canSend = commands.offlineConfirmed && !commands.busy && ui.hostConfirmed && !ui.simulator && !ui.busy && !ui.discovering
    BackHandler { back() }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            PageHeading(Icons.Outlined.GridView, catalog.title)
            GhostButton(if (focus == null) "Back to mods" else "Back to favorites", { back() })
            Text(message, color = Muted)
            if (v06) {
                Text("Experimental remote mod actions. Each request validates the running original menu; verify its effect in game.", color = Muted)
                Row {
                    Checkbox(commands.offlineConfirmed, commands.confirmOffline,
                        enabled = !commands.busy && ui.hostConfirmed && !ui.simulator && !ui.busy && !ui.discovering)
                    Text("I am in offline story mode with no ViceOnline session", color = Muted)
                }
                if (!ui.hostConfirmed) Text("Connect to your PS5 in Setup to apply selections.", color = Muted)
                if (commands.message.isNotBlank()) Text(commands.message, color = Muted)
            }
            OutlinedTextField(query, { query = it.take(256); offset = 0 }, label = { Text("Search ${catalog.title.lowercase()}") },
                modifier = Modifier.fillMaxWidth(), colors = fieldColors())
            if (catalog.group != null && focus == null) FilterChip(onlyFavorites, { onlyFavorites = !onlyFavorites; offset = 0 }, { Text("Favorites") })
            Text("${visible.size} matches · ${if (visible.isEmpty()) 0 else offset+1}–${minOf(offset+50,visible.size)}", color = Muted)
            Row {
                GhostButton("Previous", { offset = maxOf(0,offset-50) }, enabled = offset > 0)
                GhostButton("Next", { offset += 50 }, enabled = offset+50 < visible.size)
            }
        }
        items(displayed, key = { it.id }) { item ->
            Column(Modifier.fillMaxWidth()) {
                Row(Modifier.fillMaxWidth()) {
                    Column(Modifier.weight(1f)) { Text(item.label, color = Cyan); Text(item.category, color = Muted)
                        if (item.detail.isNotBlank()) Text(item.detail, color = Muted) }
                    catalog.group?.let { FavoriteStar(it, item.id, item.label) }
                }
                if (item.id in supportedIds) {
                    if (catalog == GameplayCatalog.ANIMATIONS) {
                        GhostButton(if (commands.busy && commands.activeId == item.id) "Loading…" else "Load playable clips",
                            { commands.loadDictionary(item.id, item.label) }, enabled = canSend)
                        if (commands.dictionaryId == item.id) {
                            val clips = commands.clips?.clips.orEmpty()
                            Text("${clips.size} playable clips · ${if (clips.isEmpty()) 0 else clipOffset + 1}–${minOf(clipOffset + 50, clips.size)}", color = Muted)
                            Row {
                                GhostButton("Previous clips", { clipOffset = maxOf(0, clipOffset - 50) }, enabled = clipOffset > 0 && !commands.busy)
                                GhostButton("Next clips", { clipOffset += 50 }, enabled = clipOffset + 50 < clips.size && !commands.busy)
                            }
                            clips.drop(clipOffset).take(50).forEach { clip ->
                                GhostButton((if (commands.selectedClip == clip) "✓ " else "") + clip.label,
                                    { commands.selectedClip = clip }, enabled = !commands.busy)
                            }
                            NeonButton("Play selected clip", commands.playClip,
                                enabled = canSend && commands.selectedClip != null)
                        }
                    } else {
                        val action = when (catalog) {
                            GameplayCatalog.GARMENTS -> "Apply garment"
                            GameplayCatalog.OUTFITS -> "Apply complete outfit"
                            GameplayCatalog.PARTS -> "Apply vehicle part"
                            GameplayCatalog.VEHICLES -> "Spawn vehicle"
                            GameplayCatalog.OBJECTS -> "Spawn object"
                            GameplayCatalog.CHARACTERS -> "Change model"
                            GameplayCatalog.PLACES, GameplayCatalog.SECRETS -> "Teleport"
                            GameplayCatalog.EFFECTS -> "Apply effect"
                            GameplayCatalog.VARIANTS -> "Apply variant"
                            else -> "Apply selection"
                        }
                        GhostButton(if (commands.busy && commands.activeId == item.id) "Sending…" else action,
                            { commands.submit(catalog.resource, item.id, item.label) }, enabled = canSend)
                    }
                }
            }
        }
    }
}
