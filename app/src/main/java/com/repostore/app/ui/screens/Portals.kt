package com.repostore.app.ui.screens

import android.content.Context
import android.view.HapticFeedbackConstants
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.pager.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.layout.*
import androidx.compose.ui.platform.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.repostore.app.ui.navigation.Tab
import com.repostore.app.ui.theme.*
import kotlinx.coroutines.flow.drop
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val white = Color(0xFFF6F8FF)
private val fog = Color(0xFFB7BED1)
private val frame = RoundedCornerShape(16.dp)
internal val portalScheme = palette(Tab.Web).copy(
    background=MatteBlack,onBackground=white,surface=MatteRaised,onSurface=white,
    surfaceContainer=MatteRaised,surfaceContainerLowest=MatteBlack, surfaceDim=MatteBlack,onSurfaceVariant=fog,
    primary=MatteBlue,onPrimary=MatteBlack,secondaryContainer=MatteBlue,onSecondaryContainer=MatteBlack,
    error=Color(0xFFFFABAB)
)

internal data class PortalLaunch(val row:Listing,val bounds:Rect,val bookmarked:Boolean)

internal fun windowBounds(start:Rect, screen:Size, progress:Float):Rect =
    androidx.compose.ui.geometry.lerp(start,Rect(Offset.Zero,screen),progress.coerceIn(0f,1f))

@Composable
internal fun PortalTransition(target:PortalLaunch, calm:Boolean, dismiss:()->Unit) {
    val context=LocalContext.current
    val progress=remember { Animatable(0f) }
    val opacity=remember { Animatable(1f) }
    var opened by remember { mutableStateOf(false) }
    BackHandler(!opened) { dismiss() }
    LaunchedEffect(target) {
        progress.animateTo(1f,tween(if(calm) 140 else 330,easing=FastOutSlowInEasing))
        // Give the full-sized frame a chance to draw before handing off to Chrome.
        withFrameNanos { }
        opened=true
        openPage(context,target.row.target)
        opacity.animateTo(0f,tween(150))
        dismiss()
    }
    Box(Modifier.fillMaxSize().graphicsLayer { alpha=opacity.value }.pointerInput(Unit) {
        awaitPointerEventScope { while(true) awaitPointerEvent().changes.forEach { it.consume() } }
    }.clearAndSetSemantics {}) {
        if(calm) {
            Spacer(Modifier.fillMaxSize().graphicsLayer { alpha=progress.value }.background(MatteBlack))
        } else {
            val top=WindowInsets.safeDrawing.asPaddingValues().calculateTopPadding()
            val bottom=WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
            val t=progress.value
            BrowserWindow(target.row,target.bookmarked,Modifier.layout { measurable,constraints ->
                val screen=Size(constraints.maxWidth.toFloat(),constraints.maxHeight.toFloat())
                val rect=windowBounds(target.bounds,screen,t)
                val placeable=measurable.measure(Constraints.fixed(rect.width.toInt(),rect.height.toInt()))
                layout(constraints.maxWidth,constraints.maxHeight) {
                    placeable.place(rect.left.toInt(),rect.top.toInt())
                }
            }.background(MatteRaised,RoundedCornerShape(16.dp*(1-t))).padding(top=top*t,bottom=bottom*t),
                expanded=true,bookmark=null)
        }
    }
}

@Composable
private fun Globe() {
    Canvas(Modifier.size(25.dp)) {
        val width=1.7.dp.toPx()
        val stroke=Stroke(width)
        val r=size.width/2-width
        drawCircle(MatteBlue,r,style=stroke)
        drawOval(MatteBlue,Offset(center.x-r*.47f,width),Size(r*.94f,2*r),style=stroke)
        drawLine(MatteBlue,Offset(width,center.y),Offset(size.width-width,center.y),width)
        for (sign in listOf(-1,1)) {
            val y=center.y+sign*r*.54f
            drawLine(MatteBlue,Offset(center.x-r*.84f,y),Offset(center.x+r*.84f,y),width*.75f)
        }
    }
}

