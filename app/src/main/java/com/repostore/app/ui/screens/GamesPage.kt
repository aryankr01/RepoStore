package com.repostore.app.ui.screens

import android.os.Build
import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import com.repostore.app.R
import com.repostore.app.domain.ApkPicker
import com.repostore.app.ui.navigation.Tab
import com.repostore.app.ui.theme.*
import java.util.Locale

internal val GameText = Color(0xFFF7EFEA)
internal val GamePlum = Color(0xFF5A4A6A)
private val muted = Color(0xFFA7A0A6)
internal val gameScheme = palette(Tab.Games).copy(
    background=MatteBlack, onBackground=GameText, surface=MatteRaised, onSurface=GameText,
    surfaceContainer=MatteRaised, surfaceContainerLowest=MatteBlack, surfaceDim=MatteBlack, onSurfaceVariant=muted,
    primary=MattePink, onPrimary=MatteBlack, secondaryContainer=MattePink, onSecondaryContainer=MatteBlack,
    outline=GamePlum, error=MattePink
)

private val genres = listOf(
    "Strategy" to Regex("mindustry|unciv|strategy|tower defense|\\brts\\b"),
    "Roguelike" to Regex("pixel.dungeon|rogue.?like|rogue.?lite"),
    "Sandbox" to Regex("luanti|minetest|sandbox|voxel"),
    "Puzzle" to Regex("puzzle|sudoku|2048|tetris|match.3"),
    "RPG" to Regex("role.play|rpg"), "Racing" to Regex("racing|kart"),
    "Platformer" to Regex("platformer"), "Arcade" to Regex("arcade|flappy|breakout"),
    "Board game" to Regex("board game|chess|checkers"), "Action" to Regex("shooter|action game")
)

internal fun genreOf(row: Listing): String {
    val description = (row.title + " " + row.subtitle + " " + row.target.substringAfter('/')).lowercase()
    return genres.firstOrNull { it.second.containsMatchIn(description) }?.first ?: "Game"
}

internal fun gameSummary(count: Int, updates: Int): String {
    val games = if (count == 1) "1 game" else "$count games"
    val status = when (updates) {
        0 -> "All up to date"
        1 -> "1 update"
        else -> "$updates updates"
    }
    return "$games · $status"
}

private object PixelShape : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val w = size.width
        val h = size.height
        val u = minOf(with(density) { 3.dp.toPx() }, w/6, h/6)
        return Outline.Generic(Path().apply {
            moveTo(2*u,0f); lineTo(w-2*u,0f)
            lineTo(w-2*u,u); lineTo(w-u,u); lineTo(w-u,2*u); lineTo(w,2*u)
            lineTo(w,h-2*u); lineTo(w-u,h-2*u); lineTo(w-u,h-u); lineTo(w-2*u,h-u)
            lineTo(w-2*u,h); lineTo(2*u,h); lineTo(2*u,h-u); lineTo(u,h-u)
            lineTo(u,h-2*u); lineTo(0f,h-2*u); lineTo(0f,2*u); lineTo(u,2*u)
            lineTo(u,u); lineTo(2*u,u); close()
        })
    }
}

@OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)
private val pixelifySans = FontFamily(
    listOf(FontWeight.Medium, FontWeight.Bold).map { weight ->
        Font(R.font.pixelify_sans, weight = weight,
            variationSettings = FontVariation.Settings(FontVariation.weight(weight.weight)))
    }
)

@Composable
private fun PixelLabel(label:String, tint:Color, large:Boolean=false) {
    val size = if (large) 38.sp else 16.sp
    Text(label, fontFamily=pixelifySans, fontWeight=if (large) FontWeight.Bold else FontWeight.Medium,
        fontSize=size, lineHeight=size*1.15f, color=tint)
}

