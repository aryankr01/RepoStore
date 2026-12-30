package com.repostore.app.ui.screens

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.*
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.layout.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.*
import androidx.compose.ui.tooling.preview.Preview
import coil.compose.AsyncImage
import com.repostore.app.ui.theme.*


@Composable
@OptIn(ExperimentalFoundationApi::class)
fun TagCard(open: () -> Unit, hold:(()->Unit)?=null, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.width(ShelfWidth).border(1.5.dp,MaterialTheme.colorScheme.onSurface,CardShape).clip(CardShape).background(MaterialTheme.colorScheme.surface)
        .combinedClickable(role=Role.Button,onClick=open,onLongClick=hold,onLongClickLabel="Repository actions").padding(Edge),
        verticalArrangement=Arrangement.spacedBy(Gap), content=content)
}

@Composable
fun Perforation(color:Color=Ink) {
    Canvas(Modifier.fillMaxWidth().padding(vertical=Regular).height(Hairline)) {
        drawLine(color, Offset.Zero, Offset(size.width,0f), StrokeWidth.toPx(),
            pathEffect=PathEffect.dashPathEffect(floatArrayOf(Small.toPx(), Tiny.toPx())))
    }
}

@Composable
fun AppIcon(id:String, side:Dp, avatar:String?=null, modifier:Modifier=Modifier) {
    val url = avatar?.takeIf { it.startsWith("https://avatars.githubusercontent.com/") }
        ?: "https://avatars.githubusercontent.com/${android.net.Uri.encode(id.substringBefore('/'))}"
    SizedAvatar(url, null, side, modifier.clip(MarkShape), TagColors[id.hashCode().mod(TagColors.size)],displayName(id).take(1).uppercase())
}

@Composable
fun SizedAvatar(url: String, description: String?, side: Dp, modifier: Modifier, color: Color = MaterialTheme.colorScheme.primary, initial:String = "") {
    val context = androidx.compose.ui.platform.LocalContext.current
    val pixels = with(androidx.compose.ui.platform.LocalDensity.current) { side.roundToPx() }
    val request = remember(context, url, pixels) {
        coil.request.ImageRequest.Builder(context).data(url).size(pixels).build()
    }
    var loaded by remember(request) { mutableStateOf(false) }
    Box(modifier.size(side).background(color),contentAlignment=Alignment.Center) {
        if(!loaded) {
            if(initial.isEmpty()) Icon(androidx.compose.material.icons.Icons.Outlined.AccountCircle,null,tint=Ink)
            else Text(initial,color=Ink,style=MaterialTheme.typography.titleMedium)
        }
        AsyncImage(request,description,Modifier.matchParentSize(),onSuccess={ loaded=true })
    }
}

@Composable
fun SegmentedControl(labels: List<String>, selected: Int, choose:(Int)->Unit) {
    val x by animateFloatAsState(selected.toFloat(), if(LocalAppearance.current.reduced) snap() else movement(),label="Segment")
    BoxWithConstraints(Modifier.fillMaxWidth().padding(vertical=Regular).clip(ButtonShape)
        .background(MaterialTheme.colorScheme.surface).padding(Tiny)) {
        val unit=maxWidth / labels.size
        Box(Modifier.matchParentSize().offset { IntOffset((unit*x).roundToPx(),0) }) {
            Box(Modifier.width(unit).fillMaxHeight().background(MaterialTheme.colorScheme.secondaryContainer,ChipShape))
        }
        Row {
            labels.forEachIndexed { i, label ->
                Box(Modifier.weight(1f).heightIn(min=Touch).selectable(i==selected,role=Role.Tab){choose(i)},
                    contentAlignment=Alignment.Center) {
                    Text(label,color=if(i==selected) Ink else MaterialTheme.colorScheme.onSurface)
                }
            }
        }
    }
}

@Composable
fun RepoSwitch(label:String, note:String, checked:Boolean, thumb:Modifier=Modifier, change:(Boolean)->Unit) {
    val view=androidx.compose.ui.platform.LocalView.current
    val calm=LocalAppearance.current.reduced
    val tilt by animateFloatAsState(if(checked) 1f else 0f,if(calm) snap() else movement(),label="Switch label")
    Row(Modifier.fillMaxWidth().heightIn(min=Touch).toggleable(checked,role=Role.Switch,onValueChange={ enabled ->
        view.performHapticFeedback(if(android.os.Build.VERSION.SDK_INT>=34) {
            if(enabled) android.view.HapticFeedbackConstants.TOGGLE_ON else android.view.HapticFeedbackConstants.TOGGLE_OFF
        } else android.view.HapticFeedbackConstants.CLOCK_TICK)
        change(enabled)
    })
        .padding(vertical=Small),verticalAlignment=Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end=Small)) {
            Text(label,color=androidx.compose.ui.graphics.lerp(MaterialTheme.colorScheme.onSurface,MaterialTheme.colorScheme.primary,tilt))
            if(note.isNotEmpty()) Text(note,style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked,null,modifier=thumb,colors=SwitchDefaults.colors(checkedTrackColor=MaterialTheme.colorScheme.secondaryContainer,checkedThumbColor=Ink,
            uncheckedTrackColor=MaterialTheme.colorScheme.surface,
            uncheckedThumbColor=MaterialTheme.colorScheme.onSurface,
            uncheckedBorderColor=MaterialTheme.colorScheme.onSurfaceVariant))
    }
}

