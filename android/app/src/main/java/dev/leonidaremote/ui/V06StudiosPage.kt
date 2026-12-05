package dev.leonidaremote.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.leonidaremote.compatibility.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun V06StudiosPage(release: VerifiedRelease, focus: ModFavorite? = null, onBack: () -> Unit) {
    var rows by remember { mutableStateOf<List<UniversalCatalogEntry>>(emptyList()) }
    var query by remember { mutableStateOf("") }
    var group by remember { mutableStateOf<String?>(null) }
    var offset by remember { mutableIntStateOf(0) }
    var note by remember { mutableStateOf("Loading reviewed labels…") }
    var favoritesOnly by remember { mutableStateOf(focus != null) }
    val favorites = LocalModFavorites.current
    val saved = favorites?.availableEntries(release.profile.release, LocalFavoriteCatalogs.current).orEmpty()
        .filter { it.group == FavoriteGroup.IPL }.map { it.id }.toSet()
    LaunchedEffect(release) {
        runCatching { withContext(Dispatchers.IO) { V06IplCatalog.read(release) } }.onSuccess {
            rows = it; note = "${it.size} labels in ${it.map { r -> r.category }.distinct().size} groups. Browsing only; load maps and interiors using the original IPL Menu."
        }.onFailure { note = "IPL resource could not be verified." }
    }
    val visible = rows.filter { (focus == null || it.id == focus.id) && (group == null || it.category == group) &&
        (!favoritesOnly || it.id in saved) && it.matchesQuery(query) }
    BackHandler(onBack = onBack)
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            PageHeading(Icons.Outlined.GridView, "IPLs & interiors")
            GhostButton("Back", onBack)
            Text(note, color = Cyan)
            Text("Group and row labels are verified. Other record fields and links remain opaque, and no live load/unload action is enabled.", color = Muted)
            OutlinedTextField(query, { query = it.take(128); offset = 0 }, label = { Text("Search IPLs and interiors") }, colors = fieldColors(), modifier = Modifier.fillMaxWidth())
            FilterChip(favoritesOnly, { favoritesOnly = !favoritesOnly; offset = 0 }, { Text("Favorites") })
            GhostButton("All groups", { group = null; offset = 0 })
        }
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(rows.map { it.category }.distinct()) { category ->
                    FilterChip(group == category, { group = if (group == category) null else category; offset = 0 }, { Text(category) })
                }
            }
        }
        item {
            Text("${visible.size} matches", color = Muted)
            Row { GhostButton("Previous", { offset = maxOf(0,offset-40) }, enabled = offset>0); GhostButton("Next", { offset += 40 }, enabled = offset+40 < visible.size) }
        }
        items(visible.drop(offset).take(40), key = { it.id }) { row ->
            Text(row.category, color = Muted)
            FavoriteActionRow(FavoriteGroup.IPL, row.id, row.label, {}, enabled = false)
        }
    }
}
