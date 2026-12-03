package dev.leonidaremote.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Person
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
internal fun DirectWardrobeAdjustments(ui: AppUi,body: Boolean,variantNames: Map<Int,String>,onBack: () -> Unit) {
    val context=LocalContext.current
    val owner=LocalLifecycleOwner.current
    val scope=rememberCoroutineScope()
    val authorized=remember(ui.host) { AtomicBoolean(false) }
    val currentUi by rememberUpdatedState(ui)
    var consent by remember(ui.host) { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var bodySnapshot by remember(ui.host) { mutableStateOf<B1BodySnapshot?>(null) }
    var wornSnapshot by remember(ui.host) { mutableStateOf<B1WornSnapshot?>(null) }
    var message by remember { mutableStateOf("Refresh the current character's actual options.") }
    var expanded by remember { mutableStateOf<Int?>(null) }
    DisposableEffect(owner,ui.host) {
        val listener=LifecycleEventObserver { _,event ->
            if(event==Lifecycle.Event.ON_PAUSE || event==Lifecycle.Event.ON_STOP) {
                authorized.set(false);consent=false
            }
        }
        owner.lifecycle.addObserver(listener)
        onDispose { authorized.set(false);owner.lifecycle.removeObserver(listener) }
    }
    fun run(option:B1BodyOption?=null,garment:Int?=null,variant:Int?=null) {
        if(busy || !consent) return
        val host=ui.host
        val beforeBody=bodySnapshot
        val beforeWorn=wornSnapshot
        busy=true
        scope.launch {
            try {
                val wifi=ManagerLan.wifi(context) ?: error("Wi-Fi unavailable")
                fun allowed()=authorized.get() && currentUi.hostConfirmed && currentUi.host==host &&
                    ManagerLan.wifi(context)?.network==wifi.network && ManagerLan.onSubnet(context,host)
                check(allowed()) { "Confirm PS5 and offline story mode" }
                val refresh=option==null && garment==null
                if(refresh) {
                    if(body) {
                        bodySnapshot=withContext(Dispatchers.IO) {
                            SocketPipe(host,timeoutMs=3500,socket=wifi.network.socketFactory.createSocket()).use {
                                MenuDiagnostics(it).refreshB1BodyOptions(::allowed)
                            }
                        }
                        message="${bodySnapshot?.categories?.size ?: 0} model-specific body categories"
                    } else {
                        wornSnapshot=withContext(Dispatchers.IO) {
                            SocketPipe(host,timeoutMs=3500,socket=wifi.network.socketFactory.createSocket()).use {
                                MenuDiagnostics(it).refreshB1WornOptions(::allowed)
                            }
                        }
                        message="${wornSnapshot?.garments?.size ?: 0} worn garments with variants"
                    }
                } else {
                    val receipt=withContext(Dispatchers.IO) {
                        SocketPipe(host,timeoutMs=3500,socket=wifi.network.socketFactory.createSocket()).use {
                            val diagnostics=MenuDiagnostics(it)
                            if(body) diagnostics.applyB1BodyOption(requireNotNull(beforeBody),requireNotNull(option),::allowed)
                            else diagnostics.applyB1WornVariant(requireNotNull(beforeWorn),requireNotNull(garment),requireNotNull(variant),::allowed)
                        }
                    }
                    message=if(receipt.outcome==B1DirectOutcome.CONSUMED) "Request consumed. Verify the game and refresh before another change."
                        else "Change unconfirmed. Check the game before retrying."
                    bodySnapshot=null;wornSnapshot=null
                }
            } catch(e:CancellationException) { throw e }
            catch(e:Exception) { message=e.message ?: "Wardrobe request failed";bodySnapshot=null;wornSnapshot=null }
            finally { busy=false;authorized.set(false);consent=false }
        }
    }
    BackHandler { if(busy) { authorized.set(false);consent=false } else onBack() }
    LazyColumn(Modifier.fillMaxSize(),contentPadding=PaddingValues(14.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
        item {
            PageHeading(Icons.Outlined.Person,if(body) "Body adjustments" else "Worn variants")
            GhostButton("Back",{ if(busy) { authorized.set(false);consent=false } else onBack() })
            Text("Model-specific original options. No PBS or TV menu required.",color=Cyan)
            Row(verticalAlignment=Alignment.CenterVertically) {
                Checkbox(consent,{consent=it;authorized.set(it)},enabled=!busy)
                Text("I am in offline story mode")
            }
            NeonButton(if(busy) "Working…" else "Refresh options",{run()},Modifier.fillMaxWidth(),enabled=consent && !busy && ui.hostConfirmed)
            Text(message,color=Muted)
        }
        if(body) {
            items(bodySnapshot?.categories.orEmpty(),key={it.index}) { category ->
                GhostButton("${category.label} (${category.options.size} options)",{expanded=if(expanded==category.index) null else category.index})
                if(expanded==category.index) category.options.forEach { option ->
                    GhostButton((if(option.index==category.current) "✓ " else "")+"Option ${option.index+1}",{run(option=option)},enabled=consent && !busy && ui.hostConfirmed)
                }
            }
        } else {
            items(wornSnapshot?.garments.orEmpty(),key={it.garment}) { garment ->
                GhostButton(garment.label,{expanded=if(expanded==garment.garment) null else garment.garment})
                if(expanded==garment.garment) garment.variants.forEachIndexed { index, variant ->
                    GhostButton(variantNames[variant] ?: "Variant ${index+1} · %08X".format(variant),
                        {run(garment=garment.garment,variant=variant)},enabled=consent && !busy && ui.hostConfirmed)
                }
            }
        }
    }
}
