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
    val focus = LocalFavoriteFocus.current?.takeIf { it.group == FavoriteGroup.OBJECT }
    var data by remember(file) { mutableStateOf<List<B1FavoriteObject>>(emptyList()) }
    var catalog by remember(file) { mutableStateOf<List<B1ObjectCategory>>(emptyList()) }
    var message by remember(file) { mutableStateOf("Reading original object libraries…") }
    var all by remember(focus) { mutableStateOf(focus?.id?.startsWith("preset:") != true) }
    var category by remember { mutableStateOf<Int?>(null) }
    var offset by remember { mutableIntStateOf(0) }
    var catalogTarget by remember { mutableStateOf<B1CatalogObject?>(null) }
    var selected by remember { mutableStateOf<B1FavoriteObject?>(null) }
    var action by remember { mutableStateOf<B1DirectAction?>(null) }
    var query by remember { mutableStateOf("") }
    val target=selected
    val command=action
    val original=catalogTarget
    if(original!=null){DirectCommandPage(ui,catalogObject=original){catalogTarget=null};return}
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
            catalog=withContext(Dispatchers.IO) { requireNotNull(file).inputStream().use { B1ObjectCatalog.importElf(it) } }
            message="${catalog.sumOf{it.entries.size}} original objects · ${data.size} favorites"
        } catch(e:CancellationException) { throw e }
        catch(e:Exception) { message=e.message ?: "Object library import failed" }
    }
    BackHandler(onBack=onBack)
    val rows=remember(data,query,focus) {
        data.filter { (focus == null || focus.id == "preset:${it.index}") && it.label.contains(query.trim(),true) }
    }
    val catalogRows=remember(catalog,category,query,focus){
        catalog.filter{category==null || it.index==category}.flatMap{it.entries}.filter{(focus == null || focus.id == "catalog:${it.category}:${it.index}") && it.label.contains(query.trim(),true)}
    }
    LazyColumn(Modifier.fillMaxSize(),contentPadding=PaddingValues(14.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
        item {
            PageHeading(Icons.Outlined.GridView,"Object Studio")
            GhostButton(if (focus != null) "Back to favorites" else "Back",onBack)
            Text(message,color=Cyan)
            Text("Choose any original catalog object. The game-side loader must return the same record before spawning. Experimental.",color=Muted)
            Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                FilterChip(all,{all=true;offset=0},{Text("All objects")})
                FilterChip(!all,{all=false;offset=0},{Text("Original presets")})
            }
            if(all && category!=null) GhostButton("All categories",{category=null;offset=0})
            GhostButton("Delete last object",{action=B1DirectAction.DELETE_LAST_OBJECT})
            GhostButton("Delete all objects",{action=B1DirectAction.DELETE_ALL_OBJECTS})
            OutlinedTextField(query,{query=it.take(160);offset=0},label={Text("Search objects")},modifier=Modifier.fillMaxWidth(),singleLine=true,colors=fieldColors())
            Text("${if(all) catalogRows.size else rows.size} matches",color=Muted)
        }
        if(all && category==null && query.isBlank() && focus == null) {
            items(catalog,key={"category-${it.index}"}) { group -> GhostButton(group.label,{category=group.index;offset=0}) }
        } else if(all) {
            items(catalogRows.drop(offset).take(60),key={"${it.category}-${it.index}"}) { prop -> FavoriteActionRow(FavoriteGroup.OBJECT, "catalog:${prop.category}:${prop.index}", prop.label, { catalogTarget=prop }) }
            item {
                Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                    if(offset>0) GhostButton("Previous",{offset=(offset-60).coerceAtLeast(0)})
                    if(offset+60<catalogRows.size) GhostButton("Next",{offset+=60})
                }
            }
        } else items(rows,key={it.index}) { prop -> FavoriteActionRow(FavoriteGroup.OBJECT, "preset:${prop.index}", prop.label, { selected=prop }) }
    }
}