@Composable
internal fun GamesPage(section:Section, store:StoreState, send:(Action)->Unit, scroll:LazyListState,
    headerHeight:Dp, sort:String, select:(String)->Unit, refresh:()->Unit) {
    val tear = remember { Tear() }
    var genre by rememberSaveable { mutableStateOf("All genres") }
    val choices = remember(section.items,genre) {
        listOf("All genres") + (section.items.map(::genreOf) + genre).distinct().filter { it!="All genres" }.sorted()
    }
    val filtered = remember(section.items,genre) {
        section.items.filter { genre=="All genres" || genreOf(it)==genre }
    }
    // A late result must not dispose the captured stub halfway through a tear.
    var settled by remember { mutableStateOf(filtered) }
    val rows = if (tear.active == null) filtered else settled
    SideEffect { if (tear.active == null) settled = filtered }
    val ids = rows.map { it.target.lowercase() }.toSet()
    val updates = store.updates.count { it.app.repoId.lowercase() in ids }
    RefreshableFeed(scroll,headerHeight,Gap,section.busy,refresh,Modifier.ticketOverlay(tear)) {
        item("heading") {
            FeedBlock {
                Row(verticalAlignment=Alignment.CenterVertically) {
                    Text("Play ",style=MaterialTheme.typography.headlineLarge,color=GameText)
                    PixelLabel("games",MattePink,true)
                }
                Text(gameSummary(rows.size,updates),style=MaterialTheme.typography.bodyMedium,color=muted)
                Spacer(Modifier.height(Gap))
                SortGames(sort,select,genre,choices) { genre=it }
                if(section.busy) LinearProgressIndicator(Modifier.fillMaxWidth().height(2.dp),
                    color=MattePink,trackColor=GamePlum)
            }
        }
        if (genre!="All genres") item("selected-genre") {
            Text("Genre · $genre   ×", Modifier.padding(horizontal=Edge)
                .clip(PixelShape).background(GamePlum).clickable(onClickLabel="Clear genre") { genre="All genres" }
                .padding(horizontal=Gap,vertical=Small), color=GameText,style=MaterialTheme.typography.labelLarge)
        }
        if (section.failed) item("error") {
            Row(Modifier.fillMaxWidth().padding(horizontal=Edge),verticalAlignment=Alignment.CenterVertically) {
                Text("Couldn’t refresh games",Modifier.weight(1f),color=MattePink)
                TextButton(onClick=refresh,enabled=!section.busy,shape=PixelShape) { Text("Retry") }
            }
        }
        if (rows.isEmpty() && (!section.failed || section.items.isNotEmpty())) item("empty") {
            Column(Modifier.fillMaxWidth().padding(Edge),horizontalAlignment=Alignment.CenterHorizontally) {
                Text(if(section.busy) "Looking for games…" else "No games found",color=muted)
            }
        }
        rows.firstOrNull()?.let { featured ->
            item("art/"+featured.target) {
                FeaturedGame(featured,tear) { send(Action.Detail(featured.target)) }
            }
        }
        if(rows.size>1) item("more") {
            Text("More games",Modifier.padding(horizontal=Edge).padding(top=Gap),
                style=MaterialTheme.typography.titleLarge,color=GameText)
        }
        items(rows.drop(1),key={ "row/"+it.target }) { row ->
            GameRow(row,store,send)
        }
    }
}

@Composable
private fun SortGames(sort:String, select:(String)->Unit, genre:String, choices:List<String>, choose:(String)->Unit) {
    val calm = LocalAppearance.current.reduced
    val position = animateFloatAsState(if(sort=="Popular") 0f else 1f,
        if(calm) snap() else tween(230),label="Game sort")
    var menu by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
        Box(Modifier.weight(1f).widthIn(max=218.dp)) {
            Row {
                for (title in listOf("Popular","Latest")) {
                    Box(Modifier.weight(1f).heightIn(min=48.dp)
                        .semantics { selected=title==sort }.clickable(role=Role.Tab) { select(title) },
                        contentAlignment=Alignment.Center) {
                        PixelLabel(title,if(title==sort) MattePink else muted)
                    }
                }
            }
            Canvas(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(4.dp)) {
                val x = size.width*(.25f+.5f*position.value)
                val w = size.width*.31f
                drawRect(MattePink, Offset(x-w/2,0f), Size(w,size.height))
                drawRect(MattePink, Offset(x-w/2-size.height,size.height/2), Size(w+2*size.height,size.height/2))
            }
        }
        Box {
            Box(Modifier.size(48.dp).clip(PixelShape).background(if(genre=="All genres") MatteRaised else GamePlum)
                .clickable(role=Role.Button) { menu=true }.semantics { contentDescription="Filter games. $genre" },
                contentAlignment=Alignment.Center) {
                Canvas(Modifier.size(22.dp)) {
                    for (i in 0..2) {
                        val y = size.height*(.2f+i*.3f)
                        val x = size.width*(if (i==1) .73f else .28f)
                        drawRect(MattePink,Offset(0f,y-1.dp.toPx()),Size(size.width,2.dp.toPx()))
                        drawRect(MattePink,Offset(x-3.dp.toPx(),y-3.dp.toPx()),Size(6.dp.toPx(),6.dp.toPx()))
                    }
                }
            }
            DropdownMenu(menu,{ menu=false },shape=PixelShape,containerColor=MatteRaised) {
                choices.forEach { value ->
                    DropdownMenuItem(text={ Text(value,color=if(value==genre) MattePink else GameText) },
                        onClick={ choose(value); menu=false })
                }
            }
        }
    }
}

