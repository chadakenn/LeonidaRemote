package dev.leonidaremote.ui

import android.net.Network
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Gamepad
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import dev.leonidaremote.AppUi
import dev.leonidaremote.ManagerLan
import dev.leonidaremote.research.MenuPad
import dev.leonidaremote.research.menuPadPacket
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.net.Proxy
import java.util.concurrent.TimeUnit

/** Optional PBS backend: no extra payload is automatically installed or started. */
private class MenuPadConnection(network: Network, host: String) {
    private val client = OkHttpClient.Builder().socketFactory(network.socketFactory)
        .proxy(Proxy.NO_PROXY).followRedirects(false).followSslRedirects(false)
        .retryOnConnectionFailure(false).callTimeout(700, TimeUnit.MILLISECONDS).build()
    private val base = "http://$host:7520"
    private var token: String? = null
    private var seq = 0L
    private fun request(path: String, body: String? = null): String {
        val b = Request.Builder().url(base + path)
        if (body != null) {
            b.header("X-PBS-Input", "1")
            token?.let { b.header("X-PBS-Controller", it) }
            b.post(body.toRequestBody(null))
        }
        return client.newCall(b.build()).execute().use {
            check(it.isSuccessful) { "Controller HTTP ${it.code}" }
            val bytes = it.peekBody(4097).bytes()
            check(bytes.size <= 4096)
            bytes.toString(Charsets.UTF_8)
        }
    }
    fun connect() {
        val status = JSONObject(request("/input/status"))
        check(status.opt("supported") == true && status.opt("connected") == false &&
            status.opt("cleanup_required") == false) { "PBS controller unavailable or already in use" }
        val result = JSONObject(request("/input/connect", "")).getString("token")
        check(Regex("[0-9a-f]{32}").matches(result))
        token = result
    }
    fun send(button: MenuPad?) {
        check(token != null)
        request("/input/state", menuPadPacket(seq, button))
        seq = (seq + 1) and 0xffffffffL
    }
    fun close() {
        try { if (token != null) {
            runCatching { send(null) }
            runCatching { request("/input/disconnect", "") }
        } } finally {
            token = null
            client.connectionPool.evictAll()
        }
    }
}

@Composable
internal fun OriginalMenuPadPage(ui: AppUi, onBack: () -> Unit) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    var consent by remember(ui.host) { mutableStateOf(false) }
    var requested by remember(ui.host) { mutableStateOf(false) }
    var connected by remember(ui.host) { mutableStateOf(false) }
    var running by remember(ui.host) { mutableStateOf(false) }
    var message by remember(ui.host) { mutableStateOf("Start your separately installed PBS controller first.") }
    val queue = remember(ui.host) { Channel<MenuPad>(capacity = 1) }
    val currentUi by rememberUpdatedState(ui)
    val currentConsent by rememberUpdatedState(consent)
    DisposableEffect(owner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
                consent = false; requested = false
            }
        }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }
    BackHandler { if (running) requested = false else onBack() }
    LaunchedEffect(requested, ui.host, ui.hostConfirmed) {
        if (!requested || !ui.hostConfirmed) return@LaunchedEffect
        val host = ui.host
        running = true
        var connection: MenuPadConnection? = null
        try {
            check(currentConsent && ManagerLan.onSubnet(context, host)) { "Connect to your confirmed console on home Wi-Fi" }
            val wifi = ManagerLan.wifi(context) ?: error("Wi-Fi unavailable")
            val session = MenuPadConnection(wifi.network, host)
            connection = session
            message = "Connecting to PBS controller…"
            withContext(Dispatchers.IO) { session.connect() }
            connected = true
            message = "Connected. Watch your TV and use the buttons below. No action result is inferred."
            while (currentConsent && currentUi.hostConfirmed && currentUi.host == host &&
                ManagerLan.wifi(context)?.network == wifi.network && ManagerLan.onSubnet(context, host)) {
                val button = queue.tryReceive().getOrNull()
                withContext(Dispatchers.IO) { session.send(button) }
                if (button != null) {
                    delay(100)
                    withContext(Dispatchers.IO) { session.send(null) }
                }
                delay(60)
            }
        } catch (e: CancellationException) { throw e }
        catch (e: Exception) { message = e.message ?: "Controller disconnected" }
        finally {
            connected = false
            withContext(NonCancellable + Dispatchers.IO) { connection?.close() }
            while (queue.tryReceive().isSuccess) {}
            running = false
            requested = false
        }
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        PageHeading(Icons.Outlined.Gamepad, "Original menu controller")
        GhostButton("Back to mods", { if (running) requested = false else onBack() })
        Section("Optional PBS controller") {
            Text("Operates the original TV menu using controller input, not direct native action commands. Requires a separately running compatible PBS payload on port 7520. No automatic deployment.", color = Muted)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(consent, { consent = it; if (!it) requested = false }, enabled = !running)
                Text("I am in offline story mode", color = Muted)
            }
            Text(message, color = if (connected) Cyan else Muted)
            NeonButton(if (running) "Disconnect" else "Connect controller", {
                requested = !running
            }, enabled = running || (consent && ui.hostConfirmed))
            GhostButton("PBS setup and compatibility", { openExternal(context, "https://github.com/seregonwar/PBS-Payload") })
        }
        Section("Menu buttons") {
            val send: (MenuPad) -> Unit = { if (connected && requested && consent) queue.trySend(it) }
            NeonButton("Open / close menu (R3 + Right)", { send(MenuPad.MENU) }, Modifier.fillMaxWidth(), enabled = connected)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                NeonButton("↑", { send(MenuPad.UP) }, enabled = connected)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NeonButton("←", { send(MenuPad.LEFT) }, Modifier.weight(1f), enabled = connected)
                NeonButton("↓", { send(MenuPad.DOWN) }, Modifier.weight(1f), enabled = connected)
                NeonButton("→", { send(MenuPad.RIGHT) }, Modifier.weight(1f), enabled = connected)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NeonButton("Cross", { send(MenuPad.CROSS) }, Modifier.weight(1f), enabled = connected)
                NeonButton("Circle", { send(MenuPad.CIRCLE) }, Modifier.weight(1f), enabled = connected)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NeonButton("Square", { send(MenuPad.SQUARE) }, Modifier.weight(1f), enabled = connected)
                NeonButton("Triangle", { send(MenuPad.TRIANGLE) }, Modifier.weight(1f), enabled = connected)
            }
            Text("Keep watching the TV. Leaving the page or app releases the session. If input fails, use the physical controller and report the bug.", color = Muted)
        }
    }
}
