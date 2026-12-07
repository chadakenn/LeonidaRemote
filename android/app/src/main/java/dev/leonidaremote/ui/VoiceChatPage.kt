package dev.leonidaremote.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import dev.leonidaremote.voice.VoiceMic
import dev.leonidaremote.voice.VoiceSessionAdapter
import kotlinx.coroutines.delay

/** Local mic test only; not an online call or a real WebRTC transport. */
@Composable
internal fun VoiceChatPage() {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val mic = remember(context) { VoiceMic(context) }
    val session = remember(mic) { VoiceSessionAdapter("local-test", "Microphone test", mic) }
    fun hasPermission() = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
    var granted by remember { mutableStateOf(hasPermission()) }
    var foreground by remember(lifecycle) { mutableStateOf(lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) }
    var active by remember { mutableStateOf(false) }
    var muted by remember { mutableStateOf(false) }
    var talking by remember { mutableStateOf(false) }
    var level by remember { mutableStateOf(0f) }
    var note by remember { mutableStateOf("Voice networking is not available yet.") }

    fun releaseTalk() {
        try { session.releaseToTalk() } finally { mic.stopCapture(); talking = false; level = 0f }
    }
    fun disconnect() {
        try { releaseTalk(); session.disconnect() } finally { mic.stopCapture(); active = false; muted = false }
    }
    val requestMic = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        granted = it
        session.setMicAvailable(it)
        if (!it) disconnect()
        note = if (it) "Permission granted. Start the local test when ready." else "Microphone permission denied."
    }
    DisposableEffect(lifecycle, session) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    foreground = true
                    granted = hasPermission()
                    session.setMicAvailable(granted)
                    if (!granted) disconnect()
                }
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> {
                    foreground = false
                    disconnect()
                }
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            try { session.dispose() } finally { mic.stopCapture() }
        }
    }
    LaunchedEffect(talking) {
        while (talking) {
            try { level = mic.level() } catch (_: Exception) {
                disconnect()
                note = "Microphone read failed. Test stopped."
                break
            }
            delay(40)
        }
    }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("ViceOnline Voice", color = MaterialTheme.colorScheme.primary)
            Text("Experimental local microphone test. No voice is sent or recorded to disk.")
            Text(note)
            if (!granted) {
                Button(onClick = { requestMic.launch(Manifest.permission.RECORD_AUDIO) }, enabled = foreground) { Text("Allow microphone") }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = {
                    granted = hasPermission()
                    if (foreground && granted) {
                        session.setMicAvailable(true)
                        active = session.start()
                        muted = session.muted
                        note = "Hold to test the microphone. No other player is connected."
                    }
                }, enabled = foreground && granted && !active) { Text("Start test") }
                Button(onClick = {
                    session.setMuted(!muted)
                    muted = session.muted
                    if (muted) releaseTalk()
                }, enabled = active) { Text(if (muted) "Unmute" else "Mute") }
            }
            val allowed = active && foreground && granted && !muted
            Box(Modifier.fillMaxWidth().height(58.dp).clip(RoundedCornerShape(12.dp))
                .background(if (allowed) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant)
                .pointerInput(allowed, session) {
                    detectTapGestures(onPress = {
                        if (!allowed) return@detectTapGestures
                        try {
                            if (hasPermission() && session.pushToTalk()) {
                                talking = true
                                note = "Microphone active locally."
                            }
                            tryAwaitRelease()
                        } catch (cancelled: kotlinx.coroutines.CancellationException) {
                            throw cancelled
                        } catch (_: Exception) {
                            note = "Unable to open microphone."
                        } finally { releaseTalk() }
                    })
                }, contentAlignment = Alignment.Center) {
                Text(if (talking) "Microphone active" else "Hold to test mic",
                    color = if (allowed) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (talking) Text("Input level: ${(level * 100).toInt()}%")
            Button(onClick = { disconnect(); note = "Local microphone test disconnected." }, enabled = active) { Text("Disconnect") }
        }
    }
}
