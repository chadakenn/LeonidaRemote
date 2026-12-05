package dev.leonidaremote.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import dev.leonidaremote.compatibility.IplBrowseCatalog
import dev.leonidaremote.compatibility.UniversalCatalogEntry
import dev.leonidaremote.compatibility.V06IplCatalog
import dev.leonidaremote.compatibility.VerifiedRelease
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun V06StudiosPage(release: VerifiedRelease, focus: ModFavorite? = null, onBack: () -> Unit) {
    var catalog by remember { mutableStateOf<IplBrowseCatalog?>(null) }
    var query by remember { mutableStateOf("") }
    var group by remember { mutableStateOf<String?>(null) }
    var note by remember { mutableStateOf("Loading reviewed labels…") }
    var failed by remember { mutableStateOf(false) }
    var favoritesOnly by remember { mutableStateOf(focus != null) }
    var repeatedOnly by remember { mutableStateOf(false) }
    var sortLabels by remember { mutableStateOf(false) }
    val favorites = LocalModFavorites.current
    val saved = favorites?.availableEntries(release.profile.release, LocalFavoriteCatalogs.current).orEmpty()
        .filter { it.group == FavoriteGroup.IPL }.map { it.id }.toSet()
    LaunchedEffect(release.profile.loaderSha256) {
        runCatching { withContext(Dispatchers.IO) { V06IplCatalog.describe(release) } }.onSuccess {
            catalog = it
            note = "${it.storedRows} labels in ${it.groupNames.size} groups. ${it.repeatedRecords} repeated records stay in every group they belong to. Load maps from the original IPL Menu."
        }.onFailure { failed = true; note = "IPL resource could not be verified. The catalog was not changed." }
    }
    val rows = catalog?.entries.orEmpty()
    val visible = rows.filter { (focus == null || it.id == focus.id) && (group == null || it.category == group) &&
        (!favoritesOnly || it.id in saved) && (!repeatedOnly || it.detail.startsWith("Repeated record")) && it.matchesQuery(query) }
        .let { if (sortLabels) it.sortedBy { row -> row.label.lowercase() } else it }
    BackHandler(onBack = onBack)
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            PageHeading(Icons.Outlined.GridView, "IPLs & interiors")
            GhostButton("Back", onBack)
            Text(note, color = if (failed) Warn else Cyan)
            Text("Group and row labels are verified. Other record fields and links stay opaque. No load or unload command is enabled.", color = Muted)
            if (catalog == null && !failed) Text("Loading…", color = Muted)
            OutlinedTextField(query, { query = it.take(128) }, label = { Text("Search IPLs and interiors") }, singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), colors = fieldColors(), modifier = Modifier.fillMaxWidth())
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(favoritesOnly, { favoritesOnly = !favoritesOnly }, { Text("Favorites") })
                FilterChip(repeatedOnly, { repeatedOnly = !repeatedOnly }, { Text("Repeated") })
                FilterChip(sortLabels, { sortLabels = !sortLabels }, { Text(if (sortLabels) "A–Z" else "Original order") })
            }
            GhostButton("All groups", { group = null })
        }
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(catalog?.groupNames.orEmpty()) { category ->
                    val count = rows.count { it.category == category }
                    FilterChip(group == category, { group = if (group == category) null else category }, { Text("$category · $count") })
                }
            }
        }
        item { Text(if (failed) "Nothing to browse." else "${visible.size} matches", color = Muted) }
        items(visible, key = { it.id }) { row ->
            IplRow(row, row.id in saved)
        }
    }
}

@Composable
private fun IplRow(row: UniversalCatalogEntry, saved: Boolean) {
    Section(if (saved) "★ ${row.label}" else row.label) {
        Text(row.category, color = Muted)
        Text(row.detail, color = Muted)
        FavoriteActionRow(FavoriteGroup.IPL, row.id, row.label, {}, enabled = false, buttonLabel = "Original IPL Menu")
    }
}
