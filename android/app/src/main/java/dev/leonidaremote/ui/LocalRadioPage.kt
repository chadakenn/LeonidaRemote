package dev.leonidaremote.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import dev.leonidaremote.AppUi
import dev.leonidaremote.ManagerLan
import dev.leonidaremote.RadioStream
import dev.leonidaremote.research.RadioPcm
import dev.leonidaremote.research.RadioWave
import kotlinx.coroutines.*

@Composable
internal fun LocalRadioPage(ui: AppUi, onBack: () -> Unit) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    var file by remember { mutableStateOf<android.net.Uri?>(null) }
    var requested by remember(ui.host) { mutableStateOf(false) }
    var playing by remember(ui.host) { mutableStateOf(false) }
    var message by remember(ui.host) { mutableStateOf("Select a compatible WAV file from your phone.") }
    val latestUi by rememberUpdatedState(ui)
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (!playing && uri != null) { file = uri; message = "File selected. Ready to stream." }
    }
    DisposableEffect(owner) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_PAUSE) requested = false }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }
    BackHandler { if (playing) requested = false else onBack() }
    LaunchedEffect(requested, ui.host, ui.hostConfirmed) {
        if (!requested || !ui.hostConfirmed) return@LaunchedEffect
        playing = true
        val host = ui.host
        val uri = file
        try {
            check(uri != null && ManagerLan.onSubnet(context,host)) { "Select a file and confirm PS5 on home Wi-Fi" }
            val wifi = ManagerLan.wifi(context) ?: error("Wi-Fi unavailable")
            message = "Opening radio stream…"
            withContext(Dispatchers.IO) {
                val source = context.contentResolver.openInputStream(uri) ?: error("Cannot open file")
                source.use {
                    RadioWave(it).use { wave ->
                        RadioStream(wifi.network,host).use { stream ->
                            stream.start()
                            withContext(Dispatchers.Main) { message = "Sending PCM audio. Check the AirPlay station in-game." }
                            val start = System.nanoTime()
                            var frames = 0L
                            while (true) {
                                ensureActive()
                                check(latestUi.hostConfirmed && latestUi.host == host &&
                                    ManagerLan.wifi(context)?.network == wifi.network) { "Console connection changed" }
                                val pcm = wave.next() ?: break
                                stream.send(pcm)
                                frames += RadioPcm.FRAMES
                                val deadline = start + (frames * 1000000000L / RadioPcm.RATE)
                                val wait = deadline - System.nanoTime()
                                if (wait > 0) delay((wait + 999999) / 1000000)
                                if (wait < -1000000000L) error("Stream timing fell behind")
                            }
                        }
                    }
                }
            }
            message = "File sent. Verify audio on your PS5."
        } catch (e: CancellationException) { message = "Playback stopped."; throw e }
        catch (e: Exception) { message = e.message ?: "Radio failed" }
        finally { playing = false; requested = false }
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        PageHeading(Icons.Outlined.MusicNote, "Local music")
        GhostButton("Back to radio", { if (playing) requested = false else onBack() })
        Section("Native PCM sender · Experimental") {
            Text("Enable the original custom station and select AirPlay in the car. Stop other AirPlay senders first.", color = Muted)
            Text("44.1 kHz stereo 16-bit PCM WAV only. No Spotify capture, metadata, artwork or background playback yet.", color = Muted)
            GhostButton("Choose WAV", { picker.launch(arrayOf("audio/wav","audio/x-wav","audio/*")) }, enabled = !playing)
            NeonButton(if (playing) "Stop" else "Play on LeonidaVI", { requested = !playing },
                modifier = Modifier.fillMaxWidth(), enabled = playing || (ui.hostConfirmed && file != null))
            Text(message, color = Cyan)
            Text("Audio is unencrypted on the trusted local network. No microphone or playback capture is used.", color = Muted)
        }
    }
}
