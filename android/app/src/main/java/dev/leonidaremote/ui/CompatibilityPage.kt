package dev.leonidaremote.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import dev.leonidaremote.CompatibilityPackTrust
import dev.leonidaremote.CompatibilityPackUpdater
import dev.leonidaremote.CompatibilityPackOffer
import dev.leonidaremote.compatibility.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption

private fun capabilityTitle(id: String): String = when (id) {
    "command.direct" -> "Direct controls"
    "command.live_settings" -> "Live settings"
    "command.god" -> "God Mode"
    "radio.player" -> "Leonida MP3 player"
    "radio.auto_pause" -> "AirPlay playback improvements"
    "vehicle.stance" -> "Vehicle stance"
    "weapon.aimbot" -> "Aimbot"
    "animation.paired" -> "Paired animations"
    "wardrobe.worn_items" -> "Worn wardrobe items"
    "fun.ufo" -> "UFO tools"
    "patches.vi" -> "VI-Patches"
    else -> "Additional feature"
}

/** This screen only browses local resources and manages declarative profiles. */
@Composable
internal fun CompatibilityPage(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val cache = remember { File(context.filesDir, "compatibility-source.local") }
    val store = remember { CompatibilityPackStore(File(context.filesDir, "compatibility-packs"), CompatibilityPackTrust.verifier()) }
    val updater = remember { CompatibilityPackUpdater(store, CompatibilityPackTrust.verifier()) }
    var release by remember { mutableStateOf<VerifiedRelease?>(null) }
    var rows by remember { mutableStateOf<List<UniversalCatalogEntry>>(emptyList()) }
    var resource by remember { mutableStateOf("") }
    var query by remember { mutableStateOf("") }
    var offset by remember { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf("Import an original release to check compatibility and browse its resources offline.") }
    var packNote by remember { mutableStateOf("Built-in compatibility profiles are available offline.") }
    var offer by remember { mutableStateOf<CompatibilityPackOffer?>(null) }
    var rollbackAvailable by remember { mutableStateOf(false) }
    var favoritesOnly by remember { mutableStateOf(false) }
    var showCapabilities by remember { mutableStateOf(false) }
    val favorites = LocalModFavorites.current
    suspend fun restore() {
        val restored = withContext(Dispatchers.IO) {
            val active = runCatching { store.active() }.getOrNull()
            CompatibilityProfiles.useVerifiedPack(active?.profiles.orEmpty())
            packNote = if (active == null) "Built-in compatibility profiles are available offline."
                else "Using verified compatibility pack ${active.version}. Available offline."
            rollbackAvailable = runCatching { store.previous() }.getOrNull() != null
            if (cache.isFile) cache.inputStream().use { UniversalReleaseImporter.read(it) } else null
        }
        release = restored; rows = emptyList(); resource = ""; offset = 0
    }
    LaunchedEffect(Unit) {
        busy = true
        try { restore(); if (release != null) note = "Saved original release verified. Choose a catalog below." }
        catch (_: Exception) { note = "Saved resources could not be verified. Import an original release again." }
        finally { busy = false }
    }
    val importRelease = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null && !busy) {
            busy = true
            scope.launch {
                try {
                    val imported = withContext(Dispatchers.IO) {
                        val temporary = File.createTempFile("compat-import-", ".tmp", context.filesDir)
                        try {
                            context.contentResolver.openInputStream(uri)!!.use { input ->
                                temporary.outputStream().use { it.write(input.readBytesBounded(32*1024*1024)) }
                            }
                            val verified = temporary.inputStream().use { UniversalReleaseImporter.read(it) }
                            // Validate all supported formats before replacing the offline import.
                            verified.profile.resources.forEach { UniversalCatalog.read(verified, it.id) }
                            Files.move(temporary.toPath(), cache.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
                            verified
                        } finally { temporary.delete() }
                    }
                    release = imported; rows = emptyList(); resource = ""; offset = 0
                    note = "${imported.profile.release} verified and saved on this phone. Choose a catalog below."
                } catch (e: kotlinx.coroutines.CancellationException) { throw e }
                catch (e: Exception) { note = "Import rejected: ${e.message}. Previous saved resources were kept." }
                finally { busy = false }
            }
        }
    }
    val importPack = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null && !busy) {
            busy = true
            scope.launch {
                try {
                    withContext(Dispatchers.IO) {
                        val bytes = context.contentResolver.openInputStream(uri)!!.use { it.readBytesBounded(CompatibilityPackVerifier.MAX_PACK_BYTES) }
                        CompatibilityProfiles.useVerifiedPack(store.install(bytes).profiles)
                    }
                    restore(); packNote = "Signed compatibility pack activated."
                } catch (e: kotlinx.coroutines.CancellationException) { throw e }
                catch (_: Exception) { packNote = "Pack could not be verified. Previous compatibility profiles were kept." }
                finally { busy = false }
            }
        }
    }
    BackHandler { if (!busy) onBack() }
    val profile = release?.profile
    val catalogs = profile?.resources?.associate { it.id to it.sha256 }.orEmpty()
    val group = when (resource) { "animations" -> FavoriteGroup.ANIMATION; "objects" -> FavoriteGroup.OBJECT; else -> null }
    val visible = remember(rows, query, favoritesOnly, favorites?.entries, profile, group) {
        val saved = (if (profile != null) favorites?.availableEntries(profile.release, catalogs).orEmpty() else emptyList())
            .filter { it.group == group }.map { it.id }.toHashSet()
        rows.filter { row ->
            (query.isBlank() || (row.label+" "+row.category+" "+row.detail).contains(query.trim(), true)) &&
                (!favoritesOnly || row.id in saved)
        }
    }
    CompositionLocalProvider(LocalFavoriteRelease provides (profile?.release ?: "unknown"), LocalFavoriteCatalogs provides catalogs) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item {
                PageHeading(Icons.Outlined.GridView, "Release compatibility")
                GhostButton("Back to mods", onBack, enabled = !busy)
                Text(note, color = Muted)
                NeonButton(if (busy) "Checking…" else "Import original ZIP or ELF", { importRelease.launch(arrayOf("*/*")) }, enabled = !busy)
                profile?.let { p ->
                    Text("${p.release} · loader ${p.loaderVersion}", color = Cyan)
                    Text(if (p.commandAdapter == "none") "Resource browsing is verified. Remote commands are unavailable for this release."
                        else "Resource browsing is verified. Use the existing studios for v0.4b1 controls; gameplay coverage varies.", color = Muted)
                    GhostButton(if (showCapabilities) "Hide feature availability" else "Show feature availability", { showCapabilities = !showCapabilities })
                    if (showCapabilities) p.capabilities.filter { !it.id.startsWith("catalog.") }.forEach { Text("${capabilityTitle(it.id)} · ${it.status.replace('_',' ')}", color = Muted) }
                    p.resources.forEach { spec ->
                        GhostButton("Browse ${spec.id}", {
                            busy = true
                            scope.launch {
                                try {
                                    rows = withContext(Dispatchers.IO) { UniversalCatalog.read(requireNotNull(release), spec.id) }
                                    resource = spec.id; offset = 0; query = ""; favoritesOnly = false
                                    note = "${rows.size} records in ${spec.id}. Browsing does not send commands."
                                } catch (e: kotlinx.coroutines.CancellationException) { throw e }
                                catch (e: Exception) { rows = emptyList(); note = "Catalog rejected: ${e.message}" }
                                finally { busy = false }
                            }
                        }, enabled = !busy)
                    }
                }
                Text("Compatibility updates", color = Cyan)
                Text(packNote, color = Muted)
                GhostButton("Check GitHub for compatibility packs", {
                    busy = true
                    scope.launch {
                        try { val status = withContext(Dispatchers.IO) { updater.check() }; packNote = status.message; offer = status.offer }
                        finally { busy = false }
                    }
                }, enabled = !busy)
                if (CompatibilityPackTrust.keys.isNotEmpty()) GhostButton("Import signed compatibility pack", { importPack.launch(arrayOf("application/json", "application/octet-stream")) }, enabled = !busy)
                offer?.let { update ->
                    GhostButton("Activate verified pack ${update.version}", {
                        busy = true
                        scope.launch {
                            try {
                                withContext(Dispatchers.IO) { CompatibilityProfiles.useVerifiedPack(updater.activate(update).profiles) }
                                offer = null; restore(); packNote = "Compatibility pack ${update.version} activated."
                            } catch (e: kotlinx.coroutines.CancellationException) { throw e }
                            catch (_: Exception) { packNote = "Activation failed. Previous profiles were kept." }
                            finally { busy = false }
                        }
                    }, enabled = !busy)
                }
                if (rollbackAvailable) GhostButton("Roll back compatibility pack", {
                    busy = true
                    scope.launch {
                        try {
                            withContext(Dispatchers.IO) { CompatibilityProfiles.useVerifiedPack(store.rollback().profiles) }
                            restore(); packNote = "Previous signed compatibility pack restored."
                        } catch (e: kotlinx.coroutines.CancellationException) { throw e }
                        catch (_: Exception) { packNote = "Rollback unavailable; existing profiles retained." }
                        finally { busy = false }
                    }
                }, enabled = !busy)
                if (rows.isNotEmpty()) {
                    OutlinedTextField(query, { query = it.take(256); offset = 0 }, label = { Text("Search catalog") }, modifier = Modifier.fillMaxWidth(), colors = fieldColors())
                    if (group != null) FilterChip(favoritesOnly, { favoritesOnly = !favoritesOnly; offset = 0 }, { Text("Favorites") })
                    Text("${visible.size} matches · ${if (visible.isEmpty()) 0 else offset+1}–${minOf(offset+50,visible.size)}", color = Muted)
                    Row {
                        GhostButton("Previous", { offset = maxOf(0,offset-50) }, enabled = offset > 0)
                        GhostButton("Next", { offset += 50 }, enabled = offset+50 < visible.size)
                    }
                }
            }
            items(visible.drop(offset).take(50), key = { it.id }) { row ->
                Row(Modifier.fillMaxWidth()) {
                    Column(Modifier.weight(1f)) { Text(row.label, color = Cyan); Text(row.category, color = Muted); if (row.detail.isNotBlank()) Text(row.detail, color = Muted) }
                    if (group != null) FavoriteStar(group, row.id, row.label)
                }
            }
        }
    }
}
