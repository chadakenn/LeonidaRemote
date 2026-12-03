package dev.leonidaremote.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.leonidaremote.AppUi
import dev.leonidaremote.research.*
import kotlinx.coroutines.*
import java.io.File

@Composable
internal fun DirectObjectPage(ui:AppUi,file:File?,onBack:()->Unit) {
    var data by remember(file) { mutableStateOf<List<B1FavoriteObject>>(emptyList()) }
    var message by remember(file) { mutableStateOf("Reading original favorite objects…") }
    var selected by remember { mutableStateOf<B1FavoriteObject?>(null) }
    var action by remember { mutableStateOf<B1DirectAction?>(null) }
    var query by remember { mutableStateOf("") }
    val target=selected
    val command=action
    if(target!=null) {
        DirectCommandPage(ui,prop=target) { selected=null }
        return
    }
    if(command!=null) {
        DirectCommandPage(ui,action=command) { action=null }
        return
    }
    LaunchedEffect(file) {
        try {
            data=withContext(Dispatchers.IO) {
                requireNotNull(file) {"Import the original release ZIP first"}.inputStream().use { B1ObjectLibrary.importElf(it) }
            }
            message="${data.size} original favorite objects"
        } catch(e:CancellationException) { throw e }
        catch(e:Exception) { message=e.message ?: "Object library import failed" }
    }
    BackHandler(onBack=onBack)
    val rows=remember(data,query) {
        data.filter { it.label.contains(query.trim(),true) }
    }
    LazyColumn(Modifier.fillMaxSize(),contentPadding=PaddingValues(14.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
        item {
            PageHeading(Icons.Outlined.GridView,"Object Studio")
            GhostButton("Back",onBack)
            Text(message,color=Cyan)
            Text("Favorite-object spawning only. The full entity database and object editing are not mapped yet.",color=Muted)
            GhostButton("Delete last object",{action=B1DirectAction.DELETE_LAST_OBJECT})
            GhostButton("Delete all objects",{action=B1DirectAction.DELETE_ALL_OBJECTS})
            OutlinedTextField(query,{query=it.take(160)},label={Text("Search favorite objects")},modifier=Modifier.fillMaxWidth(),singleLine=true,colors=fieldColors())
            Text("${rows.size} matches",color=Muted)
        }
        items(rows,key={it.index}) { prop -> GhostButton(prop.label,{selected=prop}) }
    }
}
