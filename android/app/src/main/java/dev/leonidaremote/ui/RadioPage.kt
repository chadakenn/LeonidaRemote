package dev.leonidaremote.ui

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import dev.leonidaremote.RadioCaptureService
import dev.leonidaremote.ManagerLan
import android.content.Intent
import android.net.Uri
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import android.os.Handler
import android.os.Looper
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

internal fun openExternal(context: Context, uri: String): Boolean =
    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(uri))); true }.getOrDefault(false)

@Composable
internal fun RadioPage(ui: dev.leonidaremote.AppUi, onBack: () -> Unit) {
    var local by remember { mutableStateOf(false) }
    var wheel by remember { mutableStateOf<dev.leonidaremote.research.B1RadioWheel?>(null) }
    val wheelSetting=wheel
    if(wheelSetting!=null){DirectCommandPage(ui,radioWheel=wheelSetting){wheel=null};return}
    if (local) { LocalRadioPage(ui) { local = false }; return }
    val context = LocalContext.current
    val capture by RadioCaptureService.status.collectAsState()
    val latestUi by rememberUpdatedState(ui)
    var pendingHost by remember { mutableStateOf<String?>(null) }
    var captureMessage by remember { mutableStateOf("") }
    val projectionPicker = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val host = pendingHost
        pendingHost = null
        val data = result.data
        if (result.resultCode != Activity.RESULT_OK || data == null) captureMessage = "Playback sharing was not approved."
        else if (host == null || !latestUi.hostConfirmed || latestUi.host != host || !ManagerLan.onSubnet(context, host))
            captureMessage = "Confirmed PS5 connection changed."
        else runCatching { RadioCaptureService.start(context, host, result.resultCode, data) }
            .onFailure { captureMessage = it.message ?: "Unable to start playback sharing." }
    }
    fun requestProjection() {
        if (Build.VERSION.SDK_INT < 29) { pendingHost = null; captureMessage = "Requires Android 10 or newer."; return }
        val manager = context.getSystemService(MediaProjectionManager::class.java)
        if (manager == null) { pendingHost = null; captureMessage = "Playback sharing is unavailable."; return }
        runCatching { projectionPicker.launch(manager.createScreenCaptureIntent()) }.onFailure {
            pendingHost = null
            captureMessage = it.message ?: "Could not open Android sharing consent."
        }
    }
    val audioPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed ->
        if (allowed) requestProjection() else { pendingHost = null; captureMessage = "Android audio permission was declined." }
    }
    val startCapture: () -> Unit = {
        captureMessage = ""
        pendingHost = ui.host
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED)
            requestProjection()
        else audioPermission.launch(Manifest.permission.RECORD_AUDIO)
    }
    var scan by remember { mutableIntStateOf(0) }
    var searching by remember { mutableStateOf(false) }
    var found by remember { mutableStateOf(emptySet<String>()) }
    var message by remember { mutableStateOf("Enable the original custom radio station, then look for LeonidaVI.") }
    var senderMessage by remember { mutableStateOf("") }
    BackHandler(onBack = onBack)
    // Discovery only: never connects to, pairs with or starts streaming to any service.
    DisposableEffect(scan) {
        val handler = Handler(Looper.getMainLooper())
        val nsd = context.getSystemService(Context.NSD_SERVICE) as? NsdManager
        val wifi = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
        val lock = runCatching { wifi?.createMulticastLock("leonida-radio")?.apply { setReferenceCounted(false); acquire() } }.getOrNull()
        var disposed = false
        var started = false
        var requested = false
        var stopping = false
        val listener = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(type: String) { handler.post {
                started = true
                if (disposed || stopping) runCatching { nsd?.stopServiceDiscovery(this) }
            } }
            override fun onStartDiscoveryFailed(type: String, code: Int) { handler.post {
                requested = false
                if (!disposed && !stopping) { searching = false; message = "Discovery failed ($code). Try again on home Wi-Fi." }
            } }
            override fun onServiceFound(service: NsdServiceInfo) { handler.post {
                if (!disposed && !stopping && service.serviceName.substringAfterLast('@').equals("LeonidaVI", ignoreCase = true)) {
                    found = found + service.serviceName
                    message = "LeonidaVI advertised on this network. Use Stream phone audio or Play local music to test playback."
                }
            } }
            override fun onServiceLost(service: NsdServiceInfo) { handler.post {
                if (!disposed && !stopping) {
                    found = found - service.serviceName
                    if (found.isEmpty()) message = "Receiver advertisement disappeared."
                }
            } }
            override fun onDiscoveryStopped(type: String) { handler.post { started = false; requested = false; if (!disposed) searching = false } }
            override fun onStopDiscoveryFailed(type: String, code: Int) { handler.post {
                if (!disposed) { searching = false; message = "Could not stop discovery ($code)." }
            } }
        }
        val timeout = Runnable {
            stopping = true
            if (started) runCatching { nsd?.stopServiceDiscovery(listener) }
            if (!disposed) {
                searching = false
                if (found.isEmpty()) message = "No LeonidaVI advertisement found. Check the original station and Wi-Fi."
            }
            if (lock?.isHeld == true) runCatching { lock.release() }
        }
        if (scan > 0 && nsd != null) {
            found = emptySet()
            searching = true
            message = "Looking for the original AirPlay receiver…"
            requested = runCatching {
                nsd.discoverServices("_raop._tcp.", NsdManager.PROTOCOL_DNS_SD, listener)
                true
            }.getOrElse {
                searching = false
                message = "Discovery could not start."
                false
            }
            if (requested) handler.postDelayed(timeout, 7000)
        }
        onDispose {
            disposed = true
            stopping = true
            handler.removeCallbacks(timeout)
            if (started || requested) runCatching { nsd?.stopServiceDiscovery(listener) }
            if (lock?.isHeld == true) runCatching { lock.release() }
        }
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        PageHeading(Icons.Outlined.MusicNote, "Radio")
        GhostButton("Back to mods", onBack)
        NeonButton("Play local music on PS5", { local = true }, Modifier.fillMaxWidth(), enabled = !capture.active && pendingHost == null)
        Section("Stream Android playback · Experimental") {
            Text("Share permitted media audio to the original LeonidaVI station, then switch to your music app. Android asks for sharing consent; no screen frames, microphone audio or saved recording are used.", color = Muted, fontSize = 12.sp)
            NeonButton(if (capture.active) "Stop streaming" else "Stream phone audio", {
                if (capture.active) runCatching { RadioCaptureService.stop(context) }.onFailure { captureMessage = it.message ?: "Could not stop sharing." }
                else startCapture()
            }, Modifier.fillMaxWidth(), enabled = capture.active || (Build.VERSION.SDK_INT >= 29 && ui.hostConfirmed && pendingHost == null))
            Text(capture.message, color = if (capture.active) Cyan else Muted)
            if (captureMessage.isNotBlank()) Text(captureMessage, color = Warn)
            Text("Some music apps block capture; their audio may be silent. Stop sharing here or from the Android notification.", color = Muted, fontSize = 12.sp)
        }
        Section("Android music · experimental") {
            Text("Enable the original custom station directly from your phone, then select it on the vehicle radio wheel.", color = Muted)
            NeonButton("Enable phone music station",{wheel=dev.leonidaremote.research.B1RadioWheel.ENABLE},Modifier.fillMaxWidth(),enabled=ui.hostConfirmed && !capture.active)
            GhostButton("Disable phone music station",{wheel=dev.leonidaremote.research.B1RadioWheel.DISABLE},enabled=ui.hostConfirmed && !capture.active)
            Text(message, color = if (found.isEmpty()) Muted else Cyan)
            NeonButton(if (searching) "Searching…" else "Find LeonidaVI", { scan++ },
                enabled = !searching, modifier = Modifier.fillMaxWidth())
            Text("Receiver discovery does not prove audio compatibility. Use the built-in local player, Android playback sharing, or an external sender as a fallback.", color = Muted, fontSize = 12.sp)
            NeonButton("Open Lampan / get sender", {
                val opened = runCatching {
                    val launch = context.packageManager.getLaunchIntentForPackage("com.egron.lampan")
                    if (launch == null) false else { context.startActivity(launch); true }
                }.getOrDefault(false)
                if (!opened && !openExternal(context, "https://f-droid.org/packages/com.egron.lampan/"))
                    senderMessage = "Open F-Droid and search for Lampan."
            }, Modifier.fillMaxWidth(), enabled = !capture.active)
            GhostButton("AirMusic alternative", {
                if (!openExternal(context, "https://www.airmusic.app/")) senderMessage = "Visit airmusic.app in your browser."
            }, enabled = !capture.active)
            if (senderMessage.isNotEmpty()) Text(senderMessage, color = Warn)
            Text("Choose LeonidaVI in the sender, authorize Android audio capture if prompted, and play permitted audio. Some music apps prohibit capture.", color = Muted, fontSize = 12.sp)
        }
        Text("Google Cast is not supported by this PS5 receiver. No original mod files are modified.", color = Muted, fontSize = 12.sp)
    }
}
