package dev.leonidaremote.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Settings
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
internal fun DirectValuePage(ui:AppUi,spec:B1DirectValue,onBack:()->Unit) {
    val context=LocalContext.current
    val owner=LocalLifecycleOwner.current
    val scope=rememberCoroutineScope()
    val auth=remember(ui.host){AtomicBoolean(false)}
    val currentUi by rememberUpdatedState(ui)
    var consent by remember(ui.host){mutableStateOf(false)}
    var busy by remember{mutableStateOf(false)}
    var sample by remember(ui.host,spec.row){mutableStateOf<B1DirectValueSnapshot?>(null)}
    var draft by remember{mutableStateOf("")}
    var message by remember{mutableStateOf("Confirm offline story mode to read the current setting.")}
    DisposableEffect(owner,ui.host) {
        val listener=LifecycleEventObserver { _,event ->
            if(event==Lifecycle.Event.ON_PAUSE || event==Lifecycle.Event.ON_STOP) {auth.set(false);consent=false;sample=null}
        }
        owner.lifecycle.addObserver(listener)
        onDispose{auth.set(false);owner.lifecycle.removeObserver(listener)}
    }
    fun run(apply:Boolean) {
        if(busy || !consent) return
        val prior=sample
        val value=spec.parse(draft)
        if(apply && (prior==null || value==null || !spec.accepts(value))) return
        val host=ui.host
        busy=true
        scope.launch {
            try {
                val wifi=ManagerLan.wifi(context) ?: error("Wi-Fi unavailable")
                fun allowed()=auth.get() && currentUi.hostConfirmed && currentUi.host==host &&
                    ManagerLan.wifi(context)?.network==wifi.network && ManagerLan.onSubnet(context,host)
                check(allowed()) {"Confirm PS5 and offline story mode"}
                val result=withContext(Dispatchers.IO) {
                    SocketPipe(host,timeoutMs=3500,socket=wifi.network.socketFactory.createSocket()).use {
                        val d=MenuDiagnostics(it)
                        if(apply) d.changeB1DirectValue(prior!!,value!!,::allowed) else d.readB1DirectValue(spec,::allowed)
                    }
                }
                if(!allowed()) { sample=null; return@launch }
                sample=if(result.receipt?.outcome==B1DirectOutcome.UNCONFIRMED) null else result
                draft=if(spec.kind==4) result.value.toString() else spec.display(result.value)
                message=when(result.receipt?.outcome) {
                    B1DirectOutcome.CONSUMED -> "Original action consumed. Verify the gameplay effect."
                    B1DirectOutcome.UNCONFIRMED -> "Action unconfirmed. Check the game before retrying."
                    null -> if(apply) "Original setting readback confirmed. Verify effect in game." else "Original setting read."
                }
            } catch(e:CancellationException){throw e}
            catch(e:Exception){sample=null;message=e.message ?: "Setting request failed";auth.set(false);consent=false}
            finally{
                busy=false
                // A read and subsequent edits belong to the same visible screen session.
                // A one-shot action still requires renewed authorization; no automatic retries.
                if(apply && spec.trigger!=null) {auth.set(false);consent=false}
            }
        }
    }
    LaunchedEffect(consent,ui.host,spec.row) {
        if(consent && auth.get() && sample==null && !busy && ui.hostConfirmed) run(false)
    }
    BackHandler{if(busy){auth.set(false);consent=false;sample=null}else onBack()}
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(14.dp),
        verticalArrangement=Arrangement.spacedBy(8.dp)) {
        PageHeading(Icons.Outlined.Settings,"Direct setting")
        GhostButton("Back",{if(busy){auth.set(false);consent=false}else onBack()})
        Text(spec.label,color=Cyan)
        Text("No virtual controller. Uses the original setting and range.",color=Muted)
        Row(verticalAlignment=Alignment.CenterVertically) {
            Checkbox(consent,{consent=it;auth.set(it);if(!it) sample=null},enabled=!busy)
            Text("I am in offline story mode")
        }
        NeonButton("Refresh current value",{run(false)},Modifier.fillMaxWidth(),enabled=consent && !busy && ui.hostConfirmed)
        Text("Current: "+(sample?.let{spec.display(it.value)} ?: "Unknown"),color=Cyan)
        if(spec.kind==4) {
            spec.choices.forEachIndexed { index,label ->
                GhostButton((if(draft==index.toString()) "✓ " else "")+label,{draft=index.toString()},enabled=!busy && sample!=null)
            }
        } else {
            Text("Range: ${spec.display(spec.min)} to ${spec.display(spec.max)} · Step ${spec.display(spec.step)}",color=Muted)
            OutlinedTextField(draft,{draft=it.take(12)},label={Text("Value")},modifier=Modifier.fillMaxWidth(),singleLine=true,enabled=sample!=null && !busy,colors=fieldColors())
            Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                GhostButton("−",{draft=spec.display(((spec.parse(draft) ?: spec.min)-spec.step).coerceAtLeast(spec.min))},enabled=sample!=null && !busy)
                GhostButton("+",{draft=spec.display(((spec.parse(draft) ?: spec.min)+spec.step).coerceAtMost(spec.max))},enabled=sample!=null && !busy)
            }
        }
        NeonButton(if(busy)"Working…" else if(spec.trigger!=null) "Execute selected action" else "Apply",{run(true)},Modifier.fillMaxWidth(),
            enabled=consent && !busy && ui.hostConfirmed && sample!=null && spec.parse(draft)!=null)
        Text(message,color=Muted)
    }
}
