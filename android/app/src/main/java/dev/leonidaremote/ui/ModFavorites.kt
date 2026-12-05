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
import dev.leonidaremote.compatibility.FavoriteIdentities
import dev.leonidaremote.compatibility.FavoriteIdentity

// Semantic features stay stable; item IDs require either a release scope or an exact resource digest.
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
    MENU("Original menu", StudioPage.MENU),
    IPL("IPLs and interiors"),
    VEHICLE_PART("Vehicle customization"),
    PAIRED_ANIMATION("Paired animations"),
    PATCH("Patches"),
    WARDROBE_VARIANT("Wardrobe variants")
}
internal data class ModFavorite(
    val group: FavoriteGroup,
    val id: String,
    val label: String,
    val release: String = FavoriteIdentities.LEGACY_RELEASE,
    val catalogSha256: String? = FavoriteIdentities.legacyResource(group.name, id),
) {
    val identity: FavoriteIdentity = FavoriteIdentity(FavoriteIdentities.featureFor(group.name), id, release, catalogSha256)
    init { require(label.length in 1..512 && label.none { it.isISOControl() }) }
}

internal class ModFavoriteStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("mod-favorites-v04b1", Context.MODE_PRIVATE)
    var message by mutableStateOf<String?>(null)
        private set
    var entries by mutableStateOf(load())
        private set
    private fun load(): List<ModFavorite> = runCatching {
        val text = prefs.getString("entries", "[]") ?: "[]"
        require(text.length <= 4_000_000)
        val array = JSONArray(text)
        require(array.length() <= 10_000)
        (0 until array.length()).mapNotNull { index ->
            runCatching {
                val item = array.getJSONObject(index)
                val group = FavoriteGroup.valueOf(item.getString("group"))
                val id = item.getString("id")
                // Rows without identity metadata are from PR #3's verified v0.4b1 catalog.
                val release = if (item.has("release")) item.getString("release") else FavoriteIdentities.LEGACY_RELEASE
                val digest = if (item.has("release")) item.optString("catalogSha256").takeIf { it.isNotBlank() }
                    else FavoriteIdentities.legacyResource(group.name, id)
                ModFavorite(group, id, item.getString("label"), release, digest)
            }.getOrNull()
        }.distinctBy { it.identity.stableKey }
    }.getOrDefault(emptyList())
    private fun save(next: List<ModFavorite>): Boolean {
        if (next.size > 10_000) { message = "Favorite limit reached. Remove an item before adding another."; return false }
        val array = JSONArray()
        next.forEach {
            array.put(JSONObject().put("group", it.group.name).put("id", it.id).put("label", it.label)
                .put("release", it.release).put("featureId", it.identity.featureId)
                .put("catalogSha256", it.catalogSha256 ?: ""))
        }
        val encoded = array.toString()
        if (encoded.length > 4_000_000) { message = "Favorite storage is full. Existing favorites were kept."; return false }
        prefs.edit().putString("entries", encoded).apply()
        entries = next
        message = null
        return true
    }
    fun contains(group: FavoriteGroup, id: String, release: String = FavoriteIdentities.LEGACY_RELEASE,
                 catalogs: Map<String, String> = FavoriteIdentities.legacyResources): Boolean {
        val identity = FavoriteIdentities.create(group.name, id, release, catalogs)
        return entries.any { it.identity.stableKey == identity.stableKey }
    }
    fun availableEntries(release: String, catalogs: Map<String, String>): List<ModFavorite> =
        entries.filter { it.identity.availableIn(release, catalogs) }
    fun toggle(item: ModFavorite) {
        val key = item.identity.stableKey
        save(if (entries.any { it.identity.stableKey == key }) entries.filterNot { it.identity.stableKey == key } else entries + item)
    }
    fun migrateAnimations(items: List<ModFavorite>) {
        if (prefs.getBoolean("animation-migrated", false)) return
        if (save((entries + items).distinctBy { it.identity.stableKey }))
            prefs.edit().putBoolean("animation-migrated", true).apply()
    }
    fun needsAnimationMigration() = !prefs.getBoolean("animation-migrated", false)
    /** Upgrade a scoped identity only from a locally verified copy of its owning original. */
    fun promoteVerifiedIdentities(catalogsByRelease: Map<String, Map<String, String>>) {
        val next = entries.map { entry ->
            if (entry.catalogSha256 != null) entry else {
                val catalog = catalogsByRelease[entry.release].orEmpty()
                val identity = FavoriteIdentities.create(entry.group.name, entry.id, entry.release, catalog)
                if (identity.resourceSha256 != null) entry.copy(catalogSha256 = identity.resourceSha256) else entry
            }
        }.distinctBy { it.identity.stableKey }
        if (next != entries) save(next)
    }
}
internal val LocalModFavorites = staticCompositionLocalOf<ModFavoriteStore?> { null }
internal val LocalFavoriteFocus = staticCompositionLocalOf<ModFavorite?> { null }
internal val LocalFavoriteRelease = staticCompositionLocalOf { FavoriteIdentities.LEGACY_RELEASE }
internal val LocalFavoriteCatalogs = staticCompositionLocalOf { FavoriteIdentities.legacyResources }
@Composable
internal fun rememberModFavorites(): ModFavoriteStore {
    val context = LocalContext.current
    return remember(context) { ModFavoriteStore(context) }
}
@Composable
internal fun FavoriteStar(group: FavoriteGroup, id: String, label: String) {
    val store = LocalModFavorites.current ?: return
    val release = LocalFavoriteRelease.current
    val catalogs = LocalFavoriteCatalogs.current
    val identity = FavoriteIdentities.create(group.name, id, release, catalogs)
    val saved = store.contains(group, id, release, catalogs)
    IconButton(onClick = { store.toggle(ModFavorite(group, id, label, release, identity.resourceSha256)) }, modifier = Modifier.size(48.dp)) {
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
    val release = LocalFavoriteRelease.current
    val catalogs = LocalFavoriteCatalogs.current
    BackHandler(onBack = onBack)
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            PageHeading(Icons.Outlined.StarBorder, "Favorites")
            GhostButton("Back to mods", onBack)
            Text("Saved on this phone. Tap an item to open its original control.", color = Muted)
            store.message?.let { Text(it, color = Warn) }
            OutlinedTextField(query, { query = it.take(160) }, label = { Text("Search favorites") },
                modifier = Modifier.fillMaxWidth(), singleLine = true, colors = fieldColors())
            if (store.entries.isEmpty()) Text("Tap a star beside any supported item to save it here.", color = Cyan)
        }
        FavoriteGroup.values().forEach { group ->
            val rows = store.entries.filter { it.group == group && (it.label.contains(query.trim(), true) || group.title.contains(query.trim(), true)) }
            if (rows.isNotEmpty()) {
                item(key = "heading-${group.name}") { Text(group.title, color = Cyan) }
                items(rows, key = { it.identity.stableKey }) { entry ->
                    val available = entry.identity.availableIn(release, catalogs)
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.weight(1f)) {
                            GhostButton(if (available) entry.label else "${entry.label} · ${entry.release}",
                                { onOpen(entry) }, enabled = available)
                        }
                        IconButton(onClick = { store.toggle(entry) }, modifier = Modifier.size(48.dp)) {
                            Icon(Icons.Filled.Star, contentDescription = "Remove ${entry.label} from favorites", tint = Color(0xFFFFD54F))
                        }
                    }
                }
            }
        }
    }
}
