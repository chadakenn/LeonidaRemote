package dev.leonidaremote.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedTextField
import dev.leonidaremote.AppModel
import dev.leonidaremote.PresetStore
import dev.leonidaremote.ConsoleConfigFtp
import dev.leonidaremote.research.ConfigTransfer
import androidx.compose.material3.Text
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.leonidaremote.research.SavedChoice
import dev.leonidaremote.research.SavedSettings
import dev.leonidaremote.research.SavedSettingsSchema
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.charset.CodingErrorAction

@Composable
internal fun SavedSettingsPage(model: AppModel, host: String, hostConfirmed: Boolean, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var config by remember { mutableStateOf(SavedSettings.empty()) }
    var busy by remember { mutableStateOf(false) }
    var dirty by remember { mutableStateOf(false) }
    var confirmExit by remember { mutableStateOf(false) }
    var confirmReset by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("Create a preset or import config.json.") }
    val store = remember(context) { PresetStore(context) }
    var names by remember { mutableStateOf(runCatching { store.names() }.getOrDefault(emptyList())) }
    var presetName by remember { mutableStateOf("") }
    var deleteName by remember { mutableStateOf<String?>(null) }
    var ftpPort by remember { mutableStateOf(1337) }
    var baseline by remember(host, ftpPort, hostConfirmed) { mutableStateOf<ByteArray?>(null) }
    var closedConfirmed by remember(host, ftpPort) { mutableStateOf(false) }
    var confirmSend by remember { mutableStateOf(false) }

    val selectedProfile = model.ui.collectAsState().value.originalRelease?.profile
    val configPath = selectedProfile?.let { dev.leonidaremote.compatibility.ReleasePaths.config(it) }
    androidx.compose.runtime.LaunchedEffect(configPath) { baseline = null; closedConfirmed = false }
    fun readConsole() {
        if (busy || !hostConfirmed || !closedConfirmed || configPath == null) return
        if (!model.beginConfigTransfer()) { message = "Another console operation is in progress."; return }
        busy = true
        baseline = null
        scope.launch {
            try {
                val bytes = withContext(Dispatchers.IO) { ConsoleConfigFtp.read(context, host, ftpPort, requireNotNull(configPath)) }
                config = ConfigTransfer.decode(bytes)
                baseline = bytes
                dirty = false
                message = "Console config read. Edit it or load a saved preset."
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { message = e.message ?: "FTP read failed" }
            finally { busy = false; model.endConfigTransfer() }
        }
    }

    fun sendConsole() {
        val original = baseline ?: return
        if (busy || !hostConfirmed || !closedConfirmed || configPath == null) return
        if (!model.beginConfigTransfer()) { message = "Another console operation is in progress."; return }
        val snapshot = config
        busy = true
        baseline = null
        closedConfirmed = false
        scope.launch {
            try {
                val backup = withContext(Dispatchers.IO) {
                    ConsoleConfigFtp.replace(context, host, ftpPort, original, snapshot, requireNotNull(configPath))
                }
                dirty = false
                message = "Config saved and verified. Backup: $backup. Nothing was applied live."
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { message = e.message ?: "Transfer not confirmed. Check console." }
            finally { busy = false; model.endConfigTransfer() }
        }
    }

    fun back() { if (!busy) { if (dirty) confirmExit = true else onBack() } }
    BackHandler { back() }

    val importFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null && !busy) {
            busy = true
            scope.launch {
                try {
                    val loaded = withContext(Dispatchers.IO) {
                        val input = context.contentResolver.openInputStream(uri) ?: error("Cannot open file")
                        val bytes = input.use {
                            val out = ByteArrayOutputStream()
                            val buf = ByteArray(8192)
                            while (true) {
                                val n = it.read(buf)
                                if (n < 0) break
                                require(out.size() + n <= SavedSettings.MAX_BYTES) { "Config exceeds the editor's size limit" }
                                out.write(buf, 0, n)
                            }
                            out.toByteArray()
                        }
                        val source = Charsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
                            .onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(bytes)).toString()
                        SavedSettings.parse(source)
                    }
                    config = loaded
                    dirty = false
                    message = "Imported. Changes remain on your phone."
                } catch (e: CancellationException) { throw e }
                catch (e: Exception) { message = "Import rejected. Previous draft kept." }
                finally { busy = false }
            }
        }
    }
    val exportFile = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null && !busy) {
            val snapshot = config.export()
            busy = true
            scope.launch {
                try {
                    withContext(Dispatchers.IO) {
                        val out = context.contentResolver.openOutputStream(uri, "wt") ?: error("Cannot open destination")
                        out.use { it.write(snapshot.toByteArray(Charsets.UTF_8)) }
                    }
                    dirty = false
                    message = "Exported. No settings have been sent to the PS5."
                } catch (e: CancellationException) { throw e }
                catch (e: Exception) { message = "Export failed. Your draft is still here." }
                finally { busy = false }
            }
        }
    }
    if (confirmExit) AlertDialog(onDismissRequest = { confirmExit = false },
        title = { Text("Discard unsaved changes?") },
        text = { Text("Export your config first if you want to keep it.") },
        confirmButton = { TextButton(onClick = { confirmExit = false; onBack() }) { Text("Discard") } },
        dismissButton = { TextButton(onClick = { confirmExit = false }) { Text("Keep editing") } })
    if (confirmReset) AlertDialog(onDismissRequest = { confirmReset = false },
        title = { Text("Start a blank preset?") },
        text = { Text("This clears the phone draft only.") },
        confirmButton = { TextButton(onClick = { config = SavedSettings.empty(); dirty = true; confirmReset = false }) { Text("Reset draft") } },
        dismissButton = { TextButton(onClick = { confirmReset = false }) { Text("Cancel") } })

    deleteName?.let { name ->
        AlertDialog(onDismissRequest = { deleteName = null },
            title = { Text("Delete $name?") },
            text = { Text("This only deletes the preset saved on this phone.") },
            confirmButton = { TextButton(onClick = {
                runCatching { store.delete(name); names = store.names() }.onFailure { message = it.message ?: "Delete failed" }
                deleteName = null
            }) { Text("Delete") } },
            dismissButton = { TextButton(onClick = { deleteName = null }) { Text("Cancel") } })
    }
    if (confirmSend) AlertDialog(onDismissRequest = { confirmSend = false },
        title = { Text("Replace console config?") },
        text = { Text("PS5: $host:$ftpPort. The game must be fully closed. A verified backup will be created before replacement. The original menu must load the settings. FTP is unencrypted.") },
        confirmButton = { TextButton(onClick = { confirmSend = false; sendConsole() }) { Text("Save to PS5") } },
        dismissButton = { TextButton(onClick = { confirmSend = false }) { Text("Cancel") } })

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            PageHeading(Icons.Outlined.Settings, "Saved mod settings")
            GhostButton("Back to mods", { back() }, enabled = !busy)
            Text(selectedProfile?.let { "Leonida ${it.release} · loader ${it.loaderVersion}" } ?: "Import a verified original before console transfer", color = Cyan, fontWeight = FontWeight.Bold)
            Text("Edit the mod's documented config file. These controls are a local preset, not live game state. Default omits the key.", color = Muted, fontSize = 13.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                GhostButton("Import JSON", { importFile.launch(arrayOf("application/json", "text/plain", "*/*")) }, enabled = !busy && !dirty)
                NeonButton("Export config.json", { exportFile.launch("config.json") }, enabled = !busy)
            }
            GhostButton("New preset", { confirmReset = true }, enabled = !busy)
            Text(message, color = Cyan, fontSize = 12.sp)
            Text("My presets", color = Purple, fontWeight = FontWeight.Bold)
            OutlinedTextField(presetName, { presetName = it.take(48) }, label = { Text("Preset name") },
                singleLine = true, modifier = Modifier.fillMaxWidth(), enabled = !busy, colors = fieldColors())
            NeonButton("Save preset on phone", {
                runCatching { store.save(presetName, config); names = store.names() }.onSuccess {
                    presetName = ""; dirty = false; message = "Preset saved on this phone."
                }.onFailure { message = it.message ?: "Preset save failed" }
            }, enabled = !busy && presetName.isNotBlank())
            names.forEach { name ->
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    GhostButton("Load $name", {
                        runCatching { store.load(name) }.onSuccess {
                            config = it; dirty = false; message = "Loaded $name on phone."
                        }.onFailure { message = it.message ?: "Preset load failed" }
                    }, enabled = !busy && !dirty)
                    GhostButton("Delete", { deleteName = name }, enabled = !busy)
                }
            }
            Text("Console config (experimental FTP)", color = Purple, fontWeight = FontWeight.Bold)
            Text(if (hostConfirmed) "Selected PS5: $host" else "Confirm your PS5 in Setup first.", color = Muted, fontSize = 12.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(ftpPort == 1337, { ftpPort = 1337 }, { Text("etaHEN 1337") }, enabled = !busy, colors = chipColors())
                FilterChip(ftpPort == 2121, { ftpPort = 2121 }, { Text("ftpsrv 2121") }, enabled = !busy, colors = chipColors())
            }
            CheckRow("I have fully closed the game on PS5", closedConfirmed, { if (!busy) closedConfirmed = it })
            GhostButton("Read config from PS5", { readConsole() }, enabled = !busy && !dirty && hostConfirmed && closedConfirmed)
            NeonButton("Save config to PS5", { confirmSend = true },
                enabled = !busy && hostConfirmed && closedConfirmed && baseline != null)
            Text("Read the existing file first. No automatic writes, deletes, or live commands. Use only a trusted local network.", color = Muted, fontSize = 12.sp)
            if (config.unknownCount > 0) Text("${config.unknownCount} unrecognized keys kept unchanged.", color = Muted, fontSize = 12.sp)
            Text("Edit the console file only with the game closed. Back it up first. Load on start is off by default; the original menu's crash guard remains in control.", color = Warn, fontSize = 12.sp)
        }
        SavedSettingsSchema.rows.groupBy { it.group }.forEach { (group, rows) ->
            item(key = "group:$group") { Text(group, color = Purple, fontWeight = FontWeight.Bold) }
            rows.forEach { row ->
                item(key = row.key) {
                    Column(Modifier.fillMaxWidth()) {
                        Text(row.label, color = Color.White)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            SavedChoice.entries.forEach { choice ->
                                FilterChip(selected = config.choice(row.key) == choice,
                                    onClick = { config = config.withChoice(row.key, choice); dirty = true },
                                    label = { Text(when(choice) { SavedChoice.DEFAULT -> "Default"; SavedChoice.ON -> "On"; SavedChoice.OFF -> "Off" }) },
                                    enabled = !busy, colors = chipColors())
                            }
                        }
                    }
                }
            }
        }
    }
}
