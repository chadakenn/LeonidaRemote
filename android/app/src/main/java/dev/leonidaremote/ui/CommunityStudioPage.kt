package dev.leonidaremote.ui

import android.content.ClipData
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import dev.leonidaremote.community.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@Composable
internal fun CommunityStudioPage(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val store = remember { CommunityStore(File(context.filesDir, "community")) }
    var records by remember { mutableStateOf<List<CommunityRecord>>(emptyList()) }
    var selected by remember { mutableStateOf<CommunityRecord?>(null) }
    var preview by remember { mutableStateOf<CommunityPreview?>(null) }
    var query by rememberSaveable { mutableStateOf("") }
    var kind by rememberSaveable { mutableStateOf<String?>(null) }
    var favoritesOnly by rememberSaveable { mutableStateOf(false) }
    var category by rememberSaveable { mutableStateOf("") }
    var note by remember { mutableStateOf("Import community XML to keep a private library on this phone.") }
    var busy by remember { mutableStateOf(false) }
    var ready by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var exportBytes by remember { mutableStateOf<ByteArray?>(null) }
    suspend fun reload() { records = withContext(Dispatchers.IO) { store.records() } }
    fun work(action: suspend () -> Unit) {
        if (busy) return
        busy = true
        scope.launch {
            try { action() } catch (e: kotlinx.coroutines.CancellationException) { throw e }
            catch (e: Exception) { note = e.message ?: "File operation failed" }
            finally { busy = false }
        }
    }
    LaunchedEffect(store) {
        runCatching { reload() }.onSuccess { ready = true }.onFailure { note = "Community index could not be read. Existing files preserved." }
    }
    val import = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null && ready) work {
            val record = withContext(Dispatchers.IO) {
                context.contentResolver.openInputStream(uri)?.use { store.import(it) } ?: error("Cannot open XML")
            }
            reload(); selected = record; category = record.category
            preview = withContext(Dispatchers.IO) { store.preview(record.hash) }
            note = if (record.kind == CommunityKind.TELEPORT.name) "Secure XML saved for metadata management. Teleport coordinates and original-menu acceptance are unverified."
                else "XML validated and saved. Game model compatibility is checked by the original menu when loaded."
        }
    }
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/xml")) { uri ->
        val bytes = exportBytes; exportBytes = null
        if (uri != null && bytes != null) work {
            withContext(Dispatchers.IO) { context.contentResolver.openOutputStream(uri, "w")?.use { it.write(bytes) } ?: error("Cannot write XML") }
            note = "Original XML exported."
        }
    }
    BackHandler { if (selected != null) { selected = null; preview = null } else onBack() }
    if (confirmDelete) AlertDialog(onDismissRequest = { confirmDelete = false }, title = { Text("Remove local XML?") },
        text = { Text("This removes the saved copy and its local category and favorite.") },
        confirmButton = { TextButton(onClick = {
            confirmDelete = false
            val item = selected ?: return@TextButton
            work { withContext(Dispatchers.IO) { store.remove(item.hash) }; selected = null; preview = null; reload(); note = "Local XML removed." }
        }) { Text("Remove") } }, dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } })
    val current = selected
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            PageHeading(Icons.Outlined.Folder, "Community Studio")
            GhostButton(if (current == null) "Back to mods" else "Back to library", { if (current == null) onBack() else { selected = null; preview = null } }, enabled = !busy)
            Text(note, color = Cyan)
            Text("Offline library · original XML preserved · no live game commands", color = Muted)
        }
        if (current != null) {
            item {
                Section(current.name) {
                    Text("${CommunityKind.valueOf(current.kind).title} · ${current.entries} entries", color = Cyan)
                    Text("Author: ${current.author.ifEmpty { "Not supplied" }}", color = Muted)
                    Text(preview?.summary?.joinToString("\n").orEmpty(), color = Muted)
                    Text("Original destination: /data/leonida/xml/${CommunityKind.valueOf(current.kind).directory}/", color = Muted)
                    Text("Share the XML privately, copy it to that folder using your trusted FTP setup, then choose Reload folder in the original XML Community Menu. Exporting does not spawn or apply anything.", color = Muted)
                    OutlinedTextField(category, { category = it.take(40) }, label = { Text("Local category") }, colors = fieldColors(), modifier = Modifier.fillMaxWidth())
                    GhostButton("Save category", { work {
                        withContext(Dispatchers.IO) { store.organize(current.hash, category, current.favorite) }
                        reload(); selected = records.single { it.hash == current.hash }; note = "Category saved on this phone."
                    } }, enabled = !busy)
                    GhostButton(if (current.favorite) "Remove favorite" else "Add favorite", { work {
                        withContext(Dispatchers.IO) { store.organize(current.hash, current.category, !current.favorite) }
                        reload(); selected = records.single { it.hash == current.hash }
                    } }, enabled = !busy)
                    NeonButton("Export XML", {
                        exportBytes = preview?.bytes?.copyOf()
                        export.launch("Leonida-${current.hash.take(12)}.xml")
                    }, enabled = !busy && preview != null)
                    NeonButton("Share XML", { work {
                        val p = withContext(Dispatchers.IO) { store.preview(current.hash) }
                        val file = withContext(Dispatchers.IO) {
                            val dir = File(context.cacheDir, "community-share").also { require(it.isDirectory || it.mkdirs()) }
                            File(dir, "Leonida-${current.hash.take(12)}.xml").also { it.writeBytes(p.bytes) }
                        }
                        val uri = FileProvider.getUriForFile(context, "${context.packageName}.community", file)
                        context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("application/xml")
                            .putExtra(Intent.EXTRA_STREAM, uri).apply { clipData = ClipData.newRawUri("Community XML", uri) }
                            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), "Share community XML"))
                    } }, enabled = !busy && preview != null)
                    GhostButton("Remove local copy", { confirmDelete = true }, enabled = !busy)
                }
            }
        } else {
            item {
                NeonButton(if (busy) "Validating…" else "Import XML", { import.launch(arrayOf("application/xml", "text/xml", "application/octet-stream")) }, enabled = ready && !busy)
                OutlinedTextField(query, { query = it.take(128) }, label = { Text("Search name, author or category") }, colors = fieldColors(), modifier = Modifier.fillMaxWidth())
                Row { FilterChip(favoritesOnly, { favoritesOnly = !favoritesOnly }, { Text("Favorites") }); Spacer(Modifier.width(8.dp)); GhostButton("All types", { kind = null }) }
            }
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(CommunityKind.entries) { k -> FilterChip(kind == k.name, { kind = if (kind == k.name) null else k.name }, { Text(k.title) }) }
                }
            }
            items(records.filter { (kind == null || it.kind == kind) && (!favoritesOnly || it.favorite) &&
                listOf(it.name, it.author, it.category).any { value -> value.contains(query, true) } }, key = { it.hash }) { record ->
                Section((if (record.favorite) "★ " else "") + record.name) {
                    Text("${CommunityKind.valueOf(record.kind).title} · ${record.entries} entries · ${record.category.ifEmpty { "Uncategorized" }}", color = Muted)
                    GhostButton("Preview", { work {
                        preview = withContext(Dispatchers.IO) { store.preview(record.hash) }
                        selected = record; category = record.category
                    } }, enabled = !busy)
                }
            }
            item {
                Section("Teleport locations") { Text("Version-2 Location names and authors can be organized and shared. Coordinates remain opaque until the full original schema is verified. No teleport command is available.", color = Muted) }
                Text("Limits match the original: 200 files per folder; 64 KiB for outfits, garage and favorites; 384 KiB for Spooner. XML validation cannot prove that a model exists in your game.", color = Muted)
            }
        }
    }
}
