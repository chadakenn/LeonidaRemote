package dev.leonidaremote.ui

import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import dev.leonidaremote.AppUi
import dev.leonidaremote.ManagerLan
import dev.leonidaremote.research.*
import kotlinx.coroutines.*
import java.util.concurrent.atomic.AtomicBoolean

internal class V06CommandState {
    var busy by mutableStateOf(false)
        internal set
    var message by mutableStateOf("")
        internal set
    var activeId by mutableStateOf<String?>(null)
        internal set
    var offlineConfirmed by mutableStateOf(false)
        internal set
    var dictionaryId by mutableStateOf<String?>(null)
        internal set
    var clips by mutableStateOf<B1DirectClipList?>(null)
        internal set
    var selectedClip by mutableStateOf<B1DirectClip?>(null)
        internal set
    internal var confirmOffline: (Boolean) -> Unit = {}
    internal var submit: (String, String, String) -> Unit = { _, _, _ -> }
    internal var loadDictionary: (String, String) -> Unit = { _, _ -> }
    internal var playClip: () -> Unit = {}
    internal var cancel: () -> Unit = {}
}

/** Explicit catalog actions only. IDs are resolved by the compiled adapter, never by the UI.
 * Each request revalidates the original runtime; cancellation and lost replies never retry writes. */
@Composable
internal fun rememberV06Command(ui: AppUi): V06CommandState {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val latest by rememberUpdatedState(ui)
    val state = remember(ui.host, ui.originalRelease) { V06CommandState() }
    val authorized = remember(state) { AtomicBoolean(false) }
    fun clearSelection() {
        state.dictionaryId = null
        state.clips = null
        state.selectedClip = null
    }
    state.cancel = {
        authorized.set(false)
        state.offlineConfirmed = false
        clearSelection()
    }
    state.confirmOffline = { confirmed ->
        state.offlineConfirmed = confirmed
        if (!confirmed) {
            authorized.set(false)
            clearSelection()
        }
    }
    DisposableEffect(owner, state, ui.hostConfirmed) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) state.cancel()
        }
        owner.lifecycle.addObserver(observer)
        onDispose {
            state.cancel()
            owner.lifecycle.removeObserver(observer)
        }
    }
    fun run(resource: String, entryId: String, label: String, load: Boolean = false, play: Boolean = false) {
        val session = latest
        val release = session.originalRelease ?: return
        if (state.busy || !state.offlineConfirmed || !session.hostConfirmed || session.busy || session.discovering ||
            session.simulator || !owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) return
        val expectedClips = state.clips
        val chosen = state.selectedClip
        if (play && (expectedClips == null || chosen == null || state.dictionaryId != entryId)) return
        val host = session.host
        authorized.set(true)
        state.busy = true
        state.activeId = entryId
        state.message = if (load) "Loading playable clips for $label…" else "Sending $label…"
        if (load) clearSelection()
        scope.launch {
            try {
                val wifi = ManagerLan.wifi(context) ?: error("Wi-Fi unavailable")
                fun allowed(): Boolean {
                    val now = latest
                    return authorized.get() && state.offlineConfirmed && now.hostConfirmed && !now.simulator &&
                        !now.busy && !now.discovering && now.host == host && now.originalRelease == release &&
                        owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) &&
                        ManagerLan.wifi(context)?.network == wifi.network && ManagerLan.onSubnet(context, host)
                }
                check(allowed()) { "Confirm your PS5 connection and offline story mode" }
                val result: Pair<B1DirectClipList?, B1DirectReceipt?> = withContext(Dispatchers.IO) {
                    check(V06ModCommands.supports(release, resource, entryId)) { "Remote operation is not mapped for this selection" }
                    check(allowed()) { "Authorization withdrawn" }
                    SocketPipe(host, timeoutMs = 3500, socket = wifi.network.socketFactory.createSocket()).use { pipe ->
                        val engine = V06ModCommands(release, MenuDiagnostics(pipe).v06ModIO())
                        when {
                            load -> engine.loadDictionary(entryId, ::allowed) to null
                            play -> null to engine.playClip(requireNotNull(expectedClips), requireNotNull(chosen), ::allowed)
                            else -> null to engine.execute(resource, entryId, ::allowed)
                        }
                    }
                }
                if (allowed()) {
                    val loaded = result.first
                    if (loaded != null) {
                        state.dictionaryId = entryId
                        state.clips = loaded
                        state.message = "${loaded.clips.size} playable clips loaded. Select a clip, then press Play."
                    } else {
                        state.message = if (result.second?.outcome == B1DirectOutcome.CONSUMED)
                            "$label: original script consumed the request. Verify the result in game."
                        else "$label: request not confirmed. Check the game before retrying."
                        if (play) clearSelection()
                    }
                } else {
                    clearSelection()
                    state.message = "Request interrupted. Check the game before retrying."
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                clearSelection()
                state.offlineConfirmed = false
                state.message = (e.message ?: "Remote operation failed") + ". Check the game before retrying."
            } finally {
                authorized.set(false)
                state.busy = false
                state.activeId = null
            }
        }
    }
    state.submit = { resource, id, label -> run(resource, id, label) }
    state.loadDictionary = { id, label -> run("animations", id, label, load = true) }
    state.playClip = {
        state.dictionaryId?.let { id -> state.selectedClip?.let { run("animations", id, it.label, play = true) } }
    }
    return state
}
