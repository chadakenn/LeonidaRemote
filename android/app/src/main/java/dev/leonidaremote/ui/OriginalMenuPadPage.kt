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
import dev.leonidaremote.research.B1OutfitSnapshot
import dev.leonidaremote.research.outfitMenuRoute
import dev.leonidaremote.research.B1MenuStep
import dev.leonidaremote.research.B1MenuCursor
import dev.leonidaremote.research.B1AnimationNode
import dev.leonidaremote.research.B1AnimationClip
import dev.leonidaremote.research.B1ClipSnapshot
import dev.leonidaremote.research.DiagnosticException
import dev.leonidaremote.research.validB1AnimationRoute
import dev.leonidaremote.research.animationMenuRoute
import dev.leonidaremote.research.B1StudioTarget
import dev.leonidaremote.research.categoryRoute
import dev.leonidaremote.research.categoryPage
import dev.leonidaremote.research.categoryIndex
import dev.leonidaremote.research.cursorProgress
import dev.leonidaremote.research.b1StudioMoveConfirmed
import dev.leonidaremote.research.validB1ControlRoute
import dev.leonidaremote.research.b1MoveConfirmed
import dev.leonidaremote.research.MenuDiagnostics
import dev.leonidaremote.research.SocketPipe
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
internal fun OriginalMenuPadPage(ui: AppUi, actionRoute: List<B1MenuStep> = emptyList(), studioTarget: B1StudioTarget? = null, animationTarget: List<B1AnimationNode> = emptyList(), outfitMode: Boolean = false, onBack: () -> Unit) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    var consent by remember(ui.host) { mutableStateOf(false) }
    var requested by remember(ui.host) { mutableStateOf(false) }
    var connected by remember(ui.host) { mutableStateOf(false) }
    var running by remember(ui.host) { mutableStateOf(false) }
    var message by remember(ui.host) { mutableStateOf("Start your separately installed PBS controller first.") }
    val queue = remember(ui.host) { Channel<MenuPad>(capacity = 1) }
    var wardrobe by remember(ui.host) { mutableStateOf<B1OutfitSnapshot?>(null) }
    var wardrobeRow by remember(ui.host) { mutableStateOf(0) }
    var wardrobeOffset by remember(ui.host) { mutableStateOf(0) }
    var targetRequest by remember(ui.host) { mutableStateOf(0) }
    var clips by remember(ui.host, animationTarget) { mutableStateOf<B1ClipSnapshot?>(null) }
    var chosenClip by remember(ui.host, animationTarget) { mutableStateOf<B1AnimationClip?>(null) }
    val currentUi by rememberUpdatedState(ui)
    val currentRequested by rememberUpdatedState(requested)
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
            suspend fun stillAllowed() {
                currentCoroutineContext().ensureActive()
                check(currentRequested && currentConsent && currentUi.hostConfirmed && currentUi.host == host &&
                    ManagerLan.wifi(context)?.network == wifi.network && ManagerLan.onSubnet(context, host)) {
                    "Console connection or consent changed"
                }
            }
            suspend fun pulse(button: MenuPad) {
                stillAllowed()
                withContext(Dispatchers.IO) { session.send(button) }
                delay(100)
                withContext(Dispatchers.IO) { session.send(null) }
                delay(130)
            }
            suspend fun performTarget(operation: Int) {
                check(outfitMode || studioTarget != null || validB1ControlRoute(actionRoute) || validB1AnimationRoute(animationTarget))
                while (queue.tryReceive().isSuccess) {}
                stillAllowed()
                val pipe = withContext(Dispatchers.IO) {
                    SocketPipe(host, timeoutMs = 1500, socket = wifi.network.socketFactory.createSocket())
                }
                try {
                    val diagnostics = MenuDiagnostics(pipe)
                    suspend fun read(): B1MenuCursor {
                        stillAllowed()
                        withContext(Dispatchers.IO) { session.send(null) }
                        return withContext(Dispatchers.IO) { diagnostics.readB1MenuCursor() }
                    }
                    suspend fun confirm(step: B1MenuStep): B1MenuCursor {
                        stillAllowed()
                        withContext(Dispatchers.IO) { session.send(null) }
                        return withContext(Dispatchers.IO) { diagnostics.confirmB1MenuSelection(step) }
                    }
                    if (outfitMode) {
                        suspend fun snapshot(): B1OutfitSnapshot {
                            stillAllowed()
                            withContext(Dispatchers.IO) { session.send(null) }
                            return withContext(Dispatchers.IO) { diagnostics.readB1OutfitSnapshot() }
                        }
                        suspend fun moveTo(start: B1MenuCursor, index: Int, observe: suspend () -> B1MenuCursor): B1MenuCursor {
                            var cursor=start
                            var moves=0
                            while(cursor.index!=index) {
                                check(++moves<=3000)
                                val before=cursor
                                pulse(if(before.index<index) MenuPad.DOWN else MenuPad.UP)
                                cursor=observe()
                                check(cursorProgress(before,cursor,before.page,index)) { "Unexpected wardrobe cursor movement" }
                            }
                            return cursor
                        }
                        when(operation) {
                            4 -> {
                                var cursor=read()
                                val route=outfitMenuRoute()
                                val start=route.indexOfFirst { it.page==cursor.page }
                                check(start>=0) { "Return to the original main menu first" }
                                val identity=cursor.identity
                                for(step in route.drop(start)) {
                                    check(cursor.identity==identity && cursor.page==step.page)
                                    moveTo(cursor,step.index) { read() }
                                    check(confirm(step).identity==identity)
                                    pulse(MenuPad.CROSS)
                                    cursor=read()
                                    check(cursor.identity==identity && cursor.page==step.submenu)
                                }
                                wardrobe=snapshot()
                                wardrobeOffset=0
                                message="Wardrobe loaded"
                            }
                            5 -> { wardrobe=snapshot(); wardrobeOffset=0; message="Wardrobe list loaded" }
                            6,7,8 -> {
                                val prior=wardrobe ?: error("Refresh wardrobe first")
                                val row=prior.rows.singleOrNull { it.index==wardrobeRow } ?: error("Select a wardrobe row first")
                                suspend fun checked(): B1MenuCursor {
                                    val fresh=snapshot()
                                    check(fresh.cursor.identity==prior.cursor.identity && fresh.cursor.page==prior.cursor.page &&
                                        fresh.identityFields==prior.identityFields && fresh.rows==prior.rows) { "Wardrobe list changed. Refresh first." }
                                    return fresh.cursor
                                }
                                moveTo(checked(),row.index) { checked() }
                                check(checked().index==row.index)
                                check(operation==6 || row.button==MenuPad.RIGHT) { "This wardrobe row is not adjustable" }
                                pulse(if(operation==7) MenuPad.LEFT else if(operation==8) MenuPad.RIGHT else row.button)
                                wardrobe=null
                                message="Input sent. Verify on TV and refresh the current list."
                                try { wardrobe=snapshot(); if(wardrobe?.cursor?.page!=prior.cursor.page) wardrobeOffset=0 } catch (_: DiagnosticException) {}
                            }
                            else -> error("Unsupported wardrobe operation")
                        }
                        return
                    }
                    if (animationTarget.isNotEmpty()) {
                        check(validB1AnimationRoute(animationTarget))
                        val dictionary = animationTarget.last()
                        val initial = read()
                        val identity = initial.identity
                        suspend fun <T> awaitOriginal(block: () -> T): T {
                            var failure: DiagnosticException? = null
                            repeat(25) {
                                stillAllowed()
                                withContext(Dispatchers.IO) { session.send(null) }
                                try { return withContext(Dispatchers.IO) { block() } }
                                catch (e: DiagnosticException) { failure = e }
                                delay(200)
                            }
                            throw failure ?: error("Original animation list did not become ready")
                        }
                        suspend fun clipList(): B1ClipSnapshot =
                            awaitOriginal { diagnostics.readB1AnimationClips(dictionary) }.also {
                                check(it.cursor.identity == identity) { "Foreground session changed" }
                            }
                        suspend fun moveTo(start: B1MenuCursor, index: Int, observe: suspend () -> B1MenuCursor): B1MenuCursor {
                            var cursor = start
                            var moves = 0
                            while (cursor.index != index) {
                                stillAllowed()
                                check(++moves <= 2600) { "Animation navigation limit reached" }
                                val before = cursor
                                pulse(if (before.index < index) MenuPad.DOWN else MenuPad.UP)
                                cursor = observe()
                                check(cursorProgress(before,cursor,before.page,index)) { "Unexpected animation cursor movement" }
                            }
                            return cursor
                        }
                        if (operation == 3) {
                            val chosen = chosenClip ?: error("Choose a clip first")
                            val previous = clips ?: error("Load the clip list first")
                            var current = clipList()
                            check(current.cursor.identity == previous.cursor.identity && current.clips == previous.clips)
                            moveTo(current.cursor,chosen.index) {
                                current = clipList()
                                check(current.clips == previous.clips) { "Animation clips changed" }
                                current.cursor
                            }
                            current = clipList()
                            check(current.clips == previous.clips && current.cursor.index == chosen.index)
                            pulse(MenuPad.CROSS)
                            message = "Play input sent once for " + chosen.name + ". Verify on TV."
                            return
                        }
                        clips = null
                        chosenClip = null
                        var cursor = initial
                        if (cursor.page != 71) {
                            val route = animationMenuRoute(animationTarget.first().id)
                            val start = route.indexOfFirst { it.page == cursor.page }
                            check(cursor.interactive && start >= 0) { "Open the original main menu first" }
                            for (step in route.drop(start)) {
                                check(cursor.page == step.page && cursor.identity == identity)
                                cursor = moveTo(cursor,step.index) { read() }
                                check(confirm(step).identity == identity)
                                pulse(MenuPad.CROSS)
                                cursor = read()
                                check(cursor.page == step.submenu && cursor.identity == identity)
                            }
                            for ((parent, child) in animationTarget.zipWithNext()) {
                                suspend fun branch(selected: Boolean = false): B1MenuCursor =
                                    awaitOriginal { diagnostics.readB1AnimationBranch(parent,child,selected) }.also {
                                        check(it.identity == identity)
                                    }
                                cursor = branch()
                                cursor = moveTo(cursor,child.id-parent.first) { branch() }
                                check(branch(true).index == cursor.index)
                                pulse(MenuPad.CROSS)
                            }
                        }
                        clips = clipList()
                        message = "Loaded " + (clips?.clips?.size ?: 0) + " playable clips from the PS5."
                        return
                    }
                    if (studioTarget != null) {
                        suspend fun readStudio(selected: Boolean = false): B1MenuCursor {
                            stillAllowed()
                            withContext(Dispatchers.IO) { session.send(null) }
                            return withContext(Dispatchers.IO) { diagnostics.readB1StudioSelection(studioTarget, selected) }
                        }
                        var cursor = read()
                        val identity = cursor.identity
                        if (operation != 2 && cursor.page != studioTarget.kind.page) {
                            val route = studioTarget.kind.categoryRoute()
                            val start = route.indexOfFirst { it.page == cursor.page }
                            if (cursor.page != studioTarget.kind.categoryPage) {
                                check(cursor.interactive && start >= 0) { "Open the original main menu first" }
                                for (position in start until route.size) {
                                    val step = route[position]
                                    check(cursor.interactive && cursor.identity == identity && cursor.page == step.page)
                                    var moves = 0
                                    while (cursor.index != step.index) {
                                        check(++moves <= 160)
                                        val before = cursor
                                        pulse(if (cursor.index < step.index) MenuPad.DOWN else MenuPad.UP)
                                        cursor = read()
                                        check(cursorProgress(before, cursor, step.page, step.index)) { "Unexpected menu movement" }
                                    }
                                    check(confirm(step).identity == identity)
                                    pulse(MenuPad.CROSS)
                                    cursor = read()
                                    check(cursor.interactive && cursor.identity == identity && cursor.page == step.submenu) { "Unexpected submenu" }
                                }
                            }
                            suspend fun category(selected: Boolean = false): B1MenuCursor {
                                stillAllowed()
                                withContext(Dispatchers.IO) { session.send(null) }
                                return withContext(Dispatchers.IO) { diagnostics.readB1StudioCategory(studioTarget, selected) }
                            }
                            cursor = category()
                            check(cursor.identity == identity)
                            var moves = 0
                            while (cursor.index != studioTarget.categoryIndex) {
                                check(++moves <= 32)
                                val before = cursor
                                pulse(if (cursor.index < studioTarget.categoryIndex) MenuPad.DOWN else MenuPad.UP)
                                cursor = category()
                                check(cursorProgress(before, cursor, studioTarget.kind.categoryPage, studioTarget.categoryIndex)) { "Unexpected category movement" }
                            }
                            check(category(true).identity == identity)
                            pulse(MenuPad.CROSS)
                        }
                        cursor = readStudio()
                        check(cursor.identity == identity)
                        if (operation == 2) {
                            check(readStudio(true).identity == identity)
                            pulse(MenuPad.CROSS)
                            message = "Selection button sent once. Verify the result on your TV."
                            return
                        }
                        var moves = 0
                        while (cursor.index != studioTarget.index) {
                            check(++moves <= 400) { "Studio navigation limit reached" }
                            val before = cursor
                            pulse(if (cursor.index < studioTarget.index) MenuPad.DOWN else MenuPad.UP)
                            cursor = readStudio()
                            check(b1StudioMoveConfirmed(before, cursor, studioTarget)) { "Unexpected studio cursor; no action sent" }
                        }
                        check(readStudio(true).identity == identity)
                        message = "Item selected. Check the TV, then activate."
                        return
                    }
                    val initial = read()
                    check(initial.interactive) { "Open the original Leonida menu first" }
                    if (operation in listOf(2,7,8)) {
                        val selected = confirm(actionRoute.last())
                        check(selected.identity == initial.identity)
                        check(if(operation==2) actionRoute.last().kind in listOf(0,2) else actionRoute.last().kind in listOf(3,4))
                        pulse(if(operation==7) MenuPad.LEFT else if(operation==8) MenuPad.RIGHT else MenuPad.CROSS)
                        message = "Action button sent once. Verify the actual result on your TV."
                        return
                    }
                    val start = if (initial.page == 0) 0 else if (initial.page == actionRoute.last().page)
                        actionRoute.lastIndex else error("Return to the original main menu first")
                    var cursor = initial
                    var moves = 0
                    for (position in start until actionRoute.size) {
                        val step = actionRoute[position]
                        check(cursor.interactive && cursor.identity == initial.identity && cursor.page == step.page)
                        while (cursor.index != step.index) {
                            check(++moves <= 160 && kotlin.math.abs(cursor.index - step.index) <= 160) { "Navigation limit reached" }
                            val prior = cursor
                            pulse(if (prior.index < step.index) MenuPad.DOWN else MenuPad.UP)
                            cursor = read()
                            check(b1MoveConfirmed(prior, cursor, step)) { "Unexpected cursor movement; no action sent" }
                        }
                        cursor = confirm(step)
                        check(cursor.identity == initial.identity)
                        if (position < actionRoute.lastIndex) {
                            check(step.kind == 1 && step.submenu == actionRoute[position + 1].page)
                            pulse(MenuPad.CROSS)
                            cursor = read()
                            check(cursor.interactive && cursor.identity == initial.identity &&
                                cursor.page == step.submenu) { "Unexpected submenu; no action sent" }
                        }
                    }
                    message = "Target selected. Check the TV, then tap Activate selected action."
                } finally {
                    withContext(NonCancellable + Dispatchers.IO) { pipe.close() }
                }
            }
            while (currentConsent && currentUi.hostConfirmed && currentUi.host == host &&
                ManagerLan.wifi(context)?.network == wifi.network && ManagerLan.onSubnet(context, host)) {
                if (targetRequest != 0) {
                    val operation = targetRequest
                    message = if (operation == 1) "Locating target in original menu…" else "Checking selected action…"
                    performTarget(operation)
                    targetRequest = 0
                }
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
            targetRequest = 0
            clips = null
            chosenClip = null
            wardrobe = null
            withContext(NonCancellable + Dispatchers.IO) { connection?.close() }
            while (queue.tryReceive().isSuccess) {}
            running = false
            requested = false
        }
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        PageHeading(Icons.Outlined.Gamepad, "Original menu controller")
        GhostButton("Back", { if (running) requested = false else onBack() })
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
        if (outfitMode) Section("Outfit studio · Experimental") {
            Text("Original wardrobe: open from the main menu, choose a category or garment, then verify the result on your TV.", color = Cyan)
            NeonButton("Open outfit changer", { targetRequest=4 }, Modifier.fillMaxWidth(), enabled=connected && targetRequest==0)
            GhostButton("Refresh current wardrobe", { targetRequest=5 }, enabled=connected && targetRequest==0)
            wardrobe?.let { list ->
                Text("Page ${list.cursor.page} · ${list.rows.size} items")
                list.rows.drop(wardrobeOffset).take(40).forEach { row ->
                    if(row.button==MenuPad.RIGHT) {
                        Text(row.label)
                        Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                            GhostButton("−", { wardrobeRow=row.index; targetRequest=7 }, enabled=connected && targetRequest==0)
                            GhostButton("+", { wardrobeRow=row.index; targetRequest=8 }, enabled=connected && targetRequest==0)
                        }
                    } else GhostButton(row.label, { wardrobeRow=row.index; targetRequest=6 }, enabled=connected && targetRequest==0)
                }
                Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                    if(wardrobeOffset>0) GhostButton("Previous", { wardrobeOffset=(wardrobeOffset-40).coerceAtLeast(0) })
                    if(wardrobeOffset+40<list.rows.size) GhostButton("Next", { wardrobeOffset+=40 })
                }
            }
            Text("Use the original controller below to return to the previous menu or access original outfit presets.")
        }
        if (animationTarget.isNotEmpty()) Section("Animation playback · Experimental") {
            Text(animationTarget.joinToString(" / ") { it.label }, color = Cyan)
            Text("Open the original menu at its root and load the actual clip list from your PS5. Long lists may take time to navigate.", color = Muted)
            NeonButton("Load playable clips", { targetRequest = 1 }, Modifier.fillMaxWidth(), enabled = connected && targetRequest == 0)
            clips?.clips?.forEach { clip ->
                GhostButton((if (chosenClip == clip) "✓ " else "") + clip.name, { chosenClip = clip }, enabled = connected && targetRequest == 0)
            }
            NeonButton("Play selected clip", { targetRequest = 3 }, Modifier.fillMaxWidth(), enabled = connected && targetRequest == 0 && chosenClip != null)
        }
        if (studioTarget != null) Section("Studio selection · Experimental") {
            Text(studioTarget.categoryName + " / " + studioTarget.name, color = Cyan)
            Text("Open the original main menu, then tap Navigate to item. The app verifies each submenu, category and row. If already in a different item list, return to the category list first.", color = Muted)
            NeonButton("Navigate to item", { targetRequest = 1 }, Modifier.fillMaxWidth(), enabled = connected && targetRequest == 0)
            NeonButton("Activate selected item", { targetRequest = 2 }, Modifier.fillMaxWidth(), enabled = connected && targetRequest == 0)
        }
        if (actionRoute.isNotEmpty()) Section("Selected action · Experimental") {
            Text(actionRoute.joinToString(" / ") { it.label }, color = Cyan)
            Text("Open the original menu at its root. Navigation checks each cursor move using the pinned debugger profile. Do not use the physical controller during navigation. No game effect is assumed.", color = Muted)
            NeonButton("Navigate to action", { targetRequest = 1 }, Modifier.fillMaxWidth(), enabled = connected && targetRequest == 0)
            if(actionRoute.last().kind in listOf(0,2)) NeonButton("Activate selected control", { targetRequest = 2 }, Modifier.fillMaxWidth(), enabled = connected && targetRequest == 0)
            else Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                GhostButton("Decrease / previous", { targetRequest=7 }, enabled=connected && targetRequest==0)
                GhostButton("Increase / next", { targetRequest=8 }, enabled=connected && targetRequest==0)
            }
            Text("Every adjustment checks the exact highlighted row before sending one controller input. Use only in offline story mode.", color = Muted)
        }
        Section("Menu buttons") {
            val manualEnabled = connected && targetRequest == 0
            val send: (MenuPad) -> Unit = { if (manualEnabled && requested && consent) queue.trySend(it) }
            NeonButton("Open / close menu (R3 + Right)", { send(MenuPad.MENU) }, Modifier.fillMaxWidth(), enabled = manualEnabled)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                NeonButton("↑", { send(MenuPad.UP) }, enabled = manualEnabled)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NeonButton("←", { send(MenuPad.LEFT) }, Modifier.weight(1f), enabled = manualEnabled)
                NeonButton("↓", { send(MenuPad.DOWN) }, Modifier.weight(1f), enabled = manualEnabled)
                NeonButton("→", { send(MenuPad.RIGHT) }, Modifier.weight(1f), enabled = manualEnabled)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NeonButton("Cross", { send(MenuPad.CROSS) }, Modifier.weight(1f), enabled = manualEnabled)
                NeonButton("Circle", { send(MenuPad.CIRCLE) }, Modifier.weight(1f), enabled = manualEnabled)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NeonButton("Square", { send(MenuPad.SQUARE) }, Modifier.weight(1f), enabled = manualEnabled)
                NeonButton("Triangle", { send(MenuPad.TRIANGLE) }, Modifier.weight(1f), enabled = manualEnabled)
            }
            Text("Keep watching the TV. Leaving the page or app releases the session. If input fails, use the physical controller and report the bug.", color = Muted)
        }
    }
}
