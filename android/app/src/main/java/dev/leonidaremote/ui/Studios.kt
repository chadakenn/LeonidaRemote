package dev.leonidaremote.ui

import android.net.Uri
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

internal enum class StudioPage { NONE, CHARACTER, ANIMATION, WEAPONS, MENU }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CharacterStudioPage(onBack: () -> Unit) {
    val context = LocalContext.current
    val catalog = remember {
        parseShapeCatalog(context.assets.open("profiles/body-shape-preview.json").bufferedReader().use { it.readText() })
    }
    val draft = remember { CharacterStudioDraft(catalog) }
    val store = remember { CharacterPresetStore(File(context.filesDir, "character-presets.bin").toPath(), catalog) }
    var modelName by remember { mutableStateOf("") }
    var activeModel by remember { mutableStateOf<String?>(null) }
    var choices by remember { mutableStateOf<Map<String, Int>>(emptyMap()) }
    var presets by remember { mutableStateOf(loadPresets(store)) }
    var presetName by remember { mutableStateOf("") }
    var query by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("Preview only. Nothing is sent to the PS5.") }
    var renaming by remember { mutableStateOf<SavedDemoPreset?>(null) }
    var renameText by remember { mutableStateOf("") }
    val visible = catalog.visibleGroups().flatMap { it.items }
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 14.dp, end = 14.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item {
            PageHeading(Icons.Outlined.Face, "Character Studio")
            GhostButton("Back to mods", onBack)
            Text("Body shape for one character model. Eye color and overall height are not in this list.", color = Muted, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))
            Text(message, color = if (activeModel == null) Muted else Warn, fontSize = 12.sp)
            OutlinedTextField(modelName, { modelName = it }, label = { Text("Demo model name") }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp), singleLine = true, colors = fieldColors())
            NeonButton("Use demo choices", {
                val name = modelName.trim()
                if (name.isEmpty()) {
                    message = "Name the demo model first."
                    return@NeonButton
                }
                try {
                    val counts = visible.associate { it.label to 4 }
                    draft.selectDemoModel(name, counts)
                    activeModel = name
                    choices = draft.choices()
                    message = "Demo choices for $activeModel. These four steps were not read from a PS5."
                } catch (e: Exception) {
                    message = e.message ?: "That demo model was not accepted."
                }
            }, modifier = Modifier.padding(top = 8.dp))
            OutlinedTextField(query, { query = it }, label = { Text("Search body shape") }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp), singleLine = true, colors = fieldColors())
        }
        catalog.visibleGroups(query).forEach { group ->
            item { Text(group.label, color = Purple, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 6.dp)) }
            items(group.items, key = { "${group.label}-${it.label}" }) { item ->
                val count = if (activeModel == null) null else draft.available()[item.label]
                val index = choices[item.label]
                Row(
                    Modifier.fillMaxWidth().background(Card, RoundedCornerShape(14.dp)).border(1.dp, Line, RoundedCornerShape(14.dp)).padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(item.label, color = Color.White, fontWeight = FontWeight.SemiBold)
                        Text(
                            when {
                                activeModel == null -> "Preview. Not a live control."
                                count == null -> "Not offered for this demo."
                                index == null -> "Demo choice not set. $count steps, not a measurement."
                                else -> "Demo choice ${index + 1} of $count. Not a measurement."
                            },
                            color = Muted,
                            fontSize = 12.sp,
                        )
                    }
                    if (count != null) {
                        TextButton(onClick = {
                            val current = choices[item.label] ?: 0
                            if (current > 0) {
                                draft.choose(item.label, current - 1)
                                choices = draft.choices()
                            }
                        }) { Text("−", color = Cyan) }
                        TextButton(onClick = {
                            val current = (choices[item.label] ?: -1) + 1
                            if (current < count) {
                                draft.choose(item.label, current)
                                choices = draft.choices()
                            }
                        }) { Text("+", color = Cyan) }
                    }
                }
            }
        }
        item {
            Text("Saved looks", color = Color.White, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp))
            Text("Saved on this phone for the demo model name. Loading one does not change the PS5.", color = Muted, fontSize = 12.sp)
            OutlinedTextField(presetName, { presetName = it }, label = { Text("Preset name") }, modifier = Modifier.fillMaxWidth(), singleLine = true, colors = fieldColors())
            NeonButton("Save preset", {
                if (presetName.isBlank()) {
                    message = "Name the look first."
                    return@NeonButton
                }
                try {
                    store.add(draft.saveDraft(presetName))
                    presets = store.list()
                    message = "Saved on this phone. It was not applied to a character."
                    presetName = ""
                } catch (e: Exception) {
                    message = e.message ?: "Could not save that preset."
                }
            }, enabled = activeModel != null, modifier = Modifier.padding(top = 6.dp))
        }
        items(presets, key = { it.id }) { preset ->
            Column(Modifier.fillMaxWidth().background(Card, RoundedCornerShape(14.dp)).padding(10.dp)) {
                Text(preset.draft.name, color = Color.White, fontWeight = FontWeight.Bold)
                Text(preset.draft.modelKey, color = Muted, fontSize = 12.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GhostButton("Load", {
                        if (activeModel != preset.draft.modelKey) {
                            message = "Use demo choices for ${preset.draft.modelKey} before loading this look."
                        } else {
                            try {
                                draft.restoreDraft(preset.draft)
                                choices = draft.choices()
                                message = "Loaded on this phone. The PS5 was not changed."
                            } catch (e: Exception) {
                                message = e.message ?: "That look does not match this demo."
                            }
                        }
                    })
                    GhostButton("Rename", {
                        renaming = preset
                        renameText = preset.draft.name
                    })
                    GhostButton("Delete", {
                        store.delete(preset.id)
                        presets = loadPresets(store)
                    })
                }
            }
        }
    }
    renaming?.let { preset ->
        AlertDialog(
            onDismissRequest = { renaming = null },
            title = { Text("Rename look") },
            text = {
                OutlinedTextField(renameText, { renameText = it }, singleLine = true, colors = fieldColors())
            },
            confirmButton = {
                TextButton(onClick = {
                    try {
                        store.rename(preset.id, renameText)
                        presets = store.list()
                        renaming = null
                    } catch (e: Exception) {
                        message = e.message ?: "Could not rename that look."
                        renaming = null
                    }
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { renaming = null }) { Text("Cancel") } },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AnimationStudioPage(
    libraries: DisplayLibraries?,
    onImported: (DisplayLibraries) -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var favorites by remember { mutableStateOf<Set<Int>>(emptySet()) }
    var query by remember { mutableStateOf("") }
    var category by remember { mutableStateOf<String?>(null) }
    var favoritesOnly by remember { mutableStateOf(false) }
    var offset by remember { mutableIntStateOf(0) }
    var note by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val current = libraries?.animations
    LaunchedEffect(current?.fingerprint) {
        favorites = if (current == null) emptySet() else loadFavorites(context, current)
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
        "Import the original Leonida loader. It is not included in this app."
    } else {
        "${libraries.animations.size} animations from the same import as weapons. Playing one is not available."
    }
    val page = current?.search(
        query = query,
        category = category,
        favorites = if (favoritesOnly) favorites else null,
        offset = offset,
        limit = 40,
    )
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 14.dp, end = 14.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item {
            PageHeading(Icons.Outlined.Movie, "Animation Studio")
            GhostButton("Back to mods", onBack)
            Text(message, color = Muted, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))
            Text("Categories and favorites stay on this phone. An id is not a command.", color = Warn, fontSize = 12.sp)
            NeonButton(if (busy) "Reading" else "Import Leonida ELF", { picker.launch(arrayOf("*/*")) }, enabled = !busy, modifier = Modifier.padding(top = 8.dp))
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
                    FilterChip(category == null && !favoritesOnly, { category = null; favoritesOnly = false; offset = 0 }, { Text("All") }, colors = chipColors())
                    FilterChip(favoritesOnly, { favoritesOnly = !favoritesOnly; offset = 0 }, { Text("Favorites ${favorites.size}") }, colors = chipColors())
                    current.categories.keys.sorted().forEach { name ->
                        FilterChip(category == name && !favoritesOnly, { category = name; favoritesOnly = false; offset = 0 }, { Text(name) }, colors = chipColors())
                    }
                }
                Text("${page.total} matches", color = Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
            }
            items(page.rows, key = { it.id }) { entry ->
                val saved = entry.id in favorites
                Row(
                    Modifier.fillMaxWidth().background(Card, RoundedCornerShape(14.dp)).border(1.dp, Line, RoundedCornerShape(14.dp)).padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(entry.label, color = Color.White, fontWeight = FontWeight.SemiBold, maxLines = 1)
                        Text(entry.path, color = Muted, fontSize = 11.sp, maxLines = 2)
                    }
                    IconButton(onClick = {
                        try {
                            val file = AnimationFavorites(File(context.filesDir, "animation-favorites.txt").toPath(), current)
                            favorites = file.setFavorite(entry.id, !saved)
                        } catch (e: Exception) {
                            note = e.message ?: "Favorites could not be updated."
                        }
                    }) {
                        Icon(if (saved) Icons.Filled.Star else Icons.Outlined.StarBorder, contentDescription = if (saved) "Remove favorite" else "Favorite", tint = if (saved) Purple else Muted)
                    }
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
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }
    var category by remember { mutableStateOf<String?>(null) }
    var note by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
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
    val weapons = libraries?.weapons
    val rows = weapons?.search(query, category).orEmpty()
    val message = note ?: if (weapons == null) {
        "Import the original Leonida loader once. Weapon names are not included in this app."
    } else {
        "${weapons.entries.size} weapon names in ${weapons.categories.size} categories. Choosing one does not give it."
    }
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 14.dp, end = 14.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item {
            PageHeading(Icons.Outlined.Star, "Weapons Studio")
            GhostButton("Back to mods", onBack)
            Text(message, color = Muted, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))
            Text("Names come from the original menu. An entry is not a command.", color = Warn, fontSize = 12.sp)
            NeonButton(if (busy) "Reading" else "Import Leonida ELF", { picker.launch(arrayOf("*/*")) }, enabled = !busy, modifier = Modifier.padding(top = 8.dp))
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
                    Text(weapon.name, color = Color.White, fontWeight = FontWeight.SemiBold)
                    Text(weapon.category, color = Muted, fontSize = 12.sp)
                }
            }
        }
    }
}

private fun loadPresets(store: CharacterPresetStore) = runCatching { store.list() }.getOrDefault(emptyList())

private fun loadFavorites(context: android.content.Context, library: AnimationLibrary): Set<Int> =
    runCatching { AnimationFavorites(File(context.filesDir, "animation-favorites.txt").toPath(), library).list() }.getOrDefault(emptySet())