@Composable
private fun PortalHeading(sort:String, select:(String)->Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal=Edge),verticalAlignment=Alignment.CenterVertically) {
        Globe()
        Spacer(Modifier.width(Small))
        Text("Portals",style=MaterialTheme.typography.titleLarge,color=white,modifier=Modifier.weight(1f))
        Row(Modifier.background(MatteRaised,CircleShape).padding(3.dp)) {
            for(label in listOf("Popular","Latest")) {
                val active=label==sort
                Text(label,Modifier.clip(CircleShape).background(if(active) MatteBlue else MatteRaised)
                    .selectable(active,role=Role.Tab) { select(label) }.padding(horizontal=Gap,vertical=10.dp),
                    style=MaterialTheme.typography.labelMedium,color=if(active) MatteBlack else fog)
            }
        }
    }
}

@Composable
private fun SiteIcon(row:Listing,side:Dp) {
    val context=LocalContext.current
    val sources=remember(row) { listOfNotNull(row.icon,row.avatar).distinct().filter { homepage(it)!=null } }
    var attempt by remember(row) { mutableIntStateOf(0) }
    val url=sources.getOrNull(attempt)
    Box(Modifier.size(side).clip(RoundedCornerShape(26)).background(portalScheme.outline),contentAlignment=Alignment.Center) {
        if(url==null) Text(row.title.take(1).uppercase(),color=white,style=MaterialTheme.typography.titleLarge)
        else key(url) {
            val request=remember(url) { ImageRequest.Builder(context).data(url).size(240).build() }
            AsyncImage(request,null,WebApps.images(context),modifier=Modifier.fillMaxSize(),
                contentScale=ContentScale.Fit,onError={ attempt++ })
        }
    }
}

@Composable
private fun WindowPreview(row:Listing,modifier:Modifier) {
    val context=LocalContext.current
    val url=remember(row) { homepage(row.preview)?.toString() }
    var failed by remember(url) { mutableStateOf(false) }
    var ready by remember(url) { mutableStateOf(false) }
    Box(modifier.background(MatteBlack),contentAlignment=Alignment.Center) {
        if(!ready) SiteIcon(row,72.dp)
        if(url!=null && !failed) {
            val request=remember(url) { ImageRequest.Builder(context).data(url).size(1280,800).build() }
            AsyncImage(request,null,WebApps.images(context),modifier=Modifier.fillMaxSize(),
                contentScale=ContentScale.Crop,onSuccess={ ready=true },onError={ failed=true; ready=false })
        }
    }
}

@Composable
private fun TitleBar(row:Listing,saved:Boolean,bookmark:(()->Unit)?) {
    val page=remember(row.target) { homepage(row.target) }
    Row(Modifier.fillMaxWidth().height(48.dp).padding(start=Gap),verticalAlignment=Alignment.CenterVertically) {
        Row(horizontalArrangement=Arrangement.spacedBy(5.dp)) {
            for(color in listOf(Color(0xFFFF625A),Color(0xFFFFBD44),Color(0xFF31C950)))
                Spacer(Modifier.size(9.dp).background(color,CircleShape))
        }
        Spacer(Modifier.width(Gap))
        Row(Modifier.weight(1f).background(MatteBlack,CircleShape).padding(horizontal=Small,vertical=6.dp),
            horizontalArrangement=Arrangement.Center,verticalAlignment=Alignment.CenterVertically) {
            if(page?.isHttps==true) {
                Icon(Icons.Outlined.Lock,"HTTPS",Modifier.size(13.dp),tint=fog)
                Spacer(Modifier.width(5.dp))
            }
            Text(page?.host.orEmpty(),color=fog,style=MaterialTheme.typography.bodySmall,
                maxLines=1,overflow=TextOverflow.Ellipsis)
        }
        IconButton(onClick={ bookmark?.invoke() },enabled=bookmark!=null,
            modifier=Modifier.semantics { contentDescription=if(saved) "Remove bookmark" else "Bookmark "+row.title }) {
            Canvas(Modifier.size(20.dp)) {
                val path=Path().apply {
                    moveTo(size.width*.19f,size.height*.1f)
                    lineTo(size.width*.81f,size.height*.1f)
                    lineTo(size.width*.81f,size.height*.9f)
                    lineTo(center.x,size.height*.7f)
                    lineTo(size.width*.19f,size.height*.9f)
                    close()
                }
                drawPath(path,if(saved) MatteBlue else white,style=if(saved) Fill else Stroke(1.6.dp.toPx(),join=StrokeJoin.Round))
            }
        }
    }
}

