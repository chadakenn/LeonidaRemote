package dev.leonidaremote.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import dev.leonidaremote.research.*
import kotlinx.coroutines.*
import java.util.concurrent.atomic.AtomicBoolean

@Composable
internal fun DirectEntityPage(ui:AppUi,onBack:()->Unit) {
    val context=LocalContext.current
    val owner=LocalLifecycleOwner.current
    val scope=rememberCoroutineScope()
    val currentUi by rememberUpdatedState(ui)
    val authorization=remember(ui.host){AtomicBoolean(false)}
    var consent by remember(ui.host){mutableStateOf(false)}
    var busy by remember{mutableStateOf(false)}
    var rows by remember(ui.host){mutableStateOf(emptyList<B1EntitySlot>())}
    var selected by remember(ui.host){mutableStateOf<B1EntitySlot?>(null)}
    var pending by remember(ui.host){mutableStateOf<B1EntityAction?>(null)}
    var nudge by remember(ui.host){mutableStateOf<B1EntityNudge?>(null)}
    var scale by remember(ui.host){mutableStateOf<B1ScalePreview?>(null)}
    var message by remember(ui.host){mutableStateOf("Refresh to read the original tracked entity slots.")}
    val target=selected
    val action=pending
    val adjustment=nudge
    val preview=scale
    if(target!=null && (action!=null || adjustment!=null || preview!=null)) {
        DirectCommandPage(ui,entity=target,entityAction=action,entityNudge=adjustment,scalePreview=preview) {
            pending=null;nudge=null;scale=null;selected=null;rows=emptyList()
            message="Refresh after an action to avoid selecting stale records."
            authorization.set(false);consent=false
        }
        return
    }
    DisposableEffect(owner,ui.host) {
        val observer=LifecycleEventObserver { _,event ->
            if(event==Lifecycle.Event.ON_PAUSE || event==Lifecycle.Event.ON_STOP) {
                authorization.set(false);consent=false;rows=emptyList();selected=null
            }
        }
        owner.lifecycle.addObserver(observer)
        onDispose { authorization.set(false);owner.lifecycle.removeObserver(observer) }
    }
    fun back() {
        if(busy){authorization.set(false);consent=false}
        else if(selected!=null)selected=null
        else onBack()
    }
    BackHandler{back()}
    LazyColumn(Modifier.fillMaxSize().padding(horizontal=14.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
        item {
            PageHeading(Icons.Outlined.Gamepad,"World entities")
            GhostButton("Back",{back()})
            Section("Tracked entities") {
                Text("Read the original script's prop, ped, stash and vehicle-history records. Each action rechecks the selected slot before sending.",color=Muted)
                Row(verticalAlignment=Alignment.CenterVertically) {
                    Checkbox(consent,{consent=it;authorization.set(it)},enabled=!busy)
                    Text("I am in offline story mode")
                }
                NeonButton(if(busy)"Reading…" else "Refresh entity list",{
                    if(!busy && consent) {
                        val host=ui.host
                        busy=true;selected=null;rows=emptyList()
                        scope.launch {
                            try {
                                val wifi=ManagerLan.wifi(context) ?: error("Wi-Fi unavailable")
                                fun allowed()=authorization.get() && currentUi.hostConfirmed && currentUi.host==host &&
                                    ManagerLan.wifi(context)?.network==wifi.network && ManagerLan.onSubnet(context,host)
                                check(allowed()){"Confirm PS5 connection and offline story mode"}
                                val result=withContext(Dispatchers.IO) {
                                    SocketPipe(host,timeoutMs=3500,socket=wifi.network.socketFactory.createSocket()).use {
                                        MenuDiagnostics(it).readB1Entities(::allowed)
                                    }
                                }
                                check(allowed()){"Authorization expired"}
                                rows=result
                                message=if(rows.isEmpty())"No tracked entities found." else "${rows.size} tracked slots. Select an entity."
                            } catch(e:CancellationException){throw e}
                            catch(e:Exception){message=e.message ?: "Entity read failed"}
                            finally{busy=false;authorization.set(false);consent=false}
                        }
                    }
                },Modifier.fillMaxWidth(),enabled=ui.hostConfirmed && consent && !busy)
                Text(message,color=Muted)
            }
        }
        if(target!=null) item {
            Section(target.label) {
                B1EntityAction.values().filter{it.supports(target.kind)}.forEach { cmd ->
                    GhostButton(cmd.label,{pending=cmd})
                }
                if(B1EntityNudge.X_PLUS.supports(target.kind)) {
                    Text("Position and rotation",color=Cyan)
                    B1EntityNudge.values().filter{it.supports(target.kind)}.forEach { axis ->
                        GhostButton(axis.label,{nudge=axis})
                    }
                }
                if(target.kind==B1EntityKind.PROP) {
                    Text("Temporary prop scale preview",color=Cyan)
                    B1ScalePreview.values().forEach{option->GhostButton(option.label+" · 5 seconds",{scale=option})}
                }
                Text("Original bounded position and rotation edits and temporary scale previews are experimental. Persistent scaling and attachment editing are not supported.",color=Muted)
            }
        }
        items(rows,key={"${it.kind.name}-${it.index}"}) { row ->
            NeonButton(row.label,{selected=row},Modifier.fillMaxWidth(),enabled=!busy)
        }
        item{Spacer(Modifier.height(16.dp))}
    }
}
