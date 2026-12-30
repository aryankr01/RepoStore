package com.repostore.app.ui.screens

import androidx.compose.foundation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.*
import androidx.compose.ui.unit.*
import androidx.compose.ui.focus.*
import androidx.compose.material3.pulltorefresh.*
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import com.repostore.app.ui.navigation.Tab
import com.repostore.app.ui.navigation.rememberDockBackdrop
import androidx.compose.ui.layout.SubcomposeLayout
import com.repostore.app.ui.theme.*

@Composable
internal fun TabScreen(tab: Tab, catalog: Catalog, store: StoreState, send: (Action)->Unit, avatar: String?,
    portal:(PortalLaunch)->Unit, library:()->Unit, updates:()->Unit, account: (Offset)->Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    LaunchedEffect(catalog) { catalog.warm(context.cacheDir) }
    var query by rememberSaveable { mutableStateOf(if (tab == Tab.Apps) store.text else "") }
    // Keep edits synchronous with the IME, even when the collected store state lags a frame.
    val appEvent: (Action) -> Unit = { action ->
        when (action) {
            is Action.Text -> query = action.input
            is Action.Topic -> query = ""
            else -> Unit
        }
        send(action)
    }
    // A page samples only its own feed, including while the previous tab fades out.
    val backdrop = rememberDockBackdrop()
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    SubcomposeLayout(Modifier.fillMaxSize()) { constraints ->
        val width = constraints.maxWidth
        val height = constraints.maxHeight
        // Measure before composing the list so the first frame already has the correct inset.
        val header = subcompose("header") {
            Column(Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top))
                .padding(top=Tiny)) {
                OfflineNotice()
                Status(store,send,detail=false)
                if (tab == Tab.Apps) {
                    StoreHeader(tab, query, { appEvent(Action.Text(it)) }, { send(Action.Focus(it)) },
                        { send(Action.Click.Search) }, avatar, account)
                } else {
                    StoreHeader(tab, query, { query = it }, {}, {}, avatar, account)
                }
            }
        }.single().measure(constraints.copy(minWidth=width, minHeight=0))
        val headerHeight = header.height.toDp()
        val feed = subcompose("feed") {
            Box(Modifier.fillMaxSize().then(backdrop.source)) {
                if (tab == Tab.Apps) AppsScreen(store,appEvent,headerHeight,library,updates)
                else Browse(tab,query,store,send,headerHeight,portal,catalog)
            }
        }.single().measure(Constraints.fixed(width,height))
        val topFade = subcompose("topFade") {
            Spacer(backdrop.header)
        }.single().measure(Constraints.fixed(width, header.height))
        val bottomFade = subcompose("bottomFade") {
            Spacer(backdrop.bottom)
        }.single().measure(Constraints.fixed(width, (BottomFadeHeight+bottom).roundToPx().coerceAtMost(height)))
        layout(width,height) {
            feed.place(0,0)
            topFade.place(0,0)
            header.place(0,0)
            bottomFade.place(0,height-bottomFade.height)
        }
    }
}

