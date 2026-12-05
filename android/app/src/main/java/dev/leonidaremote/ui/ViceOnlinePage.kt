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
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.People
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import dev.leonidaremote.vice.*
import dev.leonidaremote.compatibility.readBytesBounded
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@Composable
internal fun ViceOnlinePage(invitation: String?, invitationRevision: Long, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val store = remember { ViceLocalStore(File(context.filesDir, "vice/local.json")) }
    var data by remember { mutableStateOf(ViceLocalData()) }
    var note by rememberSaveable { mutableStateOf("Offline and private. No account needed.") }
    var handledInvitationRevision by rememberSaveable { mutableStateOf<Long?>(null) }
    var storageReady by remember { mutableStateOf(false) }
    var supportDetails by rememberSaveable { mutableStateOf(false) }
    var guideExpanded by rememberSaveable { mutableStateOf(false) }
    var page by rememberSaveable { mutableStateOf("Hub") }
    var entry by rememberSaveable { mutableStateOf("") }
    var sessionLabel by rememberSaveable { mutableStateOf("") }
    var friend by rememberSaveable { mutableStateOf("") }
    var chat by rememberSaveable { mutableStateOf("") }
    var qr by remember { mutableStateOf<Bitmap?>(null) }
    var scanning by remember { mutableStateOf(false) }
    fun update(action: () -> ViceLocalData) {
        runCatching(action).onSuccess { data = it; note = "Saved on this phone." }.onFailure { note = it.message ?: "Unable to save" }
    }
    LaunchedEffect(store) {
        runCatching { withContext(Dispatchers.IO) { store.read() } }.onSuccess { data = it; storageReady = true }
            .onFailure { note = "Local data could not be read. Existing records preserved." }
    }
    LaunchedEffect(invitation, invitationRevision) {
        if (invitation != null && handledInvitationRevision != invitationRevision) {
            handledInvitationRevision = invitationRevision
            page = "Join a friend"
            runCatching { ViceInvitation.parse(invitation) }.onSuccess { entry = it; note = "Invitation ready for review. Nothing connected." }
                .onFailure { entry = ""; note = "Invitation rejected. Use a LeonidaRemote invitation with a decimal session ID." }
        }
    }
    val id = remember(entry) { runCatching { if (entry.startsWith("leonidaremote:")) ViceInvitation.parse(entry) else ViceInvitation.sessionId(entry) }.getOrNull() }
    LaunchedEffect(id) { qr = null }
    fun copy(text: String) {
        context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("ViceOnline", text))
        note = "Copied. Paste using the original menu's supported keyboard."
    }
    val scanImage = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) scope.launch {
            scanning = true
            val result = withContext(Dispatchers.IO) { runCatching {
                val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytesBounded(8*1024*1024) }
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
            result.onSuccess { entry = it; page = "Join a friend"; note = "QR invitation ready for review. Nothing connected." }
                .onFailure { note = "Image contains no supported invitation QR code." }
            scanning = false
        }
    }
    BackHandler { if (page == "Hub") onBack() else page = "Hub" }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            PageHeading(Icons.Outlined.People, "ViceOnline")
            GhostButton(if (page == "Hub") "Back to mods" else "Back to ViceOnline", { if (page == "Hub") onBack() else page = "Hub" })
            Text("PRIVATE SESSIONS · 2 PLAYERS", color = Cyan)
            Section("Connection status unavailable") {
                Text("Connect using ViceOnline on your PS5. Invitations never connect automatically.", color = Muted)
                GhostButton(if (supportDetails) "Hide support details" else "About connection support", { supportDetails = !supportDetails })
                if (supportDetails) Text("Automatic hosting, joining, chat and live status need a validated author-supported interface. ViceOnline is an original test feature for exploring story mode with one friend. The original menu enforces the two-player limit.", color = Muted)
            }
            Text(note, color = Cyan)
        }
        if (page == "Hub") {
            item {
                NeonButton("Host a session", { page = "Host a session"; entry = ""; qr = null; note = "Create your private session in the original PS5 menu, then enter its ID." }, Modifier.fillMaxWidth())
                NeonButton("Join a friend", { page = "Join a friend"; note = "Review your friend's ID and connect using the original PS5 menu." }, Modifier.fillMaxWidth())
                GhostButton(if (scanning) "Reading image…" else "Scan invitation from QR image", { scanImage.launch("image/*") }, enabled = !scanning)
                Text("Saved sessions · ${data.sessions.size}", color = Purple)
            }
            items(data.sessions, key = { it.id }) { session ->
                Section(session.label) {
                    Text("Session ${session.id} · saved reconnect note, availability unknown", color = Muted)
                    Row {
                        GhostButton("Open", { entry = session.id; sessionLabel = session.label; page = "Join a friend" })
                        GhostButton("Remove", { update { store.removeSession(session.id) } }, enabled = storageReady)
                    }
                }
            }
            item {
                Section("Friends on this phone") {
                    OutlinedTextField(friend, { friend = it.take(64) }, label = { Text("Friend's display name") }, colors = fieldColors(), modifier = Modifier.fillMaxWidth())
                    GhostButton("Add friend", { update { store.addFriend(friend) }; friend = "" }, enabled = storageReady && friend.isNotBlank())
                    Text("Local names only. No presence lookup or matchmaking service is active.", color = Muted)
                }
            }
            items(data.friends, key = { it.name }) { f ->
                Section(f.name) {
                    GhostButton("Use for invitation note", { sessionLabel = f.name; page = "Join a friend" })
                    GhostButton("Remove friend", { update { store.removeFriend(f.name) } }, enabled = storageReady)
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
                    GhostButton(if (guideExpanded) "Hide PS5 steps" else "Show PS5 steps", { guideExpanded = !guideExpanded })
                    if (guideExpanded) Text(if (page == "Host a session") "1. Open ViceOnline on PS5. Create a private session using its name and password prompts.\n2. Copy the session ID shown by the original menu below.\n3. Share the invitation with one friend. Send the password separately through a private channel."
                        else "1. Ask your friend to host a private session.\n2. Review their session ID below.\n3. On PS5 choose Join session (ID, password), enter the ID and the password received privately.\n4. Confirm the result on your PS5.", color = Muted)
                    OutlinedTextField(entry, { entry = it.take(160) }, label = { Text("Session ID or invitation link") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri), colors = fieldColors(), modifier = Modifier.fillMaxWidth(), isError = entry.isNotEmpty() && id == null)
                    Text(if (id == null) "Enter the decimal ID shown by the original menu." else "Valid invitation ID: $id. Console acceptance and availability are unverified.", color = Muted)
                    OutlinedTextField(sessionLabel, { sessionLabel = it.take(64) }, label = { Text("Local session label / friend") }, colors = fieldColors(), modifier = Modifier.fillMaxWidth())
                    GhostButton("Copy session ID", { copy(requireNotNull(id)) }, enabled = id != null)
                    NeonButton("Share private invitation", {
                        context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain")
                            .putExtra(Intent.EXTRA_TEXT, ViceInvitation.link(requireNotNull(id))), "Share with one friend"))
                    }, enabled = id != null)
                    Text("The invitation contains only the ID. No console address or password is stored or shared. Anyone with the link can read its ID; choose a private recipient.", color = Muted)
                    GhostButton("Show invitation QR", {
                        val matrix = ViceQr.encode(requireNotNull(id))
                        qr = Bitmap.createBitmap(512, 512, Bitmap.Config.ARGB_8888).also { bmp ->
                            for (y in 0 until 512) for (x in 0 until 512) bmp.setPixel(x, y, if (matrix[x,y]) android.graphics.Color.BLACK else android.graphics.Color.WHITE)
                        }
                    }, enabled = id != null)
                    qr?.let { Image(it.asImageBitmap(), "Private invitation QR code", Modifier.size(240.dp)) }
                    GhostButton("Scan QR image", { scanImage.launch("image/*") }, enabled = !scanning)
                    GhostButton("Save reconnect note", { update { store.saveSession(requireNotNull(id), sessionLabel, System.currentTimeMillis()) } }, enabled = storageReady && id != null && sessionLabel.isNotBlank())
                    GhostButton("Record player in recents", { update { store.recordPlayer(sessionLabel) } }, enabled = storageReady && sessionLabel.isNotBlank())
                }
            }
            item {
                Section("Keyboard helper") {
                    OutlinedTextField(chat, { chat = it.take(256) }, label = { Text("Chat draft · not sent") }, colors = fieldColors(), modifier = Modifier.fillMaxWidth())
                    GhostButton("Copy draft", { copy(chat) }, enabled = chat.isNotBlank())
                    Text("Use Send message in the original menu. Direct mobile keyboard/chat forwarding needs a validated interface. Copying does not send a message to the PS5.", color = Muted)
                }
            }
        }
    }
}