@Composable
fun RepoFilterChip(selected:Boolean,onClick:()->Unit,label:@Composable ()->Unit,shape:Shape=ChipShape) {
    FilterChip(selected,onClick,label,Modifier.heightIn(min=Touch),shape=shape,border=null,
        colors=FilterChipDefaults.filterChipColors(containerColor=MaterialTheme.colorScheme.surfaceContainerHigh,selectedContainerColor=MaterialTheme.colorScheme.secondaryContainer,selectedLabelColor=Ink))
}

@Composable
fun EmptyState(title:String, action:String, click:()->Unit, art:@Composable ()->Unit = {}) {
    Column(Modifier.fillMaxWidth().padding(vertical=Wide),horizontalAlignment=Alignment.CenterHorizontally,
        verticalArrangement=Arrangement.spacedBy(Regular)) {
        art()
        Text(title,style=MaterialTheme.typography.titleLarge,textAlign=androidx.compose.ui.text.style.TextAlign.Center)
        PressableButton(click) { Text(action) }
    }
}

@Composable
fun Skeleton() {
    val palette=MaterialTheme.colorScheme
    Column(verticalArrangement=Arrangement.spacedBy(Gap)) {
        repeat(3) {
            Spacer(Modifier.fillMaxWidth().height(DockHeight).background(palette.surface, CardShape))
        }
    }
}

@Preview(name="Night",uiMode=android.content.res.Configuration.UI_MODE_NIGHT_YES,heightDp=1600)
@Composable
private fun ComponentsPreview() {
    val theme=Night
    val context=androidx.compose.ui.platform.LocalContext.current
    val prefs=remember { Appearance(context) }
    CompositionLocalProvider(LocalAppearance provides prefs) {
        MaterialTheme(colorScheme=theme,typography=storeTypography()) {
            Surface(color=theme.background) {
                Column(Modifier.padding(Edge),verticalArrangement=Arrangement.spacedBy(Gap)) {
                    TicketHero({},remember { Tear() },StoreState())
                    TagCard({}) { AppIcon("sample/Example",Touch); Text("Example") }
                    SegmentedControl(listOf("Installed","History"),0){}
                    RepoSwitch("Downloads","Only on Wi-Fi",true){}
                    RepoFilterChip(true,{}, {Text("Media")})
                    EmptyState("Ready","Browse",{})
                    Skeleton()
                }
            }
        }
    }
}

// Original 13-column sprite. Ears, whiskers and tail use whole pixels.
@Composable
fun RepoCat(asleep:Boolean=false, modifier:Modifier=Modifier) {
    val ink = MaterialTheme.colorScheme.onSurface
    Canvas(modifier.size(ProfileSize)) {
        val pixel=size.width/13f
        listOf("..#......#...","..##....##...","..########...","..########...",
            if(asleep) ".#--####--#.." else ".##-####-##..",
            ".####++####.#","..########..#","...######..##","..##########.",
            "..##.##.##...").forEachIndexed { y,row ->
            row.forEachIndexed { x,c ->
                if(c!='.') drawRect(when(c){ '-' -> Ink; '+' -> MatteBlue; else -> if(asleep) Color(0xFFBCC3D4) else Color.White },
                    Offset(pixel*x,pixel*(y+2)),Size(pixel+.5f,pixel+.5f))
            }
        }
        if(asleep) for(i in 0..2) drawRect(ink,Offset((10+i)*pixel,(2-i)*pixel),Size(pixel,pixel))
    }
}

@Composable
fun OfflineNotice() {
    val context=androidx.compose.ui.platform.LocalContext.current
    val manager=remember(context) { context.getSystemService(android.net.ConnectivityManager::class.java) } ?: return
    val offline by produceState(false,manager) {
        fun update() {
            value=manager.getNetworkCapabilities(manager.activeNetwork)
                ?.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_VALIDATED)!=true
        }
        val observer=object:android.net.ConnectivityManager.NetworkCallback() {
            override fun onLost(network:android.net.Network) { update() }
            override fun onCapabilitiesChanged(network:android.net.Network,caps:android.net.NetworkCapabilities) {
                value=!caps.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_VALIDATED)
            }
        }
        manager.registerDefaultNetworkCallback(observer)
        update()
        awaitDispose { manager.unregisterNetworkCallback(observer) }
    }
    if(offline) Text("Offline · Showing saved data",Modifier.fillMaxWidth().padding(horizontal=Edge,vertical=Small),
        style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onBackground)
}
