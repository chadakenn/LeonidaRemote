package dev.leonidaremote.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.leonidaremote.AppUi
import dev.leonidaremote.research.*
import kotlinx.coroutines.*
import java.io.File

@Composable
internal fun DirectWardrobePage(ui: AppUi,file: File?,onBack: () -> Unit) {
    val focus = LocalFavoriteFocus.current?.takeIf { it.group == FavoriteGroup.WARDROBE }
    var data by remember(file) { mutableStateOf<B1WardrobeLibrary?>(null) }
    var message by remember(file) { mutableStateOf("Reading original wardrobe resources…") }
    var selected by remember { mutableStateOf<B1WardrobeEntry?>(null) }
    var outfits by remember(focus) { mutableStateOf(focus?.id?.startsWith("OUTFIT:") == true) }
    var query by remember { mutableStateOf("") }
    var offset by remember { mutableIntStateOf(0) }
    var adjustment by remember { mutableStateOf<Boolean?>(null) }
    val adjust=adjustment
    if(adjust!=null) {
        DirectWardrobeAdjustments(ui,adjust,data?.variantNames.orEmpty()) { adjustment=null }
        return
    }
    val target=selected
    if(target!=null) {
        DirectCommandPage(ui,wardrobe=target) { selected=null }
        return
    }
    LaunchedEffect(file) {
        try {
            data=withContext(Dispatchers.IO) {
                requireNotNull(file) { "Import the original release ZIP first" }.inputStream().use { B1WardrobeLibrary.importElf(it) }
            }
            message="12,337 garments · 1,404 outfits"
        } catch(e:CancellationException) { throw e }
        catch(e:Exception) { message=e.message ?: "Wardrobe import failed" }
    }
    BackHandler(onBack=onBack)
    val rows=remember(data,outfits,query,focus) {
        val entries=if(outfits) data?.outfits.orEmpty() else data?.garments.orEmpty()
        entries.filter { (focus == null || focus.id == "${it.kind.name}:${it.hash}") && (it.label.contains(query.trim(),true) || it.identifier.contains(query.trim(),true)) }
    }
    LazyColumn(Modifier.fillMaxSize(),contentPadding=PaddingValues(14.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
        item {
            PageHeading(Icons.Outlined.Person,"Direct Outfit Studio")
            GhostButton(if (focus != null) "Back to favorites" else "Back to mods",onBack)
            Text(message,color=Cyan)
            GhostButton("Body adjustments",{adjustment=true})
            GhostButton("Worn clothing variants",{adjustment=false})
            Text("The original game script checks whether the selected item works on your current model. Not every catalog garment fits every character.",color=Muted)
            Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                FilterChip(!outfits,{outfits=false;offset=0},{Text("Garments")})
                FilterChip(outfits,{outfits=true;offset=0},{Text("Ready outfits")})
            }
            OutlinedTextField(query,{query=it.take(160);offset=0},label={Text("Search name or original ID")},modifier=Modifier.fillMaxWidth(),singleLine=true,colors=fieldColors())
            Text("${rows.size} matching entries",color=Muted)
        }
        items(rows.drop(offset).take(50),key={it.hash}) { entry ->
            FavoriteActionRow(FavoriteGroup.WARDROBE, "${entry.kind.name}:${entry.hash}", entry.label, { selected=entry })
        }
        item {
            Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                if(offset>0) GhostButton("Previous",{offset=(offset-50).coerceAtLeast(0)})
                if(offset+50<rows.size) GhostButton("Next",{offset+=50})
            }
        }
    }
}
