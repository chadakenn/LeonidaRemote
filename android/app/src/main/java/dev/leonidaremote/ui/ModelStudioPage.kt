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
import dev.leonidaremote.ManagerLan
import dev.leonidaremote.research.MenuDiagnostics
import dev.leonidaremote.research.SocketPipe
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.launch
import dev.leonidaremote.research.importModelLibraries
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withContext
import java.io.File

@Composable
internal fun ModelStudioPage(file: File?, vehicle: Boolean, onInstall: () -> Unit, ui: AppUi? = null, guard:Boolean=false, spawnPed:Boolean=false, onBack: () -> Unit) {
    val favoriteGroup = if (vehicle) FavoriteGroup.VEHICLE else if (guard) FavoriteGroup.GUARD_MODEL else if (spawnPed) FavoriteGroup.PED else FavoriteGroup.CHARACTER
    val focus = LocalFavoriteFocus.current?.takeIf { it.group == favoriteGroup }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var resolved by remember(ui?.host) { mutableStateOf<Map<Int, String>>(emptyMap()) }
    var resolving by remember { mutableStateOf(false) }
    var data by remember(file) { mutableStateOf<ModelLibraries?>(null) }
    var note by remember(file) { mutableStateOf(if (file == null) "Install the release ZIP first." else "Loading saved resources…") }
    var query by remember { mutableStateOf("") }
    var expanded by remember { mutableStateOf<Set<String>>(emptySet()) }
    val commands = rememberStudioCommand(ui, guard=guard, spawnPed=spawnPed)
    val canSend = ui?.hostConfirmed == true && !ui.busy && !ui.discovering && !ui.simulator && !commands.busy
    val verb = if(vehicle || spawnPed) "Spawn" else if(guard) "Set guard model" else "Change model"
    LaunchedEffect(file) {
        if (file != null) try {
            data = withContext(Dispatchers.IO) { file.inputStream().use { importModelLibraries(it) } }
            note = if (vehicle) "All 327 records are selectable. 286 hash-matched model keys supplement the original 41 labels. All 327 entries have searchable names or model identifiers. Optional cached console names supplement the model identifiers." else if(guard) "Select the model for future bodyguards. This does not change the player model." else if(spawnPed) "Spawn the selected model in the world without replacing your character." else "Select a character model for direct execution. Experimental; no PBS required."
        } catch (e: CancellationException) { throw e }
          catch (e: Exception) { note = e.message ?: "Resource import failed" }
    }
    BackHandler { if(!commands.busy) onBack() }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            PageHeading(if (vehicle) Icons.Outlined.DirectionsCar else Icons.Outlined.Face,
                if (vehicle) "Vehicle Studio" else if(guard) "Bodyguard Model Studio" else if(spawnPed) "Spawn Peds & Animals" else "Character Studio")
            GhostButton(if (focus != null) "Back to favorites" else "Back to mods", onBack, enabled = !commands.busy)
            if(commands.message.isNotBlank()) Text(commands.message,color=Cyan,fontSize=12.sp)
            Text(note, color = Muted, fontSize = 13.sp)
            if (data == null) GhostButton("Install from ZIP", onInstall)
            if (vehicle && ui != null) GhostButton(if (resolving) "Resolving…" else "Read cached vehicle names", {
                val host = ui.host
                resolving = true
                scope.launch {
                    try {
                        check(ui.hostConfirmed && ManagerLan.onSubnet(context, host)) { "Confirm your PS5 on home Wi-Fi first." }
                        val wifi = ManagerLan.wifi(context) ?: error("Wi-Fi unavailable")
                        resolved = withContext(Dispatchers.IO) {
                            SocketPipe(host, timeoutMs = 4000, socket = wifi.network.socketFactory.createSocket()).use { MenuDiagnostics(it).readB1VehicleNames() }
                        }
                        note = "Read ${resolved.size} cached vehicle names. Original model identifiers remain searchable."
                    } catch (e: CancellationException) { throw e }
                    catch (e: Exception) { note = e.message ?: "Name lookup failed" }
                    finally { resolving = false }
                }
            }, enabled = ui.hostConfirmed && !resolving)
            if (data != null) {
                Text(if (vehicle) "327 vehicle records · 24 classes" else "${data!!.characters.size} character labels", color = Cyan)
                OutlinedTextField(query, { query = it.take(256) }, label = { Text(if (vehicle) "Search names, model identifiers, hashes or classes" else "Search characters") },
                    modifier = Modifier.fillMaxWidth(), singleLine = true, colors = fieldColors())
            }
        }
        if (vehicle) data?.vehicles?.forEach { group ->
            val classMatch = group.name.contains(query.trim(), true)
            val search = query.trim()
            val targets = group.targets.filter { entry ->
                (focus == null || focus.id == entry.ordinal.toString()) && (classMatch || entry.name.contains(search, true) ||
                    resolved[entry.ordinal]?.contains(search, true) == true ||
                    entry.modelHash?.let { "0x%08X".format(it).contains(search, true) } == true)
            }.map { entry ->
                val cached = resolved[entry.ordinal]
                if (!cached.isNullOrBlank() && !cached.equals(entry.name, true))
                    entry.copy(name = "$cached · ${entry.name}")
                else entry
            }
            if ((focus == null && classMatch) || targets.isNotEmpty()) {
                item(key = group.name) {
                    GhostButton("${if (group.name in expanded) "−" else "+"} ${group.name} (${group.count})",
                        { expanded = if (group.name in expanded) expanded - group.name else expanded + group.name })
                }
                if (focus != null || group.name in expanded || query.isNotBlank()) {
                    items(targets, key = { it.ordinal }) { entry ->
                        if (ui != null) {
                            FavoriteActionRow(favoriteGroup, entry.ordinal.toString(), entry.name, { commands.submit(entry) }, enabled=canSend, buttonLabel=if(commands.activeOrdinal==entry.ordinal) "Sending…" else "$verb · ${entry.name}")
                            if(commands.lastOrdinal==entry.ordinal && commands.message.isNotBlank()) Text(commands.message,color=Muted,fontSize=12.sp)
                        }
                        else Text(entry.name, color = Color.White, fontWeight = FontWeight.Medium)
                    }

                }
            }
        } else {
            val targets = data?.characterTargets.orEmpty().filter {
                (focus == null || focus.id == it.ordinal.toString()) && (it.name.contains(query.trim(), true) || it.categoryName.contains(query.trim(), true))
            }
            items(targets, key = { it.ordinal }) { entry ->
                if (ui != null) {
                            FavoriteActionRow(favoriteGroup, entry.ordinal.toString(), entry.name, { commands.submit(entry) }, enabled=canSend, buttonLabel=if(commands.activeOrdinal==entry.ordinal) "Sending…" else "$verb · ${entry.name}")
                            if(commands.lastOrdinal==entry.ordinal && commands.message.isNotBlank()) Text(commands.message,color=Muted,fontSize=12.sp)
                        }
                else Text(entry.name, color = Color.White, fontWeight = FontWeight.Medium)
                Text(entry.categoryName, color = Muted, fontSize = 12.sp)
            }
        }
    }
}
