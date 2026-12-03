package dev.leonidaremote.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Face
import androidx.compose.material.icons.outlined.DirectionsCar
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.leonidaremote.research.ModelLibraries
import dev.leonidaremote.AppUi
import dev.leonidaremote.research.B1StudioTarget
import dev.leonidaremote.research.importModelLibraries
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withContext
import java.io.File

@Composable
internal fun ModelStudioPage(file: File?, vehicle: Boolean, onInstall: () -> Unit, ui: AppUi? = null, onBack: () -> Unit) {
    var data by remember(file) { mutableStateOf<ModelLibraries?>(null) }
    var note by remember(file) { mutableStateOf(if (file == null) "Install the release ZIP first." else "Loading saved resources…") }
    var query by remember { mutableStateOf("") }
    var expanded by remember { mutableStateOf<Set<String>>(emptySet()) }
    var selected by remember { mutableStateOf<B1StudioTarget?>(null) }
    val target = selected
    if (target != null && ui != null) {
        OriginalMenuPadPage(ui, studioTarget = target) { selected = null }
        return
    }
    LaunchedEffect(file) {
        if (file != null) try {
            data = withContext(Dispatchers.IO) { file.inputStream().use { importModelLibraries(it) } }
            note = if (vehicle) "Select a named vehicle to use the original menu controller. Experimental." else "Select a character model using the original menu controller. Experimental."
        } catch (e: CancellationException) { throw e }
          catch (e: Exception) { note = e.message ?: "Resource import failed" }
    }
    BackHandler(onBack = onBack)
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            PageHeading(if (vehicle) Icons.Outlined.DirectionsCar else Icons.Outlined.Face,
                if (vehicle) "Vehicle Studio" else "Character Studio")
            GhostButton("Back to mods", onBack)
            Text(note, color = Muted, fontSize = 13.sp)
            if (data == null) GhostButton("Install from ZIP", onInstall)
            if (data != null) {
                Text(if (vehicle) "327 vehicle records · 24 classes" else "${data!!.characters.size} character labels", color = Cyan)
                OutlinedTextField(query, { query = it.take(256) }, label = { Text(if (vehicle) "Search vehicle names or classes" else "Search characters") },
                    modifier = Modifier.fillMaxWidth(), singleLine = true, colors = fieldColors())
            }
        }
        if (vehicle) data?.vehicles?.forEach { group ->
            val classMatch = group.name.contains(query.trim(), true)
            val names = group.names.filter { classMatch || it.contains(query.trim(), true) }
            if (classMatch || names.isNotEmpty()) {
                item(key = group.name) {
                    GhostButton("${if (group.name in expanded) "−" else "+"} ${group.name} (${group.count})",
                        { expanded = if (group.name in expanded) expanded - group.name else expanded + group.name })
                }
                if (group.name in expanded || query.isNotBlank()) {
                    items(group.targets.filter { it.name in names }) { entry ->
                        if (ui != null) GhostButton(entry.name, { selected = entry })
                        else Text(entry.name, color = Color.White, fontWeight = FontWeight.Medium)
                    }
                    if (group.count > group.names.size) item {
                        Text("${group.count - group.names.size} names require in-game resolution.", color = Muted, fontSize = 12.sp)
                    }
                }
            }
        } else {
            val targets = data?.characterTargets.orEmpty().filter {
                it.name.contains(query.trim(), true) || it.categoryName.contains(query.trim(), true)
            }
            items(targets, key = { it.ordinal }) { entry ->
                if (ui != null) GhostButton(entry.name, { selected = entry })
                else Text(entry.name, color = Color.White, fontWeight = FontWeight.Medium)
                Text(entry.categoryName, color = Muted, fontSize = 12.sp)
            }
        }
    }
}
