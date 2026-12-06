package dev.leonidaremote.ui

import android.content.ClipData
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import dev.leonidaremote.community.CommunityKind
import dev.leonidaremote.community.CommunityPreview
import dev.leonidaremote.community.CommunityRecord
import dev.leonidaremote.community.CommunityStore
import dev.leonidaremote.community.CommunityXml
import dev.leonidaremote.compatibility.readBytesBounded
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import dev.leonidaremote.AppModel
import dev.leonidaremote.AppUi
import dev.leonidaremote.ConsoleConfigFtp
import dev.leonidaremote.ManagerLan
import dev.leonidaremote.community.CommunityTransferStatus

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CommunityStudioPage(
    model: AppModel,
    ui: AppUi,
    onBack: () -> Unit,
    sharedImport: Uri? = null,
    sharedRevision: Long = 0,
    onImportConsumed: () -> Unit = {},
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val store = remember { CommunityStore(File(context.filesDir, "community")) }
    var records by remember { mutableStateOf<List<CommunityRecord>>(emptyList()) }
    var selected by remember { mutableStateOf<CommunityRecord?>(null) }
    var preview by remember { mutableStateOf<CommunityPreview?>(null) }
    var query by rememberSaveable { mutableStateOf("") }
    var kind by rememberSaveable { mutableStateOf<String?>(null) }
    var folderFilter by rememberSaveable { mutableStateOf<String?>(null) }
    var favoritesOnly by rememberSaveable { mutableStateOf(false) }
    var sort by rememberSaveable { mutableStateOf("Name") }
    var category by rememberSaveable { mutableStateOf("") }
    var folder by rememberSaveable { mutableStateOf("") }
    var editName by rememberSaveable { mutableStateOf("") }
    var editAuthor by rememberSaveable { mutableStateOf("") }
    var note by remember { mutableStateOf("Import community XML to keep a private library on this phone.") }
    var busy by remember { mutableStateOf(false) }
    var ready by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var confirmInstall by remember { mutableStateOf(false) }
    var exportBytes by remember { mutableStateOf<ByteArray?>(null) }
    var handledShare by rememberSaveable { mutableStateOf<Long?>(null) }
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
    fun describe(batch: List<CommunityStore.BatchItem>): String {
        val saved = batch.count { it.record != null && !it.duplicate }
        val duplicates = batch.count { it.duplicate }
        val rejected = batch.count { it.error != null }
        return "$saved saved, $duplicates already in the library, $rejected rejected. Rejected files were not stored."
    }
    LaunchedEffect(store) {
        runCatching { reload() }.onSuccess { ready = true }.onFailure { note = "Community index could not be read. Existing files were left in place." }
    }
    val mime = arrayOf("application/xml", "text/xml", "application/octet-stream")
    val import = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null && ready) work {
            val record = withContext(Dispatchers.IO) {
                context.contentResolver.openInputStream(uri)?.use { store.import(it) } ?: error("Cannot open XML")
            }
            reload(); selected = record; category = record.category; folder = record.folder
            editName = record.name; editAuthor = record.author
            preview = withContext(Dispatchers.IO) { store.preview(record.hash) }
            note = "XML validated and saved. Original bytes were kept. The original menu checks game compatibility when it loads the file."
        }
    }
    val importMany = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty() && ready) work {
            val batch = withContext(Dispatchers.IO) {
                val opened = ArrayList<Pair<String, java.io.InputStream>>(uris.size.coerceAtMost(40))
                try {
                    for (uri in uris.take(40)) {
                        val name = uri.lastPathSegment ?: "shared.xml"
                        val stream = context.contentResolver.openInputStream(uri) ?: error("Cannot open XML")
                        val bytes = stream.use { it.readBytesBounded(CommunityXml.MAX_BYTES) }
                        opened += name to bytes.inputStream()
                    }
                    store.importBatch(opened)
                } finally {
                    opened.forEach { (_, stream) -> stream.close() }
                }
            }
            reload()
            note = describe(batch)
        }
    }
    LaunchedEffect(sharedImport, sharedRevision, ready) {
        val uri = sharedImport
        if (uri != null && ready && handledShare != sharedRevision) {
            handledShare = sharedRevision
            onImportConsumed()
            work {
                val result = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.use { store.importDetailed(it) } ?: error("Cannot open shared XML")
                }
                val record = result.record
                reload(); selected = records.singleOrNull { it.hash == record.hash } ?: record
                category = record.category; folder = record.folder; editName = record.name; editAuthor = record.author
                preview = withContext(Dispatchers.IO) { store.preview(record.hash) }
                note = if (result.duplicate) "Shared XML matched a saved file."
                    else "Shared XML validated and saved. Original bytes were kept."
            }
        }
    }
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/xml")) { uri ->
        val bytes = exportBytes; exportBytes = null
        if (uri != null && bytes != null) work {
            withContext(Dispatchers.IO) { context.contentResolver.openOutputStream(uri, "w")?.use { it.write(bytes) } ?: error("Cannot write XML") }
            note = "Original XML exported."
        }
    }
    var backupBytes by remember { mutableStateOf<ByteArray?>(null) }
    val exportBackup = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        val bytes = backupBytes; backupBytes = null
        if (uri != null && bytes != null) work {
            withContext(Dispatchers.IO) { context.contentResolver.openOutputStream(uri, "w")?.use { it.write(bytes) } ?: error("Cannot write backup") }
            note = "Library backup written. It contains your saved XML and local organization."
        }
    }
    val restoreBackup = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null && ready) work {
            val report = withContext(Dispatchers.IO) {
                context.contentResolver.openInputStream(uri)?.use { store.restore(it) } ?: error("Cannot open backup")
            }
            reload()
            note = "Restore merged ${report.added} new files, recognized ${report.duplicates} duplicates, and rejected ${report.rejected}. Existing files were not deleted."
        }
    }
    BackHandler { if (selected != null) { selected = null; preview = null } else onBack() }
    if (confirmDelete) AlertDialog(onDismissRequest = { confirmDelete = false }, title = { Text("Remove local XML?") },
        text = { Text("This removes the saved copy and its local folder, category, and favorite. The original file you imported from is unchanged.") },
        confirmButton = { TextButton(onClick = {
            confirmDelete = false
            val item = selected ?: return@TextButton
            work { withContext(Dispatchers.IO) { store.remove(item.hash) }; selected = null; preview = null; reload(); note = "Local XML removed." }
        }) { Text("Remove") } }, dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } })
    if (confirmInstall) AlertDialog(onDismissRequest = { if (!busy) confirmInstall = false },
        title = { Text("Transfer validated XML to PS5?") },
        text = { Text("The file will be copied to its documented v0.6 folder over your selected private-LAN FTP service and read back for SHA-256 verification. Existing files are preserved; a different file is never replaced. This transfers the file only. Reload its folder in the original XML Community Menu to apply it. FTP is unencrypted.") },
        confirmButton = { TextButton(enabled = !busy, onClick = {
            confirmInstall = false
            val item = selected ?: return@TextButton
            work {
                if (!model.beginConfigTransfer()) error("Another console operation is in progress")
                try {
                    val currentUi = model.ui.value
                    require(currentUi.hostConfirmed && !currentUi.simulator) { "Confirm your PS5 connection in Setup first" }
                    require(currentUi.originalRelease?.profile?.release == "v0.6") { "Import the verified v0.6 original first" }
                    val host = currentUi.host
                    val wifi = ManagerLan.wifi(context) ?: error("Connect to the PS5 Wi-Fi network first")
                    require(ManagerLan.onSubnet(context, host)) { "Confirm the PS5 on your private Wi-Fi subnet" }
                    val content = withContext(Dispatchers.IO) { store.preview(item.hash) }
                    require(content.kind.name == item.kind && content.sha256 == item.hash) { "Saved XML changed; transfer refused" }
                    val result = withContext(Dispatchers.IO) {
                        require(ManagerLan.wifi(context)?.network == wifi.network && ManagerLan.onSubnet(context, host)) {
                            "Wi-Fi changed; reconnect to the confirmed PS5 before transferring"
                        }
                        ConsoleConfigFtp.installCommunity(context, host, 2121, content.bytes, content.sha256, content.kind)
                    }
                    note = when (result.status) {
                        CommunityTransferStatus.INSTALLED -> "Uploaded and verified ${result.path}. Reload ${content.kind.directory} in the original menu to apply it."
                        CommunityTransferStatus.ALREADY_INSTALLED -> "The matching file is already on PS5 at ${result.path}; nothing was changed."
                    }
                } finally { model.endConfigTransfer() }
            }
        }) { Text("Transfer and verify") } },
        dismissButton = { TextButton(onClick = { confirmInstall = false }, enabled = !busy) { Text("Cancel") } })
    val current = selected
    val folders = records.map { it.folder }.filter { it.isNotBlank() }.distinct().sorted()
    val visible = records.filter { (kind == null || it.kind == kind) && (folderFilter == null || it.folder == folderFilter) && (!favoritesOnly || it.favorite) &&
        listOf(it.name, it.author, it.category, it.folder).any { value -> value.contains(query, true) } }.let { rows ->
        when (sort) {
            "Author" -> rows.sortedWith(compareBy({ it.author.lowercase() }, { it.name.lowercase() }))
            "Newest" -> rows.sortedByDescending { it.addedAt }
            "Entries" -> rows.sortedByDescending { it.entries }
            else -> rows.sortedBy { it.name.lowercase() }
        }.sortedByDescending { it.favorite }
    }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            PageHeading(Icons.Outlined.Folder, "Community Studio")
            GhostButton(if (current == null) "Back to mods" else "Back to library", { if (current == null) onBack() else { selected = null; preview = null } }, enabled = !busy)
            Text(if (busy) "Working…" else note, color = Cyan)
            Text("Offline library · original XML preserved · no live game commands", color = Muted)
        }
        if (current != null) {
            item {
                Section(current.name) {
                    Text("${CommunityKind.valueOf(current.kind).title} · ${current.entries} entries", color = Cyan)
                    Text("Author: ${current.author.ifEmpty { "Not supplied" }}", color = Muted)
                    Text("Folder: ${current.folder.ifEmpty { "Library" }} · ${current.category.ifEmpty { "Uncategorized" }}", color = Muted)
                    Text(preview?.summary?.joinToString("\n").orEmpty(), color = Muted)
                    Text("SHA-256 ${current.hash.take(16)}… · original destination /data/leonida/xml/${CommunityKind.valueOf(current.kind).directory}/", color = Muted)
                    Text("After transfer, reload this folder in the original XML Community Menu to apply the file.", color = Muted)
                    Text("Requires the documented ftpsrv FTP service on port 2121 and the same private Wi-Fi network.", color = Muted)
                    Text(if (ui.originalRelease?.profile?.release != "v0.6") "Import your verified v0.6 original to enable its documented XML folders."
                        else if (!ui.hostConfirmed || ui.simulator) "Connect and confirm the PS5 in Setup to transfer files."
                        else "Validated XML · existing files are preserved · manual reload required.", color = Muted)
                    NeonButton("Install to PS5", { confirmInstall = true }, Modifier.fillMaxWidth(),
                        enabled = !busy && !ui.busy && ui.hostConfirmed && !ui.simulator && ui.originalRelease?.profile?.release == "v0.6")
                    OutlinedTextField(folder, { folder = it.take(40) }, label = { Text("Folder") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next), colors = fieldColors(), modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(category, { category = it.take(40) }, label = { Text("Category") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done), colors = fieldColors(), modifier = Modifier.fillMaxWidth())
                    GhostButton("Save organization", { work {
                        withContext(Dispatchers.IO) { store.organize(current.hash, category, current.favorite, folder) }
                        reload(); selected = records.single { it.hash == current.hash }; note = "Folder and category saved on this phone."
                    } }, enabled = !busy)
                    GhostButton(if (current.favorite) "Remove favorite" else "Add favorite", { work {
                        withContext(Dispatchers.IO) { store.organize(current.hash, current.category, !current.favorite, current.folder) }
                        reload(); selected = records.single { it.hash == current.hash }
                    } }, enabled = !busy)
                    if (preview != null && preview?.name != null) {
                        OutlinedTextField(editName, { editName = it.take(31) }, label = { Text("Verified name") }, singleLine = true, colors = fieldColors(), modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(editAuthor, { editAuthor = it.take(31) }, label = { Text("Verified author") }, singleLine = true, colors = fieldColors(), modifier = Modifier.fillMaxWidth())
                        GhostButton("Save metadata as a new file", { work {
                            val created = withContext(Dispatchers.IO) { store.saveMetadata(current.hash, editName, editAuthor) }
                            reload(); selected = records.single { it.hash == created.hash }
                            category = selected?.category.orEmpty(); folder = selected?.folder.orEmpty()
                            preview = withContext(Dispatchers.IO) { store.preview(created.hash) }
                            note = "A new XML file was saved. The original file is still in the library."
                        } }, enabled = !busy)
                    }
                    NeonButton("Export XML", {
                        exportBytes = preview?.bytes?.copyOf()
                        export.launch("Leonida-${current.hash.take(12)}.xml")
                    }, enabled = !busy && preview != null)
                    NeonButton("Share XML", { work {
                        val bytes = withContext(Dispatchers.IO) { store.preview(current.hash).bytes }
                        val file = withContext(Dispatchers.IO) {
                            val dir = File(context.cacheDir, "community-share").also { require(it.isDirectory || it.mkdirs()) }
                            File(dir, "Leonida-${current.hash.take(12)}.xml").also { it.writeBytes(bytes) }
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
                if (!ready) Text("Loading the local library…", color = Muted)
                NeonButton(if (busy) "Validating…" else "Import XML", { import.launch(mime) }, enabled = ready && !busy, modifier = Modifier.fillMaxWidth())
                GhostButton(if (busy) "Validating…" else "Import several XML files", { importMany.launch(mime) }, enabled = ready && !busy)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GhostButton("Backup", {
                        work {
                            backupBytes = withContext(Dispatchers.IO) { ByteArrayOutputStream().also { store.backup(it) }.toByteArray() }
                            exportBackup.launch("LeonidaRemote-community.zip")
                        }
                    }, enabled = ready && !busy)
                    GhostButton("Restore", { restoreBackup.launch(arrayOf("application/zip", "application/octet-stream")) }, enabled = ready && !busy)
                }
                OutlinedTextField(query, { query = it.take(128) }, label = { Text("Search name, author, folder, or category") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), colors = fieldColors(), modifier = Modifier.fillMaxWidth())
                Row {
                    FilterChip(favoritesOnly, { favoritesOnly = !favoritesOnly }, { Text("Favorites") })
                    Spacer(Modifier.width(8.dp))
                    GhostButton("All types", { kind = null; folderFilter = null })
                }
            }
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(CommunityKind.entries) { entry -> FilterChip(kind == entry.name, { kind = if (kind == entry.name) null else entry.name }, { Text(entry.title) }) }
                }
            }
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(listOf("Name", "Author", "Newest", "Entries")) { label ->
                        FilterChip(sort == label, { sort = label }, { Text(label) })
                    }
                    items(folders) { name -> FilterChip(folderFilter == name, { folderFilter = if (folderFilter == name) null else name }, { Text(name) }) }
                }
            }
            items(visible, key = { it.hash }) { record ->
                Section((if (record.favorite) "★ " else "") + record.name) {
                    Text("${CommunityKind.valueOf(record.kind).title} · ${record.entries} entries · ${record.folder.ifEmpty { "Library" }} · ${record.category.ifEmpty { "Uncategorized" }}", color = Muted)
                    Text(record.author.ifEmpty { "No author" }, color = Muted)
                    GhostButton("Preview", { work {
                        preview = withContext(Dispatchers.IO) { store.preview(record.hash) }
                        selected = record; category = record.category; folder = record.folder
                        editName = record.name; editAuthor = record.author
                    } }, enabled = !busy)
                }
            }
            item {
                Text("${visible.size} files shown. Limits match the original: 200 files per folder kind. Validation cannot prove that a model exists in your game. Teleport coordinates stay opaque.", color = Muted)
            }
        }
    }
}
