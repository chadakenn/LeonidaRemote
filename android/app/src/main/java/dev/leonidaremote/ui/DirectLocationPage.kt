package dev.leonidaremote.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.leonidaremote.AppUi
import dev.leonidaremote.research.*
import kotlinx.coroutines.*
import java.io.File

@Composable
internal fun DirectLocationPage(ui:AppUi,file:File?,onBack:()->Unit) {
    val focus = LocalFavoriteFocus.current?.takeIf { it.group == FavoriteGroup.LOCATION }
    var data by remember(file) { mutableStateOf<List<B1Location>>(emptyList()) }
    var message by remember(file) { mutableStateOf("Reading original teleport locations…") }
    var selected by remember { mutableStateOf<B1Location?>(null) }
    var kind by remember { mutableStateOf(B1LocationKind.PLACE) }
    var query by remember { mutableStateOf("") }
    val target=selected
    if(target!=null) {
        DirectCommandPage(ui,location=target) { selected=null }
        return
    }
    LaunchedEffect(file) {
        try {
            data=withContext(Dispatchers.IO) {
                requireNotNull(file) {"Import the original release ZIP first"}.inputStream().use { B1LocationLibrary.importElf(it) }
            }
            message="${data.size} original game destinations"
        } catch(e:CancellationException) { throw e }
        catch(e:Exception) { message=e.message ?: "Location library import failed" }
    }
    BackHandler(onBack=onBack)
    val rows=remember(data,kind,query,focus) {
        data.filter { (if (focus != null) focus.id == it.ordinal.toString() else it.kind==kind && (it.label.contains(query.trim(),true) || it.detail.contains(query.trim(),true))) }
    }
    LazyColumn(Modifier.fillMaxSize(),contentPadding=PaddingValues(14.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
        item {
            PageHeading(Icons.Outlined.Place,"Teleport destinations")
            GhostButton(if (focus != null) "Back to favorites" else "Back",onBack)
            Text(message,color=Cyan)
            Text("Select an original in-game destination. The script handles ground-height and heading conventions.",color=Muted)
            B1LocationKind.values().forEach { category ->
                FilterChip(kind==category,{kind=category},{Text("${category.label} (${category.count})")})
            }
            OutlinedTextField(query,{query=it.take(160)},label={Text("Search destinations")},modifier=Modifier.fillMaxWidth(),singleLine=true,colors=fieldColors())
            Text("${rows.size} matches",color=Muted)
        }
        items(rows,key={it.ordinal}) { entry ->
            FavoriteActionRow(FavoriteGroup.LOCATION, entry.ordinal.toString(), entry.label, { selected=entry })
            if(entry.detail.isNotBlank()) Text(entry.detail,color=Muted)
        }
    }
}
