package dev.leonidaremote.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material3.*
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
import dev.leonidaremote.research.*
import kotlinx.coroutines.*
import java.util.concurrent.atomic.AtomicBoolean

@Composable
internal fun DirectAnimationPage(ui: AppUi,route: List<B1AnimationNode>,onBack: () -> Unit) {
    val context=LocalContext.current
    val owner=LocalLifecycleOwner.current
    val scope=rememberCoroutineScope()
    val authorized=remember(ui.host) { AtomicBoolean(false) }
    val currentUi by rememberUpdatedState(ui)
    var consent by remember(ui.host) { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var clips by remember(ui.host,route) { mutableStateOf<B1DirectClipList?>(null) }
    var selected by remember { mutableStateOf<B1DirectClip?>(null) }
    var message by remember { mutableStateOf("Close the original overlay and resume offline story mode.") }
    DisposableEffect(owner,ui.host) {
        val listener=LifecycleEventObserver { _,event ->
            if(event==Lifecycle.Event.ON_PAUSE || event==Lifecycle.Event.ON_STOP) {
                authorized.set(false);consent=false
            }
        }
        owner.lifecycle.addObserver(listener)
        onDispose { authorized.set(false);owner.lifecycle.removeObserver(listener) }
    }
    fun run(load: Boolean) {
        if(busy || !consent) return
        val host=ui.host
        val previous=clips
        val chosen=selected
        if(!load && (previous==null || chosen==null)) return
        busy=true
        scope.launch {
            try {
                val wifi=ManagerLan.wifi(context) ?: error("Wi-Fi unavailable")
                fun allowed()=authorized.get() && currentUi.hostConfirmed && currentUi.host==host &&
                    ManagerLan.wifi(context)?.network==wifi.network && ManagerLan.onSubnet(context,host)
                check(allowed()) { "Confirm PS5 and offline story mode" }
                if(load) {
                    clips=null;selected=null
                    clips=withContext(Dispatchers.IO) {
                        SocketPipe(host,timeoutMs=3500,socket=wifi.network.socketFactory.createSocket()).use {
                            MenuDiagnostics(it).loadB1DirectDictionary(route,::allowed)
                        }
                    }
                    message="${clips?.clips?.size ?: 0} original playable clips loaded"
                } else {
                    val receipt=withContext(Dispatchers.IO) {
                        SocketPipe(host,timeoutMs=3500,socket=wifi.network.socketFactory.createSocket()).use {
                            MenuDiagnostics(it).executeB1DirectClip(previous!!,chosen!!,::allowed)
                        }
                    }
                    message=if(receipt.outcome==B1DirectOutcome.CONSUMED) "Playback request consumed; check the game."
                        else "Playback unconfirmed. Check the game before trying again."
                }
            } catch(e:CancellationException) { throw e }
            catch(e:Exception) { message=e.message ?: "Animation request failed";clips=null;selected=null }
            finally { busy=false;authorized.set(false);consent=false }
        }
    }
    BackHandler { if(busy) { authorized.set(false);consent=false } else onBack() }
    LazyColumn(Modifier.fillMaxSize(),contentPadding=PaddingValues(14.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
        item {
            PageHeading(Icons.Outlined.Movie,"Direct animation")
            GhostButton("Back",{ if(busy) { authorized.set(false);consent=false } else onBack() })
            Text(route.joinToString(" / ") { it.label },color=Cyan)
            Text("Loads actual clip hashes from the game's script without PBS or opening the TV overlay.",color=Muted)
            Row(verticalAlignment=Alignment.CenterVertically) {
                Checkbox(consent,{consent=it;authorized.set(it)},enabled=!busy)
                Text("I am in offline story mode")
            }
            NeonButton(if(busy) "Working…" else "Load playable clips",{run(true)},Modifier.fillMaxWidth(),
                enabled=consent && !busy && ui.hostConfirmed)
            NeonButton("Play selected clip",{run(false)},Modifier.fillMaxWidth(),
                enabled=consent && !busy && ui.hostConfirmed && selected!=null && clips!=null)
            Text(message,color=Muted)
        }
        items(clips?.clips.orEmpty(),key={it.index}) { clip ->
            GhostButton((if(selected==clip) "✓ " else "")+clip.label,{selected=clip},enabled=!busy)
        }
    }
}
