package dev.leonidaremote.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import dev.leonidaremote.AppModel
import dev.leonidaremote.AppUi
import dev.leonidaremote.CompatibilityPackOffer
import dev.leonidaremote.CompatibilityPackTrust
import dev.leonidaremote.CompatibilityPackUpdater
import dev.leonidaremote.compatibility.CompatibilityPackStore
import dev.leonidaremote.compatibility.CompatibilityPackVerifier
import dev.leonidaremote.compatibility.CompatibilityProfiles
import dev.leonidaremote.compatibility.readBytesBounded
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private fun capabilityTitle(id: String): String = when (id) {
    "command.direct" -> "Direct controls"
    "command.live_settings" -> "Live settings"
    "command.god" -> "God Mode"
    "radio.player" -> "Remote Player playback"
    "player.library" -> "Player MP3 library"
    "radio.auto_pause" -> "AirPlay playback"
    "vehicle.stance" -> "Vehicle stance"
    "weapon.aimbot" -> "Aimbot"
    "animation.paired" -> "Paired animations"
    "wardrobe.worn_items" -> "Worn wardrobe items"
    "fun.ufo" -> "UFO tools"
    "patches.vi" -> "VI-Patches"
    "catalog.vehicle_parts" -> "Vehicle customization catalog"
    else -> dev.leonidaremote.research.V05Setting.entries.firstOrNull { it.feature == id }?.label ?: "Additional feature"
}

/** Data-only maintenance lives in Updates; original imports and gameplay remain in Mods. */
@Composable
internal fun CompatibilityUpdatesSection(model: AppModel, ui: AppUi) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val store = remember { CompatibilityPackStore(File(context.filesDir, "compatibility-packs"), CompatibilityPackTrust.verifier()) }
    val updater = remember { CompatibilityPackUpdater(store, CompatibilityPackTrust.verifier()) }
    var busy by remember { mutableStateOf(false) }
    var cacheNote by remember { mutableStateOf("Built-in support is available offline.") }
    var message by remember { mutableStateOf<String?>(null) }
    var offer by remember { mutableStateOf<CompatibilityPackOffer?>(null) }
    var rollbackAvailable by remember { mutableStateOf(false) }
    var details by remember { mutableStateOf(false) }
    val enabled = !busy && !ui.busy && !ui.discovering

    suspend fun refreshCache() {
        val state = withContext(Dispatchers.IO) {
            val active = runCatching { store.active() }.getOrNull()
            CompatibilityProfiles.useVerifiedPack(active?.profiles.orEmpty())
            val note = if (active == null) "Built-in support is available offline."
                else "Compatibility pack ${active.version} is verified and available offline."
            note to (runCatching { store.previous() }.getOrNull() != null)
        }
        cacheNote = state.first
        rollbackAvailable = state.second
    }

    LaunchedEffect(Unit) { refreshCache() }
    val importPack = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null && enabled) {
            busy = true
            scope.launch {
                try {
                    withContext(Dispatchers.IO) {
                        val input = context.contentResolver.openInputStream(uri) ?: error("Cannot open compatibility pack")
                        val bytes = input.use { it.readBytesBounded(CompatibilityPackVerifier.MAX_PACK_BYTES) }
                        CompatibilityProfiles.useVerifiedPack(store.install(bytes).profiles)
                    }
                    refreshCache()
                    model.refreshOriginalRelease()
                    offer = null
                    message = "Verified compatibility pack activated."
                } catch (e: kotlinx.coroutines.CancellationException) { throw e }
                catch (_: Exception) { message = "The pack could not be verified. Existing support was kept." }
                finally { busy = false }
            }
        }
    }

    Section("Leonida compatibility") {
        val profile = ui.originalRelease?.profile
        Text(profile?.let { "Detected original: Leonida ${it.release}" }
            ?: "Import your original ZIP or ELF in Mods. Its version is recognized automatically.", color = Cyan)
        Text(cacheNote, color = Muted)
        message?.let { Text(it, color = Muted) }
        NeonButton(if (busy) "Checking…" else "Check compatibility updates", {
            busy = true
            scope.launch {
                try {
                    val status = withContext(Dispatchers.IO) { updater.check() }
                    message = status.message
                    offer = status.offer
                } finally { busy = false }
            }
        }, enabled = enabled)
        offer?.let { update ->
            NeonButton("Apply verified pack ${update.version}", {
                busy = true
                scope.launch {
                    try {
                        withContext(Dispatchers.IO) { CompatibilityProfiles.useVerifiedPack(updater.activate(update).profiles) }
                        refreshCache()
                        model.refreshOriginalRelease()
                        offer = null
                        message = "Compatibility pack ${update.version} activated."
                    } catch (e: kotlinx.coroutines.CancellationException) { throw e }
                    catch (_: Exception) { message = "Activation failed. Existing support was kept." }
                    finally { busy = false }
                }
            }, enabled = enabled)
        }
        GhostButton(if (details) "Hide compatibility details" else "Compatibility details", { details = !details })
        if (details) {
            Text("Compatibility updates contain reviewed data only. Original files and executable code are never downloaded in a pack.", color = Muted)
            profile?.let { p ->
                Text("Loader ${p.loaderVersion} · ${p.resources.size} supported resource formats", color = Muted)
                p.capabilities.filter { !it.id.startsWith("catalog.") || it.id == "catalog.vehicle_parts" }.forEach {
                    Text("${capabilityTitle(it.id)} · ${it.status.replace('_', ' ')}", color = Muted)
                }
            }
            if (CompatibilityPackTrust.keys.isNotEmpty()) GhostButton("Import signed pack", {
                importPack.launch(arrayOf("application/json", "application/octet-stream"))
            }, enabled = enabled)
            if (rollbackAvailable) GhostButton("Restore previous pack", {
                busy = true
                scope.launch {
                    try {
                        withContext(Dispatchers.IO) { CompatibilityProfiles.useVerifiedPack(store.rollback().profiles) }
                        refreshCache()
                        model.refreshOriginalRelease()
                        offer = null
                        message = "Previous verified compatibility pack restored."
                    } catch (e: kotlinx.coroutines.CancellationException) { throw e }
                    catch (_: Exception) { message = "The previous pack could not be verified. Existing support was kept." }
                    finally { busy = false }
                }
            }, enabled = enabled)
        }
    }
}
