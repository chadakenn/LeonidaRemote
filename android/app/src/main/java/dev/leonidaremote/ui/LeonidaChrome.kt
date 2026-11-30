package dev.leonidaremote.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SportsEsports
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.leonidaremote.AppUi
import dev.leonidaremote.R
import dev.leonidaremote.Tab

internal val Bg = Color(0xFF07060E)
internal val Card = Color(0xFF141226)
internal val CardRaised = Color(0xFF16132C)
internal val Purple = Color(0xFFC15CFF)
internal val PurpleDeep = Color(0xFF7A3CFF)
internal val Cyan = Color(0xFF2EE6FF)
internal val Muted = Color(0xFFB7B0D0)
internal val Warn = Color(0xFFFFC36B)
internal val Line = Color(0xFF2C2748)

internal val NeonEdge = Brush.linearGradient(listOf(Color(0xFF9B4DFF), Cyan, Purple))
internal val CardFill = Brush.linearGradient(listOf(Color(0xFF1A1240), Color(0xFF12102A), Color(0xFF0E1630)))

internal val LeonidaFamily = FontFamily(
    Font(R.font.montserrat_semibold, FontWeight.SemiBold, FontStyle.Normal),
    Font(R.font.montserrat_extrabold_italic, FontWeight.ExtraBold, FontStyle.Italic),
)

private val CardShape = RoundedCornerShape(22.dp)
private val BarShape = RoundedCornerShape(28.dp)

@Composable
internal fun fieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = Cyan,
    unfocusedBorderColor = Line,
    focusedTextColor = Color.White,
    unfocusedTextColor = Color.White,
    cursorColor = Cyan,
    focusedLabelColor = Cyan,
    unfocusedLabelColor = Muted,
    focusedContainerColor = Color(0xFF100E1C),
    unfocusedContainerColor = Color(0xFF100E1C),
)

@Composable
internal fun cyanSwitchColors() = SwitchDefaults.colors(
    checkedThumbColor = Color.White,
    checkedTrackColor = Cyan,
    checkedBorderColor = Color.Transparent,
    uncheckedThumbColor = Color.White,
    uncheckedTrackColor = Color(0xFF3E3A4E),
    uncheckedBorderColor = Color.Transparent,
)

@Composable
internal fun LeonidaHeader(simulator: Boolean, onToggleDemo: () -> Unit, collapse: Float = 0f) {
    val fraction = collapse.coerceIn(0f, 1f)
    Box(Modifier.fillMaxWidth().height(lerp(210.dp, 92.dp, fraction)).clipToBounds()) {
        Image(
            painterResource(R.drawable.header_city),
            contentDescription = null,
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop,
            alignment = Alignment.Center,
        )
        Box(
            Modifier.fillMaxSize().background(
                Brush.horizontalGradient(
                    0f to Color(0xF007060E),
                    0.46f to Color(0x9907060E),
                    1f to Color.Transparent,
                ),
            ),
        )
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    0f to Color(0x6607060E),
                    0.45f to Color.Transparent,
                    0.78f to Color(0xCC07060E),
                    1f to Bg,
                ),
            ),
        )
        Column(Modifier.statusBarsPadding().padding(start = 18.dp, top = 6.dp, end = 16.dp)) {
            Text(
                "LEONIDA",
                color = Cyan,
                fontFamily = LeonidaFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = lerp(15.sp, 12.sp, fraction),
                letterSpacing = 3.2.sp,
            )
            Text(
                "Remote",
                color = Color.White,
                fontFamily = LeonidaFamily,
                fontWeight = FontWeight.ExtraBold,
                fontStyle = FontStyle.Italic,
                fontSize = lerp(40.sp, 22.sp, fraction),
                lineHeight = lerp(42.sp, 24.sp, fraction),
            )
            if (fraction < 0.65f) {
                Box(
                    Modifier.padding(start = 6.dp).width(84.dp).height(4.dp).rotate(-8f).background(
                        Brush.horizontalGradient(listOf(Color(0xFFD06BFF), Color(0x00D06BFF))),
                        RoundedCornerShape(4.dp),
                    ),
                )
                Spacer(Modifier.height(8.dp))
            } else {
                Spacer(Modifier.height(4.dp))
            }
            DemoPill(simulator, onToggleDemo)
        }
    }
}

@Composable
private fun DemoPill(simulator: Boolean, onToggle: () -> Unit) {
    val shape = RoundedCornerShape(50)
    val edge = if (simulator) Brush.linearGradient(listOf(PurpleDeep, Purple)) else Brush.linearGradient(listOf(Cyan, Color(0xFF3D7CFF)))
    Row(
        Modifier.clip(shape).border(1.4.dp, edge, shape).clickable(onClick = onToggle).padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(14.dp).border(1.4.dp, Color.White, CircleShape))
        Text(
            if (simulator) "Demo mode" else "LAN mode",
            color = Color.White,
            fontSize = 13.sp,
            modifier = Modifier.padding(start = 8.dp),
        )
    }
}

internal data class LinkStatus(val label: String, val color: Color)

internal fun linkStatus(ui: AppUi): LinkStatus {
    if (ui.simulator) return LinkStatus("Not connected", Color(0xFF8E89A4))
    if (ui.probe?.detected == true) return LinkStatus("Manager reachable", Cyan)
    if (ui.debugger?.reachable == true) return LinkStatus("Debugger reachable", Cyan)
    return LinkStatus("Not connected", Color(0xFF8E89A4))
}

