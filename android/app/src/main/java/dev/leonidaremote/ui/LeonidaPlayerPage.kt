package dev.leonidaremote.ui

import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import dev.leonidaremote.AppUi
import dev.leonidaremote.ConsoleConfigFtp
import dev.leonidaremote.ManagerLan
import dev.leonidaremote.compatibility.LeonidaPlayer
import dev.leonidaremote.compatibility.PlayerTrack
import dev.leonidaremote.compatibility.readBytesBounded
import dev.leonidaremote.loader.ByteSource
import dev.leonidaremote.research.MenuDiagnostics
import dev.leonidaremote.research.SocketPipe
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

@Composable
internal fun LeonidaPlayerPage(ui: AppUi, onBack: () -> Unit) {
    val context=LocalContext.current
    val owner=LocalLifecycleOwner.current
    val scope=rememberCoroutineScope()
    val current by rememberUpdatedState(ui)
    val consent=remember { AtomicBoolean(false) }
    var busy by remember { mutableStateOf(false) }
    var port by remember { mutableIntStateOf(1337) }
    var tracks by remember { mutableStateOf<List<PlayerTrack>>(emptyList()) }
    var uri by remember { mutableStateOf<Uri?>(null) }
    var filename by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("Add your own MP3s to Leonida Player. Play or rescan them from the original PS5 menu.") }
    DisposableEffect(owner) {
        val observer=LifecycleEventObserver { _,event -> if(event==Lifecycle.Event.ON_PAUSE || event==Lifecycle.Event.ON_STOP)consent.set(false) }
        owner.lifecycle.addObserver(observer)
        onDispose { consent.set(false);owner.lifecycle.removeObserver(observer) }
    }
    val choose=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { selected ->
        uri=selected
        filename=selected?.let { source -> context.contentResolver.query(source,arrayOf(OpenableColumns.DISPLAY_NAME),null,null,null)?.use {
            if(it.moveToFirst())it.getString(0) else null
        } } ?: "Track.mp3"
    }
    fun operation(add: Boolean) {
        if(busy || ui.busy || ui.discovering || !ui.hostConfirmed || ui.simulator) return
        val host=ui.host;val profile=ui.originalRelease?.profile ?: return
        val selected=uri
        if(add && selected==null)return
        consent.set(true);busy=true
        fun allowed()=consent.get() && current.host==host && current.hostConfirmed && !current.simulator &&
            !current.busy && !current.discovering && current.originalRelease?.profile?.loaderSha256==profile.loaderSha256 &&
            ManagerLan.onSubnet(context,host)
        scope.launch {
            try {
                val result=withContext(Dispatchers.IO) {
                    LeonidaPlayer.requireProfile(profile)
                    require(allowed()) { "Confirm your PS5 connection on home Wi-Fi" }
                    val wifi=ManagerLan.wifi(context) ?: error("Wi-Fi unavailable")
                    SocketPipe(host,socket=wifi.network.socketFactory.createSocket()).use {
                        val identity=MenuDiagnostics(it).locate()
                        require(identity.menuFingerprintMatch && identity.menuVersion=="v0.5b") { "Running Leonida does not match your v0.5b original" }
                    }
                    require(allowed()) { "Console session changed" }
                    if(add) {
                        val temporary=File.createTempFile("player-import-", ".mp3",context.cacheDir)
                        try {
                            context.contentResolver.openInputStream(requireNotNull(selected))!!.use { input ->
                                temporary.outputStream().use { it.write(input.readBytesBounded(LeonidaPlayer.MAX_BYTES.toInt())) }
                            }
                            val source=ByteSource(temporary.length()) { temporary.inputStream() }
                            LeonidaPlayer.validateMp3(source)
                            ConsoleConfigFtp.playerLibrary(context,host,port) { files ->
                                val stored=LeonidaPlayer.add(files,filename,source,::allowed)
                                stored.filename to LeonidaPlayer.list(files)
                            }
                        } finally { temporary.delete() }
                    } else ConsoleConfigFtp.playerLibrary(context,host,port) { null to LeonidaPlayer.list(it) }
                }
                tracks=result.second
                message=if(result.first!=null) "Song added and verified. Use Rescan in the original Player menu to refresh the library."
                    else "${tracks.size} MP3s found in Leonida Player. Playback is controlled from the original menu."
                if(add) { uri=null;filename="" }
            } catch(e:kotlinx.coroutines.CancellationException) { throw e }
            catch(e:Exception) { message="${e.message ?: "Player connection failed"}. No playback command was sent." }
            finally { busy=false;consent.set(false) }
        }
    }
    BackHandler { if(busy)consent.set(false) else onBack() }
    LazyColumn(Modifier.fillMaxSize(),contentPadding=PaddingValues(14.dp),verticalArrangement=Arrangement.spacedBy(10.dp)) {
        item {
            PageHeading(Icons.Outlined.MusicNote,"Leonida Player")
            GhostButton("Back to mods", { if(busy)consent.set(false) else onBack() })
            Text(message,color=Muted)
            Text("Experimental library transfers. Existing music is kept. Choose an MP3 up to 64 MiB, then rescan in the original Player menu.",color=Muted)
            Row {
                androidx.compose.material3.FilterChip(port==1337,{port=1337},{Text("etaHEN FTP")},enabled=!busy)
                androidx.compose.material3.FilterChip(port==2121,{port=2121},{Text("ftpsrv")},enabled=!busy)
            }
            GhostButton("Refresh Player library", {operation(false)},enabled=ui.hostConfirmed && !ui.busy && !ui.discovering && !busy)
            GhostButton("Choose MP3", {choose.launch(arrayOf("audio/mpeg","audio/mp3","application/octet-stream"))},enabled=!busy)
            if(uri!=null) { Text(filename,color=Cyan);NeonButton(if(busy)"Adding…" else "Add to PS5 Player", {operation(true)},
                enabled=ui.hostConfirmed && !ui.busy && !ui.discovering && !busy) }
            if(!ui.hostConfirmed) Text("Connect your PS5 in Setup to manage its music.",color=Muted)
        }
        items(tracks,key={it.filename}) { track -> Text("${track.filename} · ${track.size/1024} KiB",color=Cyan) }
    }
}