@Composable
private fun FeaturedGame(row:Listing,tear:Tear,open:()->Unit) {
    val layer = rememberGraphicsLayer()
    val index = row.target.hashCode()
    Column(Modifier.fillMaxWidth().padding(horizontal=Edge)) {
        Column(Modifier.fillMaxWidth().ticketPaper(true,MatteRaised,index,tear,layer,pixel=true)
            .clickable(onClick=open).padding(Regular)) {
            GameArt(row.target,Modifier.fillMaxWidth().aspectRatio(1.6f).clip(PixelShape))
            Spacer(Modifier.height(Gap))
            Text(row.title,style=MaterialTheme.typography.titleLarge,color=GameText)
            Text(genreOf(row),style=MaterialTheme.typography.bodyMedium,color=MattePink)
        }
        Row(Modifier.fillMaxWidth().tearGesture(tear,index,layer,open)
            .ticketPaper(false,MatteRaised,index,tear,layer,pixel=true).clickable(onClick=open)
            .padding(Regular),verticalAlignment=Alignment.CenterVertically,
            horizontalArrangement=Arrangement.spacedBy(Regular)) {
            RepoBars(row.target,Modifier.weight(1f),muted)
            Box(Modifier.background(MattePink,PixelShape).padding(horizontal=Regular,vertical=Gap)) {
                PixelLabel("View game",MatteBlack)
            }
        }
    }
}

@Composable
private fun GameRow(row:Listing,store:StoreState,send:(Action)->Unit) {
    val installed = store.library.firstOrNull { it.app.repoId.equals(row.target,true) }
    val action = when {
        installed==null -> "Get"
        installed.update -> "Update"
        else -> "Open"
    }
    val open = { send(Action.Detail(row.target)) }
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val view = LocalView.current
    val calm = LocalAppearance.current.reduced
    val release = store.releases[row.target]?.firstOrNull { !it.prerelease || store.options.pre }
    val bytes = release?.let { ApkPicker.pick(it.assets,Build.SUPPORTED_ABIS.toList()).best?.size }
    val size = bytes?.takeIf { it>0 }?.let { String.format(Locale.ROOT," · %.1f MB",it/1e6) }.orEmpty()
    Row(Modifier.fillMaxWidth().clickable(onClick=open).padding(horizontal=Edge,vertical=4.dp),
        verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(Gap)) {
        AppIcon(row.target,56.dp,store.repos[row.target]?.avatar)
        Column(Modifier.weight(1f)) {
            Text(row.title,style=MaterialTheme.typography.titleMedium,color=GameText,maxLines=2,overflow=TextOverflow.Ellipsis)
            Text(genreOf(row)+size,style=MaterialTheme.typography.bodyMedium,color=muted)
        }
        Box(Modifier.heightIn(min=48.dp).graphicsLayer {
            translationY=if(pressed && !calm) 2.dp.toPx() else 0f
        }.clickable(interactionSource=interaction,indication=null,role=Role.Button,onClickLabel=action+" "+row.title) {
            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            if (installed!=null && !installed.update) send(Action.Open(installed.app.packageName)) else open()
        }.padding(vertical=4.dp).border(1.5.dp,MattePink,PixelShape).padding(horizontal=Edge,vertical=Small),
            contentAlignment=Alignment.Center) { PixelLabel(action,MattePink) }
    }
}
