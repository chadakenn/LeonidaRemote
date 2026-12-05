package dev.leonidaremote.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.leonidaremote.AppUi
import dev.leonidaremote.research.*
import kotlinx.coroutines.*
import java.io.File

@Composable
internal fun DirectEffectPage(ui:AppUi,file:File?,onBack:()->Unit) {
    val focus = LocalFavoriteFocus.current?.takeIf { it.group == FavoriteGroup.EFFECT }
    var data by remember(file) { mutableStateOf<List<B1Effect>>(emptyList()) }
    var message by remember(file) { mutableStateOf("Reading original effects…") }
    var selected by remember { mutableStateOf<B1Effect?>(null) }
    var clear by remember { mutableStateOf(false) }
    var category by remember { mutableStateOf(B1EffectCategory.SCREEN) }
    var query by remember { mutableStateOf("") }
    val target=selected
    if(target!=null) {
        DirectCommandPage(ui,effect=target) { selected=null }
        return
    }
    if(clear) {
        DirectCommandPage(ui,action=B1DirectAction.CLEAR_EFFECT) { clear=false }
        return
    }
    LaunchedEffect(file) {
        try {
            data=withContext(Dispatchers.IO) {
                requireNotNull(file) {"Import the original release ZIP first"}.inputStream().use { B1EffectLibrary.importElf(it) }
            }
            message="${data.size} original effects"
        } catch(e:CancellationException) { throw e }
        catch(e:Exception) { message=e.message ?: "Effect resource import failed" }
    }
    BackHandler(onBack=onBack)
    val rows=remember(data,category,query,focus) {
        data.filter { (if (focus != null) focus.id == it.key.toString() else it.category==category && it.label.contains(query.trim(),true)) }
    }
    LazyColumn(Modifier.fillMaxSize(),contentPadding=PaddingValues(14.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
        item {
            PageHeading(Icons.Outlined.Movie,"Post-processing effects")
            GhostButton(if (focus != null) "Back to favorites" else "Back",onBack)
            Text(message,color=Cyan)
            Text("Original effects applied directly by the game. No PBS or TV overlay required.",color=Muted)
            GhostButton("Clear effect",{clear=true})
            B1EffectCategory.values().forEach { cat ->
                FilterChip(category==cat,{category=cat},{Text("${cat.label} (${cat.count})")})
            }
            OutlinedTextField(query,{query=it.take(160)},label={Text("Search effects")},modifier=Modifier.fillMaxWidth(),singleLine=true,colors=fieldColors())
            Text("${rows.size} matches",color=Muted)
        }
        items(rows,key={it.key}) { effect -> FavoriteActionRow(FavoriteGroup.EFFECT, effect.key.toString(), effect.label, { selected=effect }) }
    }
}