@Composable
private fun SiteText(row:Listing,modifier:Modifier) {
    Column(modifier,verticalArrangement=Arrangement.spacedBy(3.dp)) {
        Text(row.title,style=MaterialTheme.typography.titleMedium,color=white,maxLines=1,overflow=TextOverflow.Ellipsis)
        Text(row.subtitle,style=MaterialTheme.typography.bodySmall,color=fog,maxLines=1,overflow=TextOverflow.Ellipsis)
    }
}

@Composable
private fun BrowserWindow(row:Listing,saved:Boolean,modifier:Modifier,expanded:Boolean=false,bookmark:(()->Unit)?) {
    val chrome=if(expanded) Modifier.background(MatteRaised)
        else Modifier.clip(frame).background(MatteRaised).border(1.dp,portalScheme.outline,frame)
    Column(modifier.then(chrome)) {
        TitleBar(row,saved,bookmark)
        WindowPreview(row,Modifier.fillMaxWidth().then(if(expanded) Modifier.weight(1f) else Modifier.aspectRatio(1.6f)))
        Row(Modifier.fillMaxWidth().padding(Gap),verticalAlignment=Alignment.CenterVertically,
            horizontalArrangement=Arrangement.spacedBy(10.dp)) {
            SiteIcon(row,40.dp)
            SiteText(row,Modifier.weight(1f))
            Text("Open",Modifier.background(MatteBlue,CircleShape).padding(horizontal=Regular,vertical=10.dp),
                color=MatteBlack,style=MaterialTheme.typography.labelLarge)
        }
    }
}

@Composable
private fun Modifier.openWindow(row:Listing,saved:Boolean,open:(PortalLaunch)->Unit):Modifier {
    val bounds=remember(row) { mutableStateOf(Rect.Zero) }
    return onGloballyPositioned { bounds.value=Rect(it.positionInRoot(),it.size.toSize()) }
        .clickable(role=Role.Button,onClickLabel="Open "+row.title) {
            if(!bounds.value.isEmpty) open(PortalLaunch(row,bounds.value,saved))
        }
}

internal fun featuredWindows(rows:List<Listing>) = rows.take(3)

@Composable
private fun FeaturedWindows(rows:List<Listing>,bookmarks:Map<String,Listing>,
    toggle:(Listing)->Unit,open:(PortalLaunch)->Unit) {
    val pager=rememberPagerState { rows.size }
    val view=LocalView.current
    LaunchedEffect(pager) {
        snapshotFlow { pager.settledPage }.drop(1).collect {
            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        }
    }
    Column(Modifier.fillMaxWidth(),horizontalAlignment=Alignment.CenterHorizontally) {
        HorizontalPager(pager,modifier=Modifier.fillMaxWidth(),contentPadding=PaddingValues(horizontal=Edge),
            pageSpacing=Edge,key={ rows[it].target }) { index ->
            val row=rows[index]
            val saved=row.target in bookmarks
            BrowserWindow(row,saved,Modifier.fillMaxWidth().clip(frame).openWindow(row,saved,open),
                bookmark={ toggle(row) })
        }
        if(rows.size>1) Row(Modifier.padding(top=Gap),horizontalArrangement=Arrangement.spacedBy(5.dp)) {
            repeat(rows.size) { page ->
                Spacer(Modifier.size(23.dp,4.dp).background(if(page==pager.currentPage) MatteBlue else portalScheme.outline,CircleShape))
            }
        }
    }
}

@Composable
private fun DirectoryHeading(savedOnly:Boolean,change:(Boolean)->Unit) {
    var menu by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().padding(start=Edge,end=Small),verticalAlignment=Alignment.CenterVertically) {
        Text(if(savedOnly) "Bookmarked" else "All web apps",Modifier.weight(1f),
            style=MaterialTheme.typography.titleLarge,color=white)
        Box {
            IconButton({ menu=true },Modifier.semantics { contentDescription="Filter web apps" }) {
                Canvas(Modifier.size(22.dp)) {
                    val color=if(savedOnly) MatteBlue else white
                    for(i in 0..2) {
                        val y=size.height*(.2f+i*.3f)
                        val x=size.width*(if(i==1) .7f else .3f)
                        drawLine(color,Offset(0f,y),Offset(size.width,y),1.6.dp.toPx(),StrokeCap.Round)
                        drawCircle(color,3.dp.toPx(),Offset(x,y))
                        drawCircle(MatteBlack,1.4.dp.toPx(),Offset(x,y))
                    }
                }
            }
            DropdownMenu(menu,{ menu=false },containerColor=MatteRaised) {
                for (saved in listOf(false,true)) {
                    DropdownMenuItem(text={ Text(if(saved) "Bookmarked" else "All web apps",
                        color=if(saved==savedOnly) MatteBlue else white) },
                        onClick={ change(saved); menu=false })
                }
            }
        }
    }
}