@Composable
private fun StoreHeader(tab: Tab, query: String, edit: (String)->Unit, focus: (Boolean)->Unit,
    submit: ()->Unit, avatar: String?, account: (Offset)->Unit) {
    val keyboard = LocalFocusManager.current
    val calm = LocalAppearance.current.reduced
    var focused by remember { mutableStateOf(false) }
    var center by remember { mutableStateOf(Offset.Zero) }
    val colors = MaterialTheme.colorScheme
    androidx.activity.compose.BackHandler(focused || query.isNotEmpty()) {
        keyboard.clearFocus()
        if (query.isNotEmpty()) edit("")
    }
    Row(Modifier.fillMaxWidth().padding(horizontal=Edge).padding(top=Small,bottom=HeaderFadeExtension),
        verticalAlignment=Alignment.CenterVertically, horizontalArrangement=Arrangement.spacedBy(Small)) {
        val radius by animateDpAsState(if(focused) 16.dp else 32.dp,tween(if(calm) 0 else 220),label="Search corners")
        OutlinedTextField(query, edit, Modifier.weight(1f).onFocusChanged {
            focused = it.isFocused
            focus(focused)
        }, singleLine=true, shape=RoundedCornerShape(radius),
            placeholder={ Text("Search "+tab.title, maxLines=1) },
            leadingIcon={
                if(focused) IconButton({ keyboard.clearFocus(); edit("") }) {
                    Icon(Icons.AutoMirrored.Outlined.ArrowBack,"Exit search")
                } else Icon(Icons.Outlined.Search,null)
            },
            trailingIcon=if(query.isEmpty()) null else ({
                IconButton({ edit("") }) { Icon(Icons.Outlined.Close,"Clear search") }
            }),
            keyboardOptions=KeyboardOptions(imeAction=ImeAction.Search),
            keyboardActions=KeyboardActions(onSearch={ submit(); keyboard.clearFocus() }),
            colors=OutlinedTextFieldDefaults.colors(focusedContainerColor=colors.surfaceContainerHigh,
                unfocusedContainerColor=colors.surfaceContainerHigh,
                unfocusedBorderColor=androidx.compose.ui.graphics.Color.Transparent))
        Box(Modifier.size(Touch).onGloballyPositioned { center=it.boundsInRoot().center }
            .clip(CircleShape).background(colors.primary).border(1.5.dp,Ink,CircleShape)
            .clickable { account(center) },contentAlignment=Alignment.Center) {
            if(avatar!=null && avatar.startsWith("https://avatars.githubusercontent.com/"))
                SizedAvatar(avatar,"Account",Touch,Modifier.clip(CircleShape))
            else Icon(Icons.Outlined.AccountCircle,"Account",tint=Ink)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun RefreshableFeed(
    scroll: LazyListState, headerHeight: Dp, spacing: Dp, loading: Boolean, refresh: () -> Unit,
    modifier: Modifier = Modifier, content: LazyListScope.() -> Unit
) {
    val pull = rememberPullToRefreshState()
    var requested by remember { mutableStateOf(false) }
    LaunchedEffect(requested, loading) {
        if (!loading && requested) {
            kotlinx.coroutines.delay(350)
            requested = false
        }
    }
    PullToRefreshBox(
        isRefreshing = requested,
        onRefresh = {
            if (!requested && !loading) {
                requested = true
                refresh()
            }
        },
        state = pull,
        modifier = Modifier.fillMaxSize(),
        indicator = {
            Box(Modifier.align(Alignment.TopCenter).padding(top=headerHeight)) {
                RefreshBadge(pull,requested)
            }
        }
    ) {
        LazyColumn(modifier.fillMaxSize(),state=scroll,
            contentPadding=PaddingValues(top=headerHeight,bottom=dockClearance()),
            verticalArrangement=Arrangement.spacedBy(spacing),content=content)
    }
}

@Composable
private fun Browse(tab:Tab, term:String, store:StoreState, send:(Action)->Unit, headerHeight:Dp, portal:(PortalLaunch)->Unit, model:Catalog) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val app = (context.applicationContext as
        com.repostore.app.RepoStoreApp).container
    val sections by model.sections.collectAsState()
    val filters = when(tab) {
        Tab.Reads -> listOf("All","Papers","Books")
        else -> listOf("Popular","Latest")
    }
    var filter by rememberSaveable { mutableStateOf(filters.first()) }
    val feeds = when(tab) {
        Tab.Games -> listOf(Feed.Games)
        Tab.Web -> listOf(Feed.Web)
        else -> listOf(Feed.Papers,Feed.Books).filter { filter=="All" || it.title==filter }
    }
    val requests = feeds.map { RequestKey(it,term.trim().take(100),if(tab==Tab.Reads) "" else filter) }
    val scroll = rememberLazyListState()
    var morePapers by rememberSaveable(term) { mutableStateOf(false) }
    var last by remember { mutableStateOf(requests) }
    LaunchedEffect(requests) {
        if (last!=requests) scroll.scrollToItem(0)
        last = requests
        requests.forEach { model.load(app,context.cacheDir,it) }
    }
    if (tab == Tab.Web) {
        PortalsPage(sections[Feed.Web] ?: Section(),scroll,headerHeight,requests.single(),
            { filter=it }, { model.load(app,context.cacheDir,requests.single(),retry=true) },portal)
        return
    }
    if (tab == Tab.Games) {
        GamesPage(sections[Feed.Games] ?: Section(), store, send, scroll, headerHeight,
            filter, { filter = it }, { model.load(app,context.cacheDir,requests.single(),retry=true) })
        return
    }
    RefreshableFeed(scroll, headerHeight, Gap, feeds.any { sections[it]?.busy == true },
        refresh = { requests.forEach { model.load(app,context.cacheDir,it,retry=true) } }) {
        item(key="masthead") {
            FeedBlock {
                val count=feeds.sumOf { sections[it]?.items?.size ?: 0 }
                Masthead("Good","reads","OPEN",count,"titles")
            }
            Spacer(Modifier.height(Gap))
            LazyRow(Modifier.fillMaxWidth(), contentPadding=PaddingValues(horizontal=Edge),
                horizontalArrangement=Arrangement.spacedBy(Small)) {
                items(filters,key={ it }) { option -> RepoFilterChip(option==filter,{ filter=option },{ Text(option) }) }
            }
        }
        requests.forEach { request ->
            val feed = request.feed
            val section = sections[feed] ?: Section()
            item(key=feed.name) {
                FeedBlock {
                    if(tab==Tab.Reads) Text(feed.title, style=MaterialTheme.typography.titleLarge)
                    if (feed==Feed.Books) Text("Project Gutenberg · Public domain in the US",
                        style=MaterialTheme.typography.bodySmall)
                    if (section.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                    if (section.failed) TextButton({ model.load(app,context.cacheDir,request,true) }) {
                        Text("Couldn’t refresh ${feed.title} · Retry")
                    } else if (!section.busy && section.items.isEmpty()) Text("No results")
                }
            }
            val preview = feed==Feed.Papers && feeds.size>1 && !morePapers && section.items.size>3
            itemsIndexed(if(preview) section.items.take(3) else section.items,key={ _, row -> feed.name+row.target }) { index, row ->
                val featured = index==0 && term.isBlank()
                ListingCard(row,featured,"Read") {
                    openPage(context,row.target)
                }
            }
            if (preview) item(key="more-papers") {
                TextButton({ morePapers=true },Modifier.padding(horizontal=Edge)) { Text("Show all papers") }
            }
        }
    }
}

@Composable
private fun ListingCard(row:Listing, featured:Boolean, action:String, open:()->Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(onClick=open, shape=CardShape, modifier=Modifier.fillMaxWidth().padding(horizontal=Edge),
        border=BorderStroke(1.5.dp,if(featured) Ink else colors.onSurface),
        color=if(featured) colors.secondaryContainer else colors.surface,
        contentColor=if(featured) Ink else colors.onSurface) {
        Column(Modifier.padding(Regular),verticalArrangement=Arrangement.spacedBy(Small)) {
            if(featured) Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) {
                Tag("FEATURED",colors.secondaryContainer)
                Box(Modifier.size(10.dp).background(colors.background,CircleShape).border(1.dp,Ink,CircleShape))
            }
            Text(row.title,style=if(featured) MaterialTheme.typography.titleLarge else MaterialTheme.typography.titleMedium)
            Text(row.subtitle,style=MaterialTheme.typography.bodyMedium,maxLines=3,
                overflow=androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            if(featured) {
                Perforation(Ink)
                Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(Edge)) {
                    RepoBars(row.target,Modifier.weight(1f))
                    PressableButton(open) { Text(action+" ↗") }
                }
            } else PressableButton(open) { Text(action) }
        }
    }
}
