package dev.leonidaremote.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.leonidaremote.AppModel
import dev.leonidaremote.AppUi
import dev.leonidaremote.Tab
import dev.leonidaremote.loader.UploadMode

@Composable
internal fun ReleaseInstallerPage(model: AppModel, ui: AppUi) {
    var language by remember(ui.releaseVersion, ui.releaseReady, ui.host) { mutableStateOf(false) }
    var closed by remember(ui.releaseVersion, ui.releaseReady, ui.host) { mutableStateOf(false) }
    var port by remember { mutableIntStateOf(1337) }
    var storageMode by remember(ui.releaseVersion, ui.releaseReady, ui.host) { mutableStateOf(UploadMode.KEEP_BOTH) }
    var replaceConfirmed by remember(ui.releaseVersion, ui.releaseReady, ui.host) { mutableStateOf(false) }
    var showIgnored by remember { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let(model::inspectReleaseZip)
    }
    BackHandler { if (!ui.busy) model.closeReleaseInstaller() }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        PageHeading(Icons.Outlined.Download, "Install Leonida")
        GhostButton("Back to payloads", model::closeReleaseInstaller, enabled = !ui.busy)
        Text(ui.releaseVersion?.let { "Leonida $it / Loader ${ui.releaseLoaderVersion}" } ?: "Choose your original Leonida release ZIP", color = Cyan)
        NeonButton("Choose release ZIP", { picker.launch(arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream", "*/*")) }, enabled = !ui.busy)
        Text(ui.releaseMessage, color = Cyan, fontSize = 13.sp)
        if (ui.releaseReady) {
            Text("${ui.releaseFilename} / SHA-256 verified / Store in Payload Manager", color = Muted)
            Text(if (ui.releaseHasLanguage) "Language template · Verified · Optional" else "No language template included", color = Muted)
            if (ui.releaseIgnored.isNotEmpty()) {
                GhostButton(if (showIgnored) "Hide skipped files" else "Show skipped files (${ui.releaseIgnored.size})", { showIgnored = !showIgnored })
                if (showIgnored) ui.releaseIgnored.forEach { Text(it, color = Muted, fontSize = 12.sp) }
            }
            Text("Other payloads and documentation are not installed. Existing config and crash guard are untouched.", color = Muted, fontSize = 12.sp)
            if (ui.releaseHasLanguage) {
                CheckRow("Install language template if missing", language, { if (!ui.busy) language = it })
                if (language) {
                    Text("English users do not need this. Existing translations are kept. FTP must be running on your private network.", color = Muted, fontSize = 12.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(port == 1337, { port = 1337; closed = false }, { Text("etaHEN 1337") }, enabled = !ui.busy, colors = chipColors())
                        FilterChip(port == 2121, { port = 2121; closed = false }, { Text("ftpsrv 2121") }, enabled = !ui.busy, colors = chipColors())
                    }
                    CheckRow("Game fully closed; no other config editor running", closed, { if (!ui.busy) closed = it })
                }
            }
            LeonidaInstallChoice(ui.releaseFilename.orEmpty(), storageMode, { storageMode = it; replaceConfirmed = false },
                replaceConfirmed, { replaceConfirmed = it }, !ui.busy)
            Text(if (ui.hostConfirmed) "Destination: ${ui.host}" else "Connect your PS5 before installation.", color = Muted)
            if (!ui.hostConfirmed) GhostButton("Connection setup", { model.setTab(Tab.SETUP) }, enabled = !ui.busy)
            NeonButton(if (ui.busy) "Working…" else "Install to PS5", {
                model.installReleaseZip(language, port, closed, storageMode, replaceConfirmed)
                replaceConfirmed = false
                closed = false
            }, modifier = Modifier.fillMaxWidth(), enabled = !ui.busy && ui.hostConfirmed && !ui.simulator && (!language || closed) && (storageMode != UploadMode.REPLACE || replaceConfirmed))
            Text("Storage only. Return to Dashboard for normal story-mode startup. No payload is launched by this installer.", color = Muted, fontSize = 12.sp)
        }
    }
}
