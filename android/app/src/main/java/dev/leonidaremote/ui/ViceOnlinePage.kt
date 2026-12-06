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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.unit.dp
import dev.leonidaremote.compatibility.readBytesBounded
import dev.leonidaremote.vice.ViceInvitation
import dev.leonidaremote.vice.ViceLocalData
import dev.leonidaremote.vice.ViceLocalStore
import dev.leonidaremote.vice.ViceManualGuide
import dev.leonidaremote.vice.ViceQr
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
    var note by rememberSaveable { mutableStateOf("Manual PS5 connection. Availability is not reported.") }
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
            liveCamera = false
            runCatching { ViceInvitation.parse(invitation) }.onSuccess { entry = it; note = "Invitation ready for review. Nothing connected." }
                .onFailure { entry = ""; note = "Invitation rejected. Use a LeonidaRemote invitation with a decimal session ID." }
        }
    }
    val id = remember(entry) { runCatching { if (entry.startsWith("leonidaremote:")) ViceInvitation.parse(entry) else ViceInvitation.sessionId(entry) }.getOrNull() }
    LaunchedEffect(id) { qr = null }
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
        page = "Hub"
    }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            PageHeading(Icons.Outlined.Groups, "ViceOnline")
            if (page != "Hub") GhostButton("Back to hub", { liveCamera = false; page = "Hub" })
            Text("PRIVATE TWO-PLAYER SESSIONS", color = Cyan)
            Text(note, color = Cyan)
        }
        if (page == "Hub") {
            item {
                NeonButton("Host a session", { page = "Host a session"; entry = ""; qr = null; note = "Create the private session on your PS5, then enter its ID." }, Modifier.fillMaxWidth())
                NeonButton("Join a friend", { page = "Join a friend"; note = "Review the session ID, then enter it on your PS5." }, Modifier.fillMaxWidth())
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
                    Text("Create or join the session in Leonida on PS5. Enter the displayed session ID here to share it, or copy a friend's ID and type it in the original menu. Invitations open for review; they do not connect automatically.", color = Muted)
                    Text("Hosting, joining, leaving, live status, and chat from this phone require a verified companion API and are unavailable.", color = Muted)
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
                Section(page) {
                    OutlinedTextField(entry, { entry = it.take(160) }, label = { Text("Session ID or invitation link") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { keyboard?.hide(); focusManager.clearFocus() }),
                        colors = fieldColors(), modifier = Modifier.fillMaxWidth(), isError = entry.isNotEmpty() && id == null)
                    Text(if (id == null) "Enter the decimal ID shown by the original menu." else "Valid invitation ID: $id. Console acceptance and availability are unverified.", color = Muted)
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
                CollapsedDetails("How to host or join") { Text((if (page == "Host a session") ViceManualGuide.HOST else ViceManualGuide.JOIN) + "\n" + ViceManualGuide.MANUAL, color = Muted) }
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
