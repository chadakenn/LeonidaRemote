package dev.leonidaremote.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import dev.leonidaremote.loader.UploadMode

@Composable
internal fun LeonidaInstallChoice(filename: String, mode: UploadMode, onMode: (UploadMode) -> Unit,
    confirmed: Boolean, onConfirm: (Boolean) -> Unit, enabled: Boolean) {
    Text("Loader storage", color = Cyan)
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        FilterChip(mode == UploadMode.KEEP_BOTH, { onMode(UploadMode.KEEP_BOTH) },
            { Text("Keep both (default)") }, enabled = enabled, colors = chipColors())
        FilterChip(mode == UploadMode.REPLACE, { onMode(UploadMode.REPLACE) },
            { Text("Replace this version") }, enabled = enabled, colors = chipColors())
    }
    Text("Keep both preserves other Leonida versions and their original filenames.", color = Muted)
    if (mode == UploadMode.REPLACE) {
        Text("Replacement overwrites only an existing $filename. Other versions are preserved.", color = Warn)
        CheckRow("I confirm replacing the existing $filename", confirmed, { if (enabled) onConfirm(it) })
    }
}