@Composable
internal fun ConnectionCard(ui: AppUi, onConnect: () -> Unit) {
    val status = linkStatus(ui)
    NeonCard(Modifier.fillMaxWidth()) {
        Row(Modifier.padding(horizontal = 10.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Image(
                painterResource(R.drawable.ps5_console),
                contentDescription = "PlayStation 5 console",
                modifier = Modifier.width(112.dp).height(74.dp).clip(RoundedCornerShape(14.dp)),
                contentScale = ContentScale.Crop,
                alignment = Alignment.CenterStart,
            )
            Box(
                Modifier.padding(horizontal = 8.dp).width(2.dp).height(42.dp).background(
                    Brush.verticalGradient(listOf(Purple, Cyan)),
                ),
            )
            Column(Modifier.weight(1f)) {
                Text("PlayStation 5", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 2.dp)) {
                    Box(Modifier.size(8.dp).background(status.color, CircleShape))
                    Text(status.label, color = Muted, fontSize = 13.sp, modifier = Modifier.padding(start = 6.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            ConnectChip(onConnect, enabled = !ui.busy)
        }
    }
}

@Composable
private fun ConnectChip(onClick: () -> Unit, enabled: Boolean) {
    val shape = RoundedCornerShape(50)
    Box(
        Modifier.clip(shape).border(1.6.dp, if (enabled) Cyan else Line, shape).clickable(enabled = enabled, onClick = onClick).padding(horizontal = 16.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text("Connect", color = if (enabled) Color.White else Muted, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
    }
}

@Composable
internal fun NeonCard(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Box(
        modifier.shadow(10.dp, CardShape, ambientColor = Purple.copy(alpha = 0.28f), spotColor = Cyan.copy(alpha = 0.18f))
            .background(NeonEdge, CardShape)
            .padding(1.4.dp),
    ) {
        Box(Modifier.fillMaxWidth().background(CardFill, CardShape)) { content() }
    }
}

@Composable
internal fun Section(title: String, body: @Composable ColumnScope.() -> Unit) {
    NeonCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, color = Purple, fontWeight = FontWeight.Bold)
            body()
        }
    }
}

@Composable
internal fun PageHeading(icon: ImageVector, title: String) {
    Row(Modifier.fillMaxWidth().padding(bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, contentDescription = null, tint = Cyan, modifier = Modifier.size(26.dp))
        Text(title, color = Color.White, fontWeight = FontWeight.Black, fontSize = 22.sp, modifier = Modifier.padding(start = 8.dp))
        Box(
            Modifier.padding(start = 10.dp, top = 6.dp).weight(1f).height(3.dp).background(
                Brush.horizontalGradient(listOf(Purple, Color.Transparent)),
            ),
        )
    }
}

@Composable
internal fun NeonButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier,
        shape = RoundedCornerShape(50),
        colors = ButtonDefaults.buttonColors(
            containerColor = PurpleDeep,
            contentColor = Color.White,
            disabledContainerColor = Color(0xFF2A2444),
            disabledContentColor = Muted,
        ),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Text(text, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
internal fun GhostButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val shape = RoundedCornerShape(50)
    Box(
        modifier.clip(shape).border(1.dp, Line, shape).clickable(enabled = enabled, onClick = onClick).padding(horizontal = 14.dp, vertical = 8.dp),
    ) {
        Text(text, color = if (enabled) Color.White else Muted, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
    }
}

private data class NavItem(val tab: Tab, val label: String, val icon: ImageVector)

private val NavItems = listOf(
    NavItem(Tab.SETUP, "Setup", Icons.Outlined.Settings),
    NavItem(Tab.DASHBOARD, "Dashboard", Icons.Outlined.GridView),
    NavItem(Tab.PAYLOADS, "Payloads", Icons.Outlined.Code),
    NavItem(Tab.MODS, "Mods", Icons.Outlined.SportsEsports),
    NavItem(Tab.UPDATES, "Updates", Icons.Outlined.Download),
)

@Composable
internal fun LeonidaBottomBar(selected: Tab, onSelect: (Tab) -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier
            .padding(horizontal = 12.dp)
            .fillMaxWidth()
            .fillMaxHeight()
            .shadow(12.dp, BarShape, ambientColor = Purple.copy(alpha = 0.45f), spotColor = Cyan.copy(alpha = 0.2f))
            .border(1.4.dp, NeonEdge, BarShape)
            .clip(BarShape)
            .background(Color(0xFF100E22))
            .padding(horizontal = 4.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        NavItems.forEach { item ->
            val on = selected == item.tab
            Column(
                Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(18.dp)).clickable { onSelect(item.tab) }.background(
                    if (on) Brush.linearGradient(listOf(Color(0xFF8A4BFF), Color(0xFF5A2AD8))) else Brush.linearGradient(listOf(Color.Transparent, Color.Transparent)),
                ),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Icon(item.icon, contentDescription = item.label, tint = if (on) Cyan else Color.White, modifier = Modifier.size(18.dp))
                Text(item.label, color = Color.White, fontSize = 10.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Medium, maxLines = 1)
            }
        }
    }
}