@Composable
private fun DirectoryRow(row:Listing,saved:Boolean,open:(PortalLaunch)->Unit,divider:Boolean) {
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().openWindow(row,saved,open).padding(horizontal=Edge,vertical=Gap),
            verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(Gap)) {
            SiteIcon(row,48.dp)
            SiteText(row,Modifier.weight(1f))
            Icon(Icons.AutoMirrored.Outlined.ArrowForward,null,Modifier.size(20.dp),tint=fog)
        }
        if(divider) HorizontalDivider(Modifier.padding(start=Edge+60.dp,end=Edge),color=portalScheme.outline)
    }
}

@Composable
internal fun PortalsPage(section:Section,scroll:LazyListState,headerHeight:Dp,request:RequestKey,
    select:(String)->Unit,retry:()->Unit,open:(PortalLaunch)->Unit) {
    val rows=section.items
    val prefs=LocalContext.current.getSharedPreferences("web-bookmarks",Context.MODE_PRIVATE)
    val bookmarks=remember(prefs) {
        mutableStateMapOf<String,Listing>().apply {
            prefs.all.forEach { (url,data) ->
                val row=runCatching { Json.decodeFromString<Listing>(data as String) }.getOrNull()
                if(row!=null && row.target==url && homepage(url)!=null) put(url,row)
            }
        }
    }
    fun toggle(row:Listing) {
        if(bookmarks.remove(row.target)!=null) prefs.edit().remove(row.target).apply()
        else {
            bookmarks[row.target]=row
            prefs.edit().putString(row.target,Json.encodeToString(row)).apply()
        }
    }
    var savedOnly by rememberSaveable { mutableStateOf(false) }
    val directory=if(savedOnly) bookmarks.values.filter {
        request.term.isBlank() || (it.title+" "+it.subtitle+" "+it.target).contains(request.term,true)
    }.sortedBy { it.title.lowercase() } else rows
    RefreshableFeed(scroll,headerHeight,0.dp,section.busy,retry) {
        item("header") { PortalHeading(request.filter,select); Spacer(Modifier.height(Regular)) }
        if(section.busy) item("loading") {
            FeedBlock {
                LinearProgressIndicator(Modifier.fillMaxWidth().height(2.dp),color=MatteBlue,trackColor=portalScheme.outline)
                if(rows.isEmpty()) Text("Finding live sites…",Modifier.padding(top=Gap),color=fog)
            }
        }
        if(section.failed) item("error") {
            Row(Modifier.fillMaxWidth().padding(horizontal=Edge),verticalAlignment=Alignment.CenterVertically) {
                Text(if(rows.isEmpty()) "Couldn’t load web apps" else "Showing saved sites",
                    Modifier.weight(1f),color=fog)
                TextButton(onClick=retry) { Text("Retry",color=MatteBlue) }
            }
        }
        if(rows.isNotEmpty()) item("featured") {
            key(request) { FeaturedWindows(featuredWindows(rows),bookmarks,::toggle,open) }
            Spacer(Modifier.height(Gap))
        }
        item("directory") { DirectoryHeading(savedOnly) { savedOnly=it } }
        if(directory.isEmpty() && (savedOnly || (!section.busy && !section.failed))) item("empty") {
            Text(if(savedOnly) "No bookmarks found." else "No live sites found. Try another search.",
                Modifier.padding(Edge),color=fog)
        }
        itemsIndexed(directory,key={ _,item -> item.target }) { index,item ->
            DirectoryRow(item,item.target in bookmarks,open,index!=directory.lastIndex)
        }
    }
}
