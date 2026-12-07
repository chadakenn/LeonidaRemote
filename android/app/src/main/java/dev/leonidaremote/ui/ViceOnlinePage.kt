package dev.leonidaremote.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import dev.leonidaremote.compatibility.readBytesBounded
import dev.leonidaremote.vice.ViceInvitation
import dev.leonidaremote.vice.ViceLocalData
import dev.leonidaremote.vice.ViceLocalStore
import dev.leonidaremote.vice.ViceManualGuide
import dev.leonidaremote.vice.ViceQr
import dev.leonidaremote.vice.ViceCompanionClient
import dev.leonidaremote.vice.ViceCompanionSnapshot
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@Composable
internal fun ViceOnlinePage(invitation: String?, invitationRevision: Long) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val scope = rememberCoroutineScope()
    val store = remember { ViceLocalStore(File(context.filesDir, "vice/local.json")) }
    var data by remember { mutableStateOf(ViceLocalData()) }
    var note by remember { mutableStateOf("Pair a local companion for console controls, or review an invitation.") }
    var handledInvitationRevision by rememberSaveable { mutableStateOf<Long?>(null) }
    var storageReady by remember { mutableStateOf(false) }
    var page by rememberSaveable { mutableStateOf("Hub") }
    var entry by rememberSaveable { mutableStateOf("") }
    var sessionLabel by rememberSaveable { mutableStateOf("") }
    var friend by rememberSaveable { mutableStateOf("") }
    var nickname by rememberSaveable { mutableStateOf("") }
    var chat by rememberSaveable { mutableStateOf("") }
    var qr by remember { mutableStateOf<Bitmap?>(null) }
    var scanning by remember { mutableStateOf(false) }
    var liveCamera by rememberSaveable { mutableStateOf(false) }
    // Pairing credentials and session passwords deliberately never enter saved instance state.
    var endpoint by remember { mutableStateOf("") }
    var pairingToken by remember { mutableStateOf("") }
    var certificate by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var hostName by remember { mutableStateOf("") }
    var companion by remember { mutableStateOf<ViceCompanionClient?>(null) }
    var snapshot by remember { mutableStateOf<ViceCompanionSnapshot?>(null) }
    var busy by remember { mutableStateOf(false) }
    var confirmJoin by remember { mutableStateOf<String?>(null) }
    var foreground by remember { mutableStateOf(true) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                foreground = false
                password = ""
                snapshot = null
                confirmJoin = null
            } else if (event == Lifecycle.Event.ON_START) foreground = true
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            password = ""
            pairingToken = ""
            companion?.close()
        }
    }
    fun forgetCompanion() {
        companion?.close()
        companion = null
        snapshot = null
        password = ""
        confirmJoin = null
    }
    fun consoleCall(hosted: Boolean = false, passwordChars: CharArray? = null, action: (ViceCompanionClient) -> ViceCompanionSnapshot) {
        val client = companion
        if (client == null || busy) { passwordChars?.fill('\u0000'); return }
        busy = true
        snapshot = null
        keyboard?.hide(); focusManager.clearFocus()
        scope.launch {
            try {
                val result = withContext(Dispatchers.IO) { action(client) }
                if (foreground && companion === client) {
                    snapshot = result
                    note = result.message
                    if (hosted && result.operation == "confirmed" && result.state == "hosting") {
                        result.sessionId?.let { entry = it; qr = null }
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                if (foreground && companion === client) {
                    snapshot = null
                    note = if (failure is dev.leonidaremote.vice.ViceCompanionFailure) failure.message.orEmpty()
                        else "Console result is unknown. Refresh status before another operation."
                }
            } finally {
                passwordChars?.fill('\u0000')
                password = ""
                busy = false
            }
        }
    }
    val canStart = !busy && snapshot?.canCommand == true && snapshot?.state == "idle"
    val validPassword = password.length in 1..16 && password.all { it.code in 32..126 }
    val validHostName = hostName.isNotBlank() && hostName.length <= 23 && hostName.all { it.code in 32..126 }
    fun update(action: () -> dev.leonidaremote.vice.ViceLocalData) {
        runCatching(action).onSuccess { data = it; note = "Saved on this phone." }.onFailure { note = it.message ?: "Unable to save" }
    }
    LaunchedEffect(store) {
        runCatching { withContext(Dispatchers.IO) { store.read() } }.onSuccess { data = it; storageReady = true }
            .onFailure { note = "Local data could not be read. Existing records were left in place." }
    }
    LaunchedEffect(invitation, invitationRevision) {
        if (invitation != null && handledInvitationRevision != invitationRevision) {
            handledInvitationRevision = invitationRevision
            page = "Join a friend"
            password = ""
            confirmJoin = null
            liveCamera = false
            runCatching { ViceInvitation.parse(invitation) }.onSuccess { entry = it; note = "Invitation ready for review. Nothing connected." }
                .onFailure { entry = ""; note = "Invitation rejected. Use a LeonidaRemote invitation with a decimal session ID." }
        }
    }
    val id = remember(entry) { runCatching { if (entry.startsWith("leonidaremote:")) ViceInvitation.parse(entry) else ViceInvitation.sessionId(entry) }.getOrNull() }
    LaunchedEffect(id) { qr = null }
    LaunchedEffect(page) { password = ""; confirmJoin = null }
    fun copy(text: String, message: String = "Copied. Type it in the original PS5 menu. Copying does not send it.") {
        keyboard?.hide(); focusManager.clearFocus()
        context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("ViceOnline", text))
        note = message
    }
    val scanImage = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) scope.launch {
            scanning = true
            val result = withContext(Dispatchers.IO) { runCatching {
                val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytesBounded(8 * 1024 * 1024) }
                    ?: error("Cannot open image")
                val options = BitmapFactory.Options().also { it.inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
                require(options.outWidth > 0 && options.outHeight > 0) { "Invalid image" }
                options.inJustDecodeBounds = false
                while (maxOf(options.outWidth, options.outHeight) / maxOf(1, options.inSampleSize) > 1600)
                    options.inSampleSize = maxOf(1, options.inSampleSize) * 2
                val bmp = requireNotNull(BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options))
                try {
                    val pixels = IntArray(bmp.width * bmp.height)
                    bmp.getPixels(pixels, 0, bmp.width, 0, 0, bmp.width, bmp.height)
                    ViceQr.decode(bmp.width, bmp.height, pixels)
                } finally { bmp.recycle() }
            } }
            result.onSuccess { entry = it; page = "Join a friend"; liveCamera = false; note = "QR invitation ready for review. Nothing connected." }
                .onFailure { note = "That image has no supported invitation QR code." }
            scanning = false
        }
    }
    BackHandler(enabled = page != "Hub" || liveCamera) {
        liveCamera = false
        password = ""
        page = "Hub"
    }
    confirmJoin?.let { confirmedId ->
        AlertDialog(onDismissRequest = { confirmJoin = null }, title = { Text("Join this session?") },
            text = { Text("Join private session $confirmedId with the password you entered? The original two-player limit applies.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmJoin = null
                    if (canStart && validPassword) {
                        val secret = password.toCharArray()
                        password = ""
                        consoleCall(passwordChars = secret) { it.join(confirmedId, secret) }
                    }
                }, enabled = canStart && validPassword) { Text("Confirm join") }
            }, dismissButton = { TextButton(onClick = { confirmJoin = null }) { Text("Cancel") } })
    }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            PageHeading(Icons.Outlined.Groups, "ViceOnline")
            if (page != "Hub") GhostButton("Back to hub", { liveCamera = false; page = "Hub" })
            Text("PRIVATE TWO-PLAYER SESSIONS", color = Cyan)
            Text(note, color = Cyan)
        }
        item {
            Section("Console connection") {
                val status = snapshot
                Text(when {
                    busy -> "Waiting for the console result…"
                    status == null -> "No current console status."
                    status.availability == "ready" && status.state in setOf("hosting", "joined") && status.sessionId != null &&
                        status.operation !in setOf("pending", "failed", "unknown") ->
                        "Console reports ${status.state} · session ${status.sessionId}" +
                            (status.players?.let { " · $it of 2 players" } ?: "")
                    status.availability == "ready" && status.state == "idle" -> "Console reports no active session."
                    else -> "Session status unavailable."
                }, color = Cyan)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GhostButton("Refresh status", { consoleCall { it.status() } }, enabled = companion != null && !busy)
                    GhostButton("Leave session", { consoleCall { it.leave() } },
                        enabled = !busy && status?.canCommand == true && status.state in setOf("hosting", "joined"))
                }
            }
            CollapsedDetails("Private companion setup") {
                OutlinedTextField(endpoint, { if (!busy) { forgetCompanion(); endpoint = it.take(128) } },
                    label = { Text("Local HTTPS address") }, placeholder = { Text("https://192.168.1.20:8766") },
                    singleLine = true, enabled = !busy, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    colors = fieldColors(), modifier = Modifier.fillMaxWidth())
                OutlinedTextField(pairingToken, { if (!busy) { forgetCompanion(); pairingToken = it.take(256) } },
                    label = { Text("Pairing token") }, singleLine = true, enabled = !busy,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    colors = fieldColors(), modifier = Modifier.fillMaxWidth())
                OutlinedTextField(certificate, { if (!busy) { forgetCompanion(); certificate = it.take(128) } },
                    label = { Text("Certificate SHA-256") }, singleLine = true, enabled = !busy,
                    colors = fieldColors(), modifier = Modifier.fillMaxWidth())
                NeonButton("Pair and check status", {
                    forgetCompanion()
                    try {
                        companion = ViceCompanionClient(endpoint, pairingToken, certificate)
                        pairingToken = ""
                        consoleCall { it.status() }
                    } catch (_: Exception) {
                        forgetCompanion()
                        note = "Check the local HTTPS address, pairing token, and certificate fingerprint."
                    }
                }, enabled = !busy && endpoint.isNotBlank() && pairingToken.isNotBlank() && certificate.isNotBlank(), modifier = Modifier.fillMaxWidth())
                GhostButton("Forget pairing", { forgetCompanion(); pairingToken = ""; note = "Pairing forgotten." }, enabled = !busy)
                Text("Use the address, private token, and certificate fingerprint from your local companion. Pairing stays in memory for this screen. Detailed installation steps are in the private test guide.", color = Muted)
            }
        }
        if (page == "Hub") {
            item { VoiceChatPage() }
            item {
                NeonButton("Host a session", { page = "Host a session"; entry = ""; password = ""; qr = null; note = "Enter a session name and private password." }, Modifier.fillMaxWidth())
                NeonButton("Join a friend", { page = "Join a friend"; password = ""; note = "Review the invitation and enter the password privately." }, Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GhostButton(if (scanning) "Reading image…" else "Scan image", { scanImage.launch("image/*") }, enabled = !scanning, modifier = Modifier.weight(1f))
                    GhostButton(if (liveCamera) "Close camera" else "Live camera", { liveCamera = !liveCamera }, modifier = Modifier.weight(1f))
                }
                if (liveCamera) ViceLiveScanner(onInvitation = { scanned ->
                    entry = scanned; page = "Join a friend"; liveCamera = false; note = "Camera QR ready for review. Nothing connected."
                }, onClose = { liveCamera = false })
            }
            item {
                CollapsedDetails("How to host or join") {
                    Text("Pair your private local companion, then create a session or review a friend's invitation and confirm joining. Share a confirmed host ID with one friend. If console controls are unavailable, you can still share an ID displayed by the original PS5 menu.", color = Muted)
                    Text("Console controls require a paired companion with a verified compatible runtime. Unsupported controls stay disabled. Chat is unavailable.", color = Muted)
                }
            }
            item { Text("Recent sessions · ${data.sessions.size}", color = Purple) }
            items(data.organizedSessions(), key = { it.id }) { session ->
                Section(session.label) {
                    Text("Session ${session.id} · saved note, availability unknown", color = Muted)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        GhostButton("Copy ID", { copy(session.id, "Session ID copied. Paste it into the original menu.") })
                        GhostButton(if (session.favorite) "Unfavorite" else "Favorite", { update { store.setSessionFavorite(session.id, !session.favorite) } }, enabled = storageReady)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        GhostButton("Open", { entry = session.id; sessionLabel = session.label; page = "Join a friend" })
                        GhostButton("Remove", { update { store.removeSession(session.id) } }, enabled = storageReady)
                    }
                }
            }
            item {
                CollapsedDetails("Connection help") { Text(ViceManualGuide.RECONNECT + "\n" + ViceManualGuide.NAT, color = Muted) }
                Section("Friends on this phone") {
                    OutlinedTextField(friend, { friend = it.take(64) }, label = { Text("Name") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next), colors = fieldColors(), modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(nickname, { nickname = it.take(64) }, label = { Text("Nickname · optional") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done), colors = fieldColors(), modifier = Modifier.fillMaxWidth())
                    GhostButton("Add friend", { update { store.addFriend(friend, nickname) }; friend = ""; nickname = "" }, enabled = storageReady && friend.isNotBlank())
                    Text("Local names only. Favorites stay on this phone. Nobody is looked up online.", color = Muted)
                }
            }
            items(data.organizedFriends(), key = { it.name }) { person ->
                Section(if (person.favorite) "★ ${person.name}" else person.name) {
                    Text(person.nickname.ifBlank { "No nickname" }, color = Muted)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        GhostButton(if (person.favorite) "Unfavorite" else "Favorite", { update { store.setFriendFavorite(person.name, !person.favorite) } }, enabled = storageReady)
                        GhostButton("Use name", { sessionLabel = person.nickname.ifBlank { person.name }; page = "Join a friend" })
                    }
                    GhostButton("Remove", { update { store.removeFriend(person.name) } }, enabled = storageReady)
                }
            }
            item {
                Section("Recent players · recorded by you") {
                    Text(data.recentPlayers.joinToString(" · ").ifEmpty { "No players recorded." }, color = Muted)
                    GhostButton("Clear recent players", { update { store.clearRecent() } }, enabled = storageReady && data.recentPlayers.isNotEmpty())
                }
            }
        } else {
            item {
                Section(if (page == "Host a session") "Create on your console" else "Join on your console") {
                    if (page == "Host a session") {
                        OutlinedTextField(hostName, { hostName = it.take(64) }, label = { Text("Session name / host nickname") },
                            isError = hostName.isNotEmpty() && !validHostName, supportingText = { Text("1–23 printable ASCII characters") },
                            singleLine = true, enabled = !busy, colors = fieldColors(), modifier = Modifier.fillMaxWidth())
                    } else {
                        OutlinedTextField(entry, { entry = it.take(160) }, label = { Text("Session ID or invitation link") }, singleLine = true,
                            enabled = !busy, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Next),
                            colors = fieldColors(), modifier = Modifier.fillMaxWidth(), isError = entry.isNotEmpty() && id == null)
                        Text(if (id == null) "Enter an invitation or a decimal session ID." else "Invitation ID: $id. Review it before joining.", color = Muted)
                    }
                    OutlinedTextField(password, { password = it.take(128) }, label = { Text("Private session password") },
                        isError = password.isNotEmpty() && !validPassword, supportingText = { Text("1–16 printable ASCII characters") },
                        singleLine = true, enabled = !busy, visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                        colors = fieldColors(), modifier = Modifier.fillMaxWidth())
                    if (page == "Host a session") {
                        NeonButton("Create session", {
                            val secret = password.toCharArray()
                            val name = hostName
                            password = ""
                            consoleCall(hosted = true, passwordChars = secret) { it.host(name, secret) }
                        }, enabled = canStart && validHostName && validPassword, modifier = Modifier.fillMaxWidth())
                    } else {
                        NeonButton("Join session", { id?.let { confirmJoin = it } },
                            enabled = canStart && id != null && id != "0" && validPassword, modifier = Modifier.fillMaxWidth())
                    }
                    if (!busy && !canStart) Text("Pair a compatible companion and refresh status to enable session controls.", color = Muted)
                    Text("Passwords are cleared after each request and never saved or included in invitations.", color = Muted)
                }
            }
            item {
                Section(page) {
                    if (page == "Host a session") {
                        OutlinedTextField(entry, { entry = it.take(160) }, label = { Text("Created session ID or manual fallback ID") }, singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done),
                            keyboardActions = KeyboardActions(onDone = { keyboard?.hide(); focusManager.clearFocus() }),
                            colors = fieldColors(), modifier = Modifier.fillMaxWidth(), isError = entry.isNotEmpty() && id == null)
                    }
                    OutlinedTextField(sessionLabel, { sessionLabel = it.take(64) }, label = { Text("Local label") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done), colors = fieldColors(), modifier = Modifier.fillMaxWidth())
                    NeonButton("Copy session ID", { copy(requireNotNull(id), "Session ID copied. Type it on the PS5. Nothing was sent.") }, enabled = id != null, modifier = Modifier.fillMaxWidth())
                    NeonButton("Share private invitation", {
                        keyboard?.hide(); focusManager.clearFocus()
                        context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain")
                            .putExtra(Intent.EXTRA_TEXT, ViceInvitation.link(requireNotNull(id))), "Share with one friend"))
                    }, enabled = id != null, modifier = Modifier.fillMaxWidth())
                    Text("The invitation contains only the ID. No console address or password is stored or shared.", color = Muted)
                    GhostButton("Show invitation QR", {
                        keyboard?.hide(); focusManager.clearFocus()
                        val matrix = ViceQr.encode(requireNotNull(id))
                        qr = Bitmap.createBitmap(512, 512, Bitmap.Config.ARGB_8888).also { bmp ->
                            for (y in 0 until 512) for (x in 0 until 512) bmp.setPixel(x, y, if (matrix[x, y]) android.graphics.Color.BLACK else android.graphics.Color.WHITE)
                        }
                    }, enabled = id != null)
                    qr?.let { Image(it.asImageBitmap(), "Private invitation QR code", Modifier.size(220.dp)) }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        GhostButton(if (scanning) "Reading…" else "Scan image", { scanImage.launch("image/*") }, enabled = !scanning)
                        GhostButton(if (liveCamera) "Close camera" else "Live camera", { liveCamera = !liveCamera })
                    }
                    if (liveCamera) ViceLiveScanner(onInvitation = { scanned ->
                        entry = scanned; liveCamera = false; note = "Camera QR ready for review. Nothing connected."
                    }, onClose = { liveCamera = false })
                    GhostButton("Save reconnect note", { update { store.saveSession(requireNotNull(id), sessionLabel, System.currentTimeMillis()) } }, enabled = storageReady && id != null && sessionLabel.isNotBlank())
                    GhostButton("Record player in recents", { update { store.recordPlayer(sessionLabel) } }, enabled = storageReady && sessionLabel.isNotBlank())
                }
            }
            item {
                CollapsedDetails("Keyboard helper") {
                    OutlinedTextField(chat, { chat = it.take(256) }, label = { Text("Chat draft · not sent") },
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done), colors = fieldColors(), modifier = Modifier.fillMaxWidth())
                    GhostButton("Copy draft", { copy(chat, "Draft copied. The original menu's Send message is what delivers it.") }, enabled = chat.isNotBlank())
                    Text("Direct mobile keyboard and chat forwarding stay disabled. Copying does not message the PS5.", color = Muted)
                }
                CollapsedDetails("Manual PS5 fallback") { Text(if (page == "Host a session") ViceManualGuide.HOST else ViceManualGuide.JOIN, color = Muted) }
                CollapsedDetails("Connection trouble") { Text(ViceManualGuide.NAT, color = Muted) }
            }
        }
    }
}

@Composable
private fun CollapsedDetails(title: String, body: @Composable () -> Unit) {
    var expanded by rememberSaveable(title) { mutableStateOf(false) }
    Section(title) {
        TextButton(onClick = { expanded = !expanded }) { Text(if (expanded) "Hide details" else "Show details") }
        if (expanded) body()
    }
}
