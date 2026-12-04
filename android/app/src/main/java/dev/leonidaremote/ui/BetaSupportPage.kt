package dev.leonidaremote.ui

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import dev.leonidaremote.AppUi
import dev.leonidaremote.ManagerLan

@Composable
internal fun BetaSupportPage(ui: AppUi, onBack: () -> Unit) {
    val context = LocalContext.current
    var feature by remember { mutableStateOf("") }
    var details by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    BackHandler(onBack = onBack)
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        PageHeading(Icons.Outlined.BugReport, "Beta support")
        GhostButton("Back to mods", onBack)
        Section("Report a bug") {
            Text("Describe what failed. Review the report on GitHub before submitting. No console address, credentials, payloads or logs are attached automatically.", color = Muted)
            OutlinedTextField(feature, { feature = it.take(100) }, label = { Text("Feature / menu") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(details, { details = it.take(1500) }, label = { Text("Steps, expected result, actual result, APK build number") }, minLines = 4, modifier = Modifier.fillMaxWidth())
            NeonButton("Open bug report on GitHub", {
                val title = "[Beta] " + feature.trim()
                val body = "Leonida v0.4b1 / loader 1.7\nAndroid API: " + android.os.Build.VERSION.SDK_INT +
                    "\n\n" + details.trim() + "\n\nReview and remove private information before submitting."
                val url = Uri.parse("https://github.com/chadakenn/LeonidaRemote/issues/new").buildUpon()
                    .appendQueryParameter("title", title).appendQueryParameter("body", body).build().toString()
                if (!openExternal(context, url)) message = "Could not open GitHub."
            }, enabled = feature.isNotBlank() && details.isNotBlank())
            GhostButton("View existing issues", {
                if (!openExternal(context, "https://github.com/chadakenn/LeonidaRemote/issues")) message = "Could not open GitHub."
            })
        }
        Section("Optional original menu controller") {
            Text("PBS-Payload offers a separate browser-based video/controller viewer. It is not bundled, automatically loaded, or verified with Leonida. It may allow manual navigation of the original menu if its controller works on your firmware.", color = Muted)
            GhostButton("PBS project and compatibility", {
                openExternal(context, "https://github.com/seregonwar/PBS-Payload")
            })
            NeonButton("Open existing PBS viewer", {
                if (!ui.hostConfirmed || !ManagerLan.onSubnet(context, ui.host)) message = "Confirm your console on home Wi-Fi first."
                else if (!openExternal(context, "http://" + ui.host + ":7520/")) message = "Could not open viewer."
            }, enabled = ui.hostConfirmed)
            Text("Only open if you already chose to run PBS on your own console. This is not native live action support.", color = Muted)
        }
        if (message.isNotBlank()) Text(message, color = Warn)
    }
}
