package dev.leonidaremote.ui

import android.widget.Toast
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

internal class StudioCommandState {
    var busy by mutableStateOf(false)
        internal set
    var message by mutableStateOf("")
        internal set
    var activeOrdinal by mutableStateOf<Int?>(null)
        internal set
    var lastOrdinal by mutableStateOf<Int?>(null)
        internal set
    internal var submit: (B1StudioTarget) -> Unit = {}
}

/** A deliberate tap on a named in-game action sends exactly one typed command.
 * Never dispatch on composition, never retry a write automatically. */
@Composable
internal fun rememberStudioCommand(ui: AppUi?, guard: Boolean = false, spawnPed: Boolean = false): StudioCommandState {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val latest by rememberUpdatedState(ui)
    val state = remember(ui?.host, guard, spawnPed) { StudioCommandState() }
    val authorized = remember(state) { AtomicBoolean(false) }
    DisposableEffect(owner, state, ui?.hostConfirmed) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) authorized.set(false)
        }
        owner.lifecycle.addObserver(observer)
        onDispose {
            authorized.set(false)
            owner.lifecycle.removeObserver(observer)
        }
    }
    state.submit = submit@{ target ->
        val session = latest ?: return@submit
        if (state.busy || !session.hostConfirmed || session.busy || session.discovering || session.simulator ||
            !owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) return@submit
        val host = session.host
        authorized.set(true)
        state.busy = true
        state.activeOrdinal = target.ordinal
        state.lastOrdinal = target.ordinal
        state.message = "Sending ${target.name}…"
        scope.launch {
            try {
                val wifi = ManagerLan.wifi(context) ?: error("Wi-Fi unavailable")
                fun allowed(): Boolean {
                    val now = latest
                    return authorized.get() && now != null && now.hostConfirmed && !now.simulator &&
                        now.host == host && ManagerLan.wifi(context)?.network == wifi.network &&
                        ManagerLan.onSubnet(context,host)
                }
                check(allowed()) { "Confirm your PS5 connection" }
                val receipt = withContext(Dispatchers.IO) {
                    SocketPipe(host, timeoutMs = 3500, socket = wifi.network.socketFactory.createSocket()).use { pipe ->
                        val diagnostics = MenuDiagnostics(pipe)
                        when {
                            guard && target.kind == B1StudioKind.CHARACTER -> {
                                diagnostics.configureB1GuardModel(target, ::allowed)
                                null
                            }
                            guard && target.kind == B1StudioKind.WEAPON -> diagnostics.executeB1GuardWeapon(target, ::allowed)
                            spawnPed && target.kind == B1StudioKind.CHARACTER -> diagnostics.executeB1SpawnPed(target, ::allowed)
                            else -> diagnostics.executeB1DirectStudio(target, ::allowed)
                        }
                    }
                }
                state.message = when {
                    receipt == null -> "Guard model configured: ${target.name}"
                    receipt.outcome == B1DirectOutcome.CONSUMED -> "${target.name}: request consumed. Check in game."
                    else -> "${target.name}: not confirmed. Check in game before retrying."
                }
                Toast.makeText(context, state.message, Toast.LENGTH_SHORT).show()
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                state.message = (e.message ?: "Command failed") + ". Check in game before retrying."
                Toast.makeText(context, state.message, Toast.LENGTH_LONG).show()
            } finally {
                authorized.set(false)
                state.busy = false
                state.activeOrdinal = null
            }
        }
    }
    return state
}
