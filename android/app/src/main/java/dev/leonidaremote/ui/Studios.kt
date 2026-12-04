package dev.leonidaremote.ui

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Face
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.leonidaremote.research.B1QuickAnimation
import dev.leonidaremote.research.AnimationFavorites
import dev.leonidaremote.research.AnimationLibrary
import dev.leonidaremote.research.CharacterPresetStore
import dev.leonidaremote.research.CharacterStudioDraft
import dev.leonidaremote.research.DisplayLibraries
import dev.leonidaremote.research.SavedDemoPreset
import dev.leonidaremote.research.importDisplayLibraries
import dev.leonidaremote.research.parseShapeCatalog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

internal enum class StudioPage { NONE, CHARACTER, VEHICLES, ANIMATION, WEAPONS, MENU, OUTFITS, EFFECTS, OBJECTS, GUARD_MODELS, GUARD_WEAPONS, LOCATIONS, ENTITIES, SPAWN_PEDS }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CharacterStudioPage(onBack: () -> Unit) {
    val context = LocalContext.current
    val catalog = remember {
        parseShapeCatalog(context.assets.open("profiles/body-shape-preview.json").bufferedReader().use { it.readText() })
    }
    var query by remember { mutableStateOf("") }
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 14.dp, end = 14.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item {
            PageHeading(Icons.Outlined.Face, "Character Studio")
            GhostButton("Back to mods", onBack)
            Text("Character adjustments are not available yet. Options below come from the original menu.", color = Muted, fontSize = 13.sp)
            OutlinedTextField(query, { query = it }, label = { Text("Search body shape") }, modifier = Modifier.fillMaxWidth(), singleLine = true, colors = fieldColors())
        }
        catalog.visibleGroups(query).forEach { group ->
            item { Text(group.label, color = Purple, fontWeight = FontWeight.Bold) }
            items(group.items, key = { "${group.label}-${it.label}" }) { item ->
                Row(
                    Modifier.fillMaxWidth().background(Card, RoundedCornerShape(14.dp)).border(1.dp, Line, RoundedCornerShape(14.dp)).padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(item.label, color = Color.White, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    Text("Unavailable", color = Muted, fontSize = 12.sp)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AnimationStudioPage(
    libraries: DisplayLibraries?,
    onImported: (DisplayLibraries) -> Unit,
    ui: dev.leonidaremote.AppUi? = null,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val store = LocalModFavorites.current
    val focus = LocalFavoriteFocus.current?.takeIf { it.group == FavoriteGroup.ANIMATION }
    val favorites = store?.availableEntries(LocalFavoriteRelease.current, LocalFavoriteCatalogs.current).orEmpty()
        .filter { it.group == FavoriteGroup.ANIMATION && it.id.startsWith("dict:") }
        .mapNotNull { it.id.removePrefix("dict:").toIntOrNull() }.toSet()
    var query by remember { mutableStateOf("") }
    var category by remember { mutableStateOf<String?>(null) }
    var favoritesOnly by remember(focus) { mutableStateOf(focus != null) }
    var recentOnly by remember { mutableStateOf(false) }
    var recent by remember { mutableStateOf<List<Int>>(emptyList()) }
    var categoryPicker by remember { mutableStateOf(false) }
    var viewed by remember { mutableStateOf<dev.leonidaremote.research.AnimationEntry?>(null) }
    var offset by remember { mutableIntStateOf(0) }
    var note by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var dictionarySelection by remember { mutableStateOf<List<dev.leonidaremote.research.B1AnimationNode>>(emptyList()) }
    if(dictionarySelection.isNotEmpty() && ui!=null) {
        DirectAnimationPage(ui,dictionarySelection) { dictionarySelection=emptyList() }
        return
    }
    var quickPicker by remember { mutableStateOf(false) }
    var quickSelection by remember(focus) { mutableStateOf(B1QuickAnimation.values().firstOrNull { focus?.id == "quick:${it.name}" }) }
    val quick = quickSelection
    if (quick != null && ui != null) {
        DirectCommandPage(ui, animation = quick) { if (focus?.id?.startsWith("quick:") == true) onBack() else quickSelection = null }
        return
    }
    BackHandler(onBack = onBack)
    val current = libraries?.animations
    LaunchedEffect(current?.fingerprint) {
        if (current != null && store != null && store.needsAnimationMigration()) {
            val legacy = loadFavorites(context, current).toList().chunked(200).flatMap { current.recent(it, limit = 200).rows }
            store.migrateAnimations(legacy.map { ModFavorite(FavoriteGroup.ANIMATION, "dict:${it.id}", it.label.replace('_', ' ')) })
        }
        recent = if (current == null) emptyList() else context.getSharedPreferences("animation-recent", 0)
            .getString(current.fingerprint, "").orEmpty().split(',').mapNotNull { it.toIntOrNull() }.filter { current.contains(it) }.distinct().take(50)
        offset = 0
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            busy = true
            val outcome = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openInputStream(uri)?.use { importDisplayLibraries(it) }
                        ?: error("The file could not be opened.")
                }
            }
            outcome.fold(
                onSuccess = { imported ->
                    note = null
                    onImported(imported)
                },
                onFailure = { error ->
                    note = error.message ?: "That file was not accepted."
                },
            )
            busy = false
        }
    }
    val message = note ?: if (libraries == null) {
        "Import the extracted original Leonida v0.4b1 ELF."
    } else {
        "${libraries.animations.size} animation dictionaries · ready to select."
    }
    val page = remember(current, query, category, favoritesOnly, favorites, recentOnly, recent, offset, focus) { if (focus != null) current?.recent(listOfNotNull(focus.id.removePrefix("dict:").toIntOrNull()), query, offset, 40) else if (recentOnly) current?.recent(recent, query, offset, 40) else current?.search(
        query = query,
        category = category,
        favorites = if (favoritesOnly) favorites else null,
        offset = offset,
        limit = 40,
    ) }
    viewed?.let { entry ->
        AlertDialog(onDismissRequest = { viewed = null }, title = { Text(entry.label.replace('_', ' ')) },
            text = { Text(entry.path + "\n\nOriginal label: " + entry.label + "\nLoad the original game's playable clips without opening the overlay.") },
            confirmButton = { if(ui!=null && dev.leonidaremote.research.validB1AnimationRoute(entry.route)) TextButton(onClick = { dictionarySelection=entry.route; viewed=null }) { Text("Load clips directly") } },
            dismissButton = { TextButton(onClick = { viewed = null }) { Text("Close") } })
    }
    if (quickPicker) AlertDialog(onDismissRequest = { quickPicker = false },
        title = { Text("Direct quick animations") },
        text = {
            LazyColumn(Modifier.fillMaxWidth()) {
                items(B1QuickAnimation.values().toList()) { animation ->
                    FavoriteActionRow(FavoriteGroup.ANIMATION, "quick:${animation.name}", animation.label, { quickSelection = animation; quickPicker = false })
                }
            }
        },
        confirmButton = { TextButton(onClick = { quickPicker = false }) { Text("Close") } })
    if (categoryPicker && current != null) AlertDialog(onDismissRequest = { categoryPicker = false },
        title = { Text("Animation categories") },
        text = {
            LazyColumn(Modifier.fillMaxWidth()) {
                items(current.categories.keys.sorted()) { name ->
                    GhostButton("$name (${current.categories.getValue(name)})", {
                        category = name; favoritesOnly = false; recentOnly = false; offset = 0; categoryPicker = false
                    })
                }
            }
        },
        confirmButton = { TextButton(onClick = { categoryPicker = false }) { Text("Close") } })
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 14.dp, end = 14.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item {
            PageHeading(Icons.Outlined.Movie, "Animation Studio")
            GhostButton(if (focus != null) "Back to favorites" else "Back to mods", onBack)
            Text(message, color = Muted, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))
            Text("67 quick presets and direct dictionary clip loading. No virtual controller required. Experimental.", color = Warn, fontSize = 12.sp)
            if (ui != null) NeonButton("Play quick animation", { quickPicker = true })
            if (current == null) NeonButton(if (busy) "Reading" else "Import extracted ELF", { picker.launch(arrayOf("*/*")) }, enabled = !busy, modifier = Modifier.padding(top = 8.dp))
        }
        if (current != null && page != null) {
            item {
                OutlinedTextField(
                    query,
                    {
                        if (it.length <= 256) query = it
                        offset = 0
                    },
                    label = { Text("Search animations") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    colors = fieldColors(),
                )
                Row(Modifier.horizontalScroll(rememberScrollState()).padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(category == null && !favoritesOnly && !recentOnly, { category = null; favoritesOnly = false; recentOnly = false; offset = 0 }, { Text("All") }, colors = chipColors())
                    FilterChip(favoritesOnly, { favoritesOnly = !favoritesOnly; recentOnly = false; category = null; offset = 0 }, { Text("Favorites ${favorites.size}") }, colors = chipColors())
                    FilterChip(recentOnly, { recentOnly = !recentOnly; favoritesOnly = false; category = null; offset = 0 }, { Text("Recent ${recent.size}") }, colors = chipColors())
                    GhostButton(category ?: "Categories", { categoryPicker = true })
                }
                Text("${page.total} matches", color = Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
            }
            items(page.rows, key = { it.id }) { entry ->
                Row(
                    Modifier.fillMaxWidth().background(Card, RoundedCornerShape(14.dp)).border(1.dp, Line, RoundedCornerShape(14.dp)).padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f).clickable {
                        viewed = entry
                        recent = (listOf(entry.id) + recent).distinct().take(50)
                        context.getSharedPreferences("animation-recent", 0).edit().putString(current.fingerprint, recent.joinToString(",")).apply()
                    }) {
                        Text(entry.label.replace('_', ' '), color = Color.White, fontWeight = FontWeight.SemiBold, maxLines = 1)
                        Text(entry.path, color = Muted, fontSize = 11.sp, maxLines = 2)
                    }
                    FavoriteStar(FavoriteGroup.ANIMATION, "dict:${entry.id}", entry.label.replace('_', ' '))
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (offset > 0) GhostButton("Previous", { offset = (offset - 40).coerceAtLeast(0) })
                    if (offset + page.rows.size < page.total) GhostButton("Next", { offset += 40 })
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun WeaponsStudioPage(
    libraries: DisplayLibraries?,
    onImported: (DisplayLibraries) -> Unit,
    ui: dev.leonidaremote.AppUi? = null,
    guard:Boolean=false,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }
    var category by remember { mutableStateOf<String?>(null) }
    var note by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val commands = rememberStudioCommand(ui, guard=guard)
    val canSend = ui?.hostConfirmed == true && !ui.busy && !ui.discovering && !ui.simulator && !commands.busy
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            busy = true
            val outcome = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openInputStream(uri)?.use { importDisplayLibraries(it) }
                        ?: error("The file could not be opened.")
                }
            }
            outcome.fold(
                onSuccess = { imported ->
                    note = null
                    category = null
                    onImported(imported)
                },
                onFailure = { error ->
                    note = error.message ?: "That file was not accepted."
                },
            )
            busy = false
        }
    }
    val favoriteGroup = if (guard) FavoriteGroup.GUARD_WEAPON else FavoriteGroup.WEAPON
    val focus = LocalFavoriteFocus.current?.takeIf { it.group == favoriteGroup }
    BackHandler { if (!commands.busy) onBack() }
    val weapons = libraries?.weapons
    val rows = weapons?.search(query, category).orEmpty().filter { focus == null || focus.id == it.ordinal.toString() }
    val message = note ?: if (weapons == null) {
        "Import the extracted original Leonida v0.4b1 ELF."
    } else {
        "${weapons.entries.size} weapon names · ${weapons.categories.size} categories."
    }
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 14.dp, end = 14.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item {
            PageHeading(Icons.Outlined.Star, if(guard) "Bodyguard Weapons" else "Weapons Studio")
            GhostButton(if (focus != null) "Back to favorites" else "Back to mods", onBack, enabled = !commands.busy)
            Text(message, color = Muted, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))
            Text(if(guard) "Tap Give to equip your guards." else "Tap Give to add a weapon in game.", color = Muted, fontSize = 12.sp)
            if(commands.message.isNotBlank()) Text(commands.message,color=Cyan,fontSize=12.sp)
            if (weapons == null) NeonButton(if (busy) "Reading" else "Import extracted ELF", { picker.launch(arrayOf("*/*")) }, enabled = !busy, modifier = Modifier.padding(top = 8.dp))
        }
        if (weapons != null) {
            item {
                OutlinedTextField(
                    query,
                    { if (it.length <= 256) query = it },
                    label = { Text("Search weapons") },
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                    singleLine = true,
                    colors = fieldColors(),
                )
                Row(Modifier.horizontalScroll(rememberScrollState()).padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(category == null, { category = null }, { Text("All ${weapons.entries.size}") }, colors = chipColors())
                    weapons.categories.keys.forEach { name ->
                        FilterChip(
                            category == name,
                            { category = name },
                            { Text("$name ${weapons.categories.getValue(name)}") },
                            colors = chipColors(),
                        )
                    }
                }
            }
            items(rows, key = { it.ordinal }) { weapon ->
                Column(
                    Modifier.fillMaxWidth().background(Card, RoundedCornerShape(14.dp)).border(1.dp, Line, RoundedCornerShape(14.dp)).padding(10.dp),
                ) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(weapon.name, color = Color.White, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                        FavoriteStar(favoriteGroup, weapon.ordinal.toString(), weapon.name)
                    }
                    Text(weapon.category, color = Muted, fontSize = 12.sp)
                    weapon.target?.let { target -> if (ui != null) {
                        GhostButton(if(commands.activeOrdinal==target.ordinal) "Sending…" else if(guard) "Give to guards" else "Give weapon", { commands.submit(target) }, enabled=canSend)
                        if(commands.lastOrdinal==target.ordinal && commands.message.isNotBlank()) Text(commands.message,color=Muted,fontSize=12.sp)
                    } }
                }
            }
        }
    }
}

private fun loadPresets(store: CharacterPresetStore) = runCatching { store.list() }.getOrDefault(emptyList())

private fun loadFavorites(context: android.content.Context, library: AnimationLibrary): Set<Int> =
    runCatching { AnimationFavorites(File(context.filesDir, "animation-favorites.txt").toPath(), library).list() }.getOrDefault(emptySet())
