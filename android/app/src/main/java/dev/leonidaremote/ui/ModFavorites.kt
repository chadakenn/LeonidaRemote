package dev.leonidaremote.ui

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import org.json.JSONArray
import org.json.JSONObject

// IDs are scoped to the supported original v0.4b1 catalog, not display names or live addresses.
internal enum class FavoriteGroup(val title: String, val studio: StudioPage? = null) {
    LIVE("Live controls"),
    VEHICLE("Vehicles", StudioPage.VEHICLES),
    CHARACTER("Character models", StudioPage.CHARACTER),
    PED("Peds & animals", StudioPage.SPAWN_PEDS),
    GUARD_MODEL("Bodyguard models", StudioPage.GUARD_MODELS),
    WEAPON("Weapons", StudioPage.WEAPONS),
    GUARD_WEAPON("Bodyguard weapons", StudioPage.GUARD_WEAPONS),
    WARDROBE("Wardrobe", StudioPage.OUTFITS),
    ANIMATION("Animations", StudioPage.ANIMATION),
    OBJECT("Objects", StudioPage.OBJECTS),
    EFFECT("Effects", StudioPage.EFFECTS),
    LOCATION("Teleport", StudioPage.LOCATIONS),
    MENU("Original menu", StudioPage.MENU)
}
internal data class ModFavorite(val group: FavoriteGroup, val id: String, val label: String)

internal class ModFavoriteStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("mod-favorites-v04b1", Context.MODE_PRIVATE)
    var entries by mutableStateOf(load())
        private set
    private fun load(): List<ModFavorite> = runCatching {
        val array = JSONArray(prefs.getString("entries", "[]") ?: "[]")
        (0 until array.length()).mapNotNull { index ->
            runCatching {
                val item = array.getJSONObject(index)
                ModFavorite(FavoriteGroup.valueOf(item.getString("group")), item.getString("id"), item.getString("label"))
            }.getOrNull()
        }.distinctBy { it.group to it.id }
    }.getOrDefault(emptyList())
    private fun save(next: List<ModFavorite>) {
        val array = JSONArray()
        next.forEach { array.put(JSONObject().put("group", it.group.name).put("id", it.id).put("label", it.label)) }
        prefs.edit().putString("entries", array.toString()).apply()
        entries = next
    }
    fun contains(group: FavoriteGroup, id: String) = entries.any { it.group == group && it.id == id }
    fun toggle(item: ModFavorite) {
        save(if (contains(item.group, item.id)) entries.filterNot { it.group == item.group && it.id == item.id } else entries + item)
    }
    fun migrateAnimations(items: List<ModFavorite>) {
        if (prefs.getBoolean("animation-migrated", false)) return
        save((entries + items).distinctBy { it.group to it.id })
        prefs.edit().putBoolean("animation-migrated", true).apply()
    }
    fun needsAnimationMigration() = !prefs.getBoolean("animation-migrated", false)
}
internal val LocalModFavorites = staticCompositionLocalOf<ModFavoriteStore?> { null }
internal val LocalFavoriteFocus = staticCompositionLocalOf<ModFavorite?> { null }
@Composable
internal fun rememberModFavorites(): ModFavoriteStore {
    val context = LocalContext.current
    return remember(context) { ModFavoriteStore(context) }
}
@Composable
internal fun FavoriteStar(group: FavoriteGroup, id: String, label: String) {
    val store = LocalModFavorites.current ?: return
    val saved = store.contains(group, id)
    IconButton(onClick = { store.toggle(ModFavorite(group, id, label)) }, modifier = Modifier.size(48.dp)) {
        Icon(if (saved) Icons.Filled.Star else Icons.Outlined.StarBorder,
            contentDescription = if (saved) "Remove $label from favorites" else "Add $label to favorites",
            tint = if (saved) Color(0xFFFFD54F) else Muted)
    }
}
@Composable
internal fun FavoriteActionRow(group: FavoriteGroup, id: String, label: String, action: () -> Unit,
                               enabled: Boolean = true, buttonLabel: String = label) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f)) { GhostButton(buttonLabel, action, enabled = enabled) }
        FavoriteStar(group, id, label)
    }
}
@Composable
internal fun FavoritesPage(store: ModFavoriteStore, onOpen: (ModFavorite) -> Unit, onBack: () -> Unit) {
    var query by remember { mutableStateOf("") }
    BackHandler(onBack = onBack)
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            PageHeading(Icons.Outlined.StarBorder, "Favorites")
            GhostButton("Back to mods", onBack)
            Text("Saved on this phone. Tap an item to open its original control.", color = Muted)
            OutlinedTextField(query, { query = it.take(160) }, label = { Text("Search favorites") },
                modifier = Modifier.fillMaxWidth(), singleLine = true, colors = fieldColors())
            if (store.entries.isEmpty()) Text("Tap a star beside any supported item to save it here.", color = Cyan)
        }
        FavoriteGroup.values().forEach { group ->
            val rows = store.entries.filter { it.group == group && (it.label.contains(query.trim(), true) || group.title.contains(query.trim(), true)) }
            if (rows.isNotEmpty()) {
                item(key = "heading-${group.name}") { Text(group.title, color = Cyan) }
                items(rows, key = { "${it.group.name}:${it.id}" }) { entry ->
                    FavoriteActionRow(entry.group, entry.id, entry.label, { onOpen(entry) })
                }
            }
        }
    }
}
