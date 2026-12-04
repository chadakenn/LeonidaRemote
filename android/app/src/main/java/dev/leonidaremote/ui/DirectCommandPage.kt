package dev.leonidaremote.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Gamepad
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

/** Direct original script mailbox client. No controller session or background command retries. */
@Composable
internal fun DirectCommandPage(ui: AppUi, studio: B1StudioTarget? = null, action: B1DirectAction? = null, animation: B1QuickAnimation? = null, wardrobe: B1WardrobeEntry? = null, effect:B1Effect?=null, prop:B1FavoriteObject?=null, guard:Boolean=false, location:B1Location?=null, spawnPed:Boolean=false, entity:B1EntitySlot?=null, entityAction:B1EntityAction?=null, entityNudge:B1EntityNudge?=null,catalogObject:B1CatalogObject?=null, scalePreview:B1ScalePreview?=null, radioWheel:B1RadioWheel?=null, onBack: () -> Unit) {
    require(listOfNotNull(studio,action,animation,wardrobe,effect,prop,location,entity,catalogObject,radioWheel).size==1)
    require(!guard || studio?.kind in listOf(B1StudioKind.CHARACTER,B1StudioKind.WEAPON))
    require(!spawnPed || !guard && studio?.kind==B1StudioKind.CHARACTER)
    require(if(entity==null) entityAction==null && entityNudge==null && scalePreview==null else listOfNotNull(entityAction,entityNudge,scalePreview).size==1)
    val context=LocalContext.current
    val owner=LocalLifecycleOwner.current
    val scope=rememberCoroutineScope()
    val authorization=remember(ui.host) { AtomicBoolean(false) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    val currentUi by rememberUpdatedState(ui)
    DisposableEffect(owner,ui.host) {
        val observer=LifecycleEventObserver { _,event ->
            if(event==Lifecycle.Event.ON_PAUSE || event==Lifecycle.Event.ON_STOP) {
                authorization.set(false)
            }
        }
        owner.lifecycle.addObserver(observer)
        onDispose { authorization.set(false); owner.lifecycle.removeObserver(observer) }
    }
    BackHandler { if(busy) { authorization.set(false) } else onBack() }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal=14.dp),
        verticalArrangement=Arrangement.spacedBy(10.dp)) {
        PageHeading(Icons.Outlined.Gamepad,"Direct PS5 command")
        GhostButton("Back",{ if(busy) { authorization.set(false) } else onBack() })
        Section(studio?.name ?: action?.label ?: animation?.label ?: wardrobe?.label ?: effect?.label ?: prop?.label ?: location?.label ?: catalogObject?.label ?: radioWheel?.label ?: entity!!.label) {
            if(scalePreview!=null) Text("Temporary five-second prop preview. The original editor restores its model data. Not a persistent scale change; keep your connection active.",color=Muted)
            NeonButton(if(busy) "Sending…" else when(studio?.kind) {
                B1StudioKind.VEHICLE -> "Spawn vehicle"
                B1StudioKind.WEAPON -> if(guard) "Give weapon to guards" else "Give weapon"
                B1StudioKind.CHARACTER -> if(guard) "Configure future bodyguards" else if(spawnPed) "Spawn character in world" else "Change model"
                else -> if(animation!=null) "Play animation" else if(wardrobe!=null) "Apply wardrobe item" else if(effect!=null) "Apply effect" else if(prop!=null || catalogObject!=null) "Spawn object" else if(location!=null) "Teleport" else if(entityAction!=null) entityAction.label else if(entityNudge!=null) entityNudge.label else if(scalePreview!=null) scalePreview.label else if(radioWheel!=null) radioWheel.label else "Execute action"
            },{
                if(!busy && ui.hostConfirmed && !ui.simulator && !ui.busy && !ui.discovering && owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
                    authorization.set(true)
                    val host=ui.host
                    busy=true
                    scope.launch {
                        try {
                            val wifi=ManagerLan.wifi(context) ?: error("Wi-Fi unavailable")
                            fun allowed()=authorization.get() && currentUi.hostConfirmed && !currentUi.simulator && currentUi.host==host &&
                                ManagerLan.wifi(context)?.network==wifi.network && ManagerLan.onSubnet(context,host)
                            check(allowed()) { "Confirm PS5 connection and offline story mode" }
                            val receipt=withContext(Dispatchers.IO) {
                                SocketPipe(host,timeoutMs=3500,socket=wifi.network.socketFactory.createSocket()).use {
                                    val diagnostics=MenuDiagnostics(it)
                                    if(guard && studio?.kind==B1StudioKind.CHARACTER) {
                                        diagnostics.configureB1GuardModel(studio,::allowed)
                                        null
                                    } else if(guard && studio?.kind==B1StudioKind.WEAPON) diagnostics.executeB1GuardWeapon(studio,::allowed)
                                    else if(spawnPed && studio!=null) diagnostics.executeB1SpawnPed(studio,::allowed)
                                    else if(studio!=null) diagnostics.executeB1DirectStudio(studio,::allowed)
                                    else if(animation!=null) diagnostics.executeB1QuickAnimation(animation,::allowed)
                                    else if(wardrobe!=null) diagnostics.executeB1DirectWardrobe(wardrobe,::allowed)
                                    else if(effect!=null) diagnostics.executeB1Effect(effect,::allowed)
                                    else if(prop!=null) diagnostics.executeB1FavoriteObject(prop,::allowed)
                                    else if(catalogObject!=null) diagnostics.executeB1CatalogObject(catalogObject,::allowed)
                                    else if(location!=null) diagnostics.executeB1Location(location,::allowed)
                                    else if(radioWheel!=null) diagnostics.configureB1RadioWheel(radioWheel,::allowed)
                                    else if(entity!=null && scalePreview!=null) diagnostics.previewB1PropScale(entity,scalePreview,::allowed)
                                    else if(entity!=null && entityNudge!=null) diagnostics.executeB1EntityNudge(entity,entityNudge,::allowed)
                                    else if(entity!=null) diagnostics.executeB1EntityAction(entity,requireNotNull(entityAction),::allowed)
                                    else diagnostics.executeB1DirectAction(action!!,::allowed)
                                }
                            }
                            message=if(receipt==null) "Guard model configuration read back successfully. Spawn guards separately; the player model is unchanged."
                            else if(receipt.outcome==B1DirectOutcome.CONSUMED)
                                if(scalePreview!=null) "Temporary scale preview ended; original restoration state confirmed." else if(radioWheel!=null) "Original station setting confirmed. Select the custom station in your vehicle." else "Original game script consumed the request. Verify the result in game."
                            else "Request sent, but consumption not confirmed. Check the game; no automatic retry."
                        } catch(e:CancellationException) { throw e }
                        catch(e:Exception) { message=(e.message ?: "Direct command failed")+". If a command was sent, verify before trying again." }
                        finally { busy=false; authorization.set(false) }
                    }
                }
            },Modifier.fillMaxWidth(),enabled=ui.hostConfirmed && !ui.simulator && !busy && !ui.busy && !ui.discovering)
            if(message.isNotBlank()) Text(message,color=Muted)
        }
    }
}
