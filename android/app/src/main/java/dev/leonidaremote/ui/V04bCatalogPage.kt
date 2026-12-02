package dev.leonidaremote.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import dev.leonidaremote.V04bCatalog
import dev.leonidaremote.V04bGroup
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun V04bCatalogPage(localElf: java.io.File? = null, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var groups by remember { mutableStateOf<List<V04bGroup>>(emptyList()) }
    var query by remember { mutableStateOf("") }
    var expanded by remember { mutableStateOf<Set<Int>>(emptySet()) }
    var message by remember { mutableStateOf("Select your original v0.4b1 ELF. Nothing is sent to the PS5.") }
    androidx.compose.runtime.LaunchedEffect(localElf) {
        if (localElf != null && groups.isEmpty() && !busy) {
            busy = true
            try {
                val result = withContext(Dispatchers.IO) { localElf.inputStream().use { V04bCatalog.read(it) } }
                groups = result.second
                message = "${result.first} · ${groups.size} candidate groups · ${groups.sumOf { it.rows.size }} rows"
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
                    message = "${result.first} · ${groups.size} candidate groups · ${groups.sumOf { it.rows.size }} rows"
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
            GhostButton("Back to menus", onBack)
            if (groups.isEmpty()) NeonButton(if (busy) "Reading…" else "Import v0.4b1 ELF", { picker.launch(arrayOf("*/*")) }, enabled = !busy)
            Text(message, color = Cyan, fontSize = 13.sp)
            Text("Tap a group to browse its options. Groups are provisional, not the exact in-game menu tree. Live control is unavailable.", color = Muted, fontSize = 12.sp)
            if (groups.isNotEmpty()) GhostButton(if (expanded.size == groups.size) "Collapse all" else "Expand all", { expanded = if (expanded.size == groups.size) emptySet() else groups.map { it.id }.toSet() })
            OutlinedTextField(query, { query = it }, label = { Text("Search menu labels") }, modifier = Modifier.fillMaxWidth(), singleLine = true, colors = fieldColors())
        }
        groups.forEach { group ->
            val visible = group.rows.filter { it.label.contains(query.trim(), ignoreCase = true) }
            if (visible.isNotEmpty()) {
                item(key = "group-${group.id}") {
                    GhostButton("${if (group.id in expanded) "−" else "+"} ${group.rows.first().label} (${group.rows.size})", { expanded = if (group.id in expanded) expanded - group.id else expanded + group.id })
                }
                if (group.id in expanded || query.isNotBlank()) items(visible.size, key = { index -> "row-${group.id}-$index" }) { index ->
                    Column(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                        Text(visible[index].label, color = Color.White)
                    }
                }
            }
        }
        if (groups.isNotEmpty() && groups.none { group -> group.rows.any { it.label.contains(query.trim(), true) } }) {
            item { Text("No matching labels.", color = Muted) }
        }
    }
}
