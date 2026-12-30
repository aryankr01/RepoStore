package com.repostore.app.ui.screens

import androidx.compose.foundation.*
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.ui.layout.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.material3.pulltorefresh.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.ui.draw.clip
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.runtime.*
import com.repostore.app.ui.theme.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource as str
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.repostore.app.R
import com.repostore.app.data.db.RepoEntity
import com.repostore.app.domain.*
import com.repostore.app.install.Stage
import com.repostore.app.ui.screens.Action.Click
import java.text.DateFormat
import java.util.Date

@Composable
internal fun FeedBlock(content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal=Edge), content=content)
}

@Composable
private fun Title(label: Int) = Text(str(label),style = MaterialTheme.typography.titleLarge)
@Composable
private fun Toggle(label: Int, checked: Boolean, change: (Boolean) -> Unit) {
    RepoSwitch(str(label), "", checked, change=change)
}
@Composable
@OptIn(ExperimentalFoundationApi::class)
internal fun RepoCard(row:RepoEntity, state:StoreState, onEvent:(Action)->Unit, portrait:Boolean=false) {
    LaunchedEffect(row.id) { onEvent(Action.Visible(row.id)) }
    val open = { onEvent(Action.Detail(row.id)) }
    var menu by remember(row.id) { mutableStateOf(false) }
    if(menu) ProjectMenu(row.id,onEvent) { menu=false }
    val apk = state.releases[row.id]?.firstOrNull { !it.prerelease || state.options.pre }
        ?.assets?.let { ApkPicker.pick(it,android.os.Build.SUPPORTED_ABIS.toList()).best }
    val tracked=state.library.firstOrNull { it.app.repoId==row.id }
    val action = when {
        tracked?.update==true -> "Update"
        tracked!=null -> "Open"
        row.status==ApkStatus.HasApk -> "Get"
        else -> "View"
    }
    val pill: @Composable ()->Unit = {
        PressableButton({ if(action=="Open") onEvent(Action.Open(tracked!!.app.packageName)) else open() },
            Modifier.heightIn(min=Touch).then(if (portrait) Modifier.fillMaxWidth() else Modifier),
            contentPadding=PaddingValues(horizontal=Regular)) { Text(action) }
    }
    if(portrait) {
        TagCard(open,{ menu=true }) {
            AppIcon(row.id,ShelfMark,row.avatar,Modifier)
            Text(displayName(row.id),color=MaterialTheme.colorScheme.onSurface,fontWeight=FontWeight.Bold,minLines=2,maxLines=2,overflow=TextOverflow.Ellipsis)
            Text(row.description ?: row.id,style=MaterialTheme.typography.bodySmall,maxLines=1,overflow=TextOverflow.Ellipsis)
            val latest=state.releases[row.id]?.firstOrNull { !it.prerelease || state.options.pre }
            Text("★ ${row.stars} · " + (latest?.tag ?: when (row.status) {
                ApkStatus.HasApk -> "APK"
                ApkStatus.NoApk -> "Source only"
                ApkStatus.Unknown -> "Checking…"
            }), maxLines=1,overflow=TextOverflow.Ellipsis,style=MaterialTheme.typography.bodySmall, color=MaterialTheme.colorScheme.onSurfaceVariant)
            pill()
        }
    } else Row(Modifier.fillMaxWidth().padding(horizontal=Edge).clip(RoundedCornerShape(22.dp))
        .background(MaterialTheme.colorScheme.surface)
        .combinedClickable(onClick=open,onLongClickLabel="Repository actions",onLongClick={ menu=true }).padding(Gap),
        verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(Gap)) {
        AppIcon(row.id,ActionHeight,row.avatar,Modifier)
        Column(Modifier.weight(1f)) {
            Text(displayName(row.id),color=MaterialTheme.colorScheme.onBackground,fontWeight=FontWeight.Bold,maxLines=2,overflow=TextOverflow.Ellipsis)
            Text(row.id,fontSize=Caption,maxLines=1,overflow=TextOverflow.Ellipsis,
                color=MaterialTheme.colorScheme.tertiary)
            Text(when(row.status) {
                ApkStatus.Unknown -> "Checking for APK…"
                ApkStatus.NoApk -> "★ ${row.stars} · Source only"
                ApkStatus.HasApk -> "★ ${row.stars} · APK" + (apk?.let { " · %.1f MB".format(it.size/1e6) } ?: "")
            },style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
        }
        pill()
    }
}

private fun categoryTitle(category: Category) = when (category) {
    Category.Media -> R.string.media
    Category.Privacy -> R.string.privacy
    Category.Tools -> R.string.tools
    Category.Dev -> R.string.dev
    Category.Launchers -> R.string.launchers
    Category.Games -> R.string.games
}

private fun sortTitle(sort: Sort) = when (sort) {
    Sort.Best -> R.string.best
    Sort.Stars -> R.string.sort_stars
    Sort.Updated -> R.string.recent
}

@Composable
private fun ChoiceMenu(label: String, entries: List<String>, selected: Int, modifier: Modifier = Modifier,
    choose: (Int) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box(modifier) {
        TextButton({ expanded=true },Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface,ButtonShape),contentPadding=PaddingValues(horizontal=Small)) {
            Text(label, Modifier.weight(1f,fill=false), color=MaterialTheme.colorScheme.onSurface)
            Icon(Icons.Outlined.ArrowDropDown,null,tint=MaterialTheme.colorScheme.onSurfaceVariant)
        }
        DropdownMenu(expanded, onDismissRequest={expanded=false}, shadowElevation=0.dp,
            containerColor=MaterialTheme.colorScheme.surfaceContainerHigh) {
            entries.forEachIndexed { index, name ->
                DropdownMenuItem(text={Text(name)}, trailingIcon={
                    if (index == selected) Icon(Icons.Outlined.Check, "Selected", tint=MaterialTheme.colorScheme.primary)
                }, onClick={
                    expanded=false
                    if (index != selected) choose(index)
                })
            }
        }
    }
}

@Composable
private fun CategoryBar(selected: Category?, onEvent: (Action) -> Unit) {
    val labels = Category.entries.map { str(categoryTitle(it)) }
    val order = Category.entries.filterNot { it == Category.Games }.sortedByDescending { it == selected }
    val density = androidx.compose.ui.platform.LocalDensity.current
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    val style = MaterialTheme.typography.labelLarge
    BoxWithConstraints(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background)
        .padding(vertical=Small)) {
        // Reserve a complete menu button and include only chips that fit.
        fun width(text: String) = with(density) {
            measurer.measure(text, style).size.width.toDp() + 40.dp
        }
        var available = maxWidth - width("All") - width("More") - Small * 2
        val visible = order.takeWhile {
            available -= width(labels[it.ordinal]) + Small
            available >= 0.dp
        }
        Row(horizontalArrangement=Arrangement.spacedBy(Small),verticalAlignment=Alignment.CenterVertically) {
            RepoFilterChip(selected==null, {onEvent(Action.Topic(null))}, { Text("All") })
            visible.forEach { category ->
                RepoFilterChip(selected==category, {onEvent(Action.Topic(category.takeUnless { it == selected }))},
                    { Text(labels[category.ordinal]) })
            }
            if (visible.size < order.size) {
                ChoiceMenu(if (selected != null && selected !in visible) labels[selected.ordinal] else "More",
                    order.map { labels[it.ordinal] }, order.indexOf(selected), Modifier.weight(1f, fill=false)) {
                    onEvent(Action.Topic(order[it]))
                }
            }
        }
    }
}

@Composable
fun AppsScreen(state: StoreState, onEvent: (Action) -> Unit, headerHeight: androidx.compose.ui.unit.Dp, library:()->Unit, updates:()->Unit) {
    val expanded=state.focused || state.searching
    val focus=androidx.compose.ui.platform.LocalFocusManager.current
    androidx.activity.compose.BackHandler(state.focused || state.searching) {
        focus.clearFocus()
        onEvent(Action.Text(""))
    }
    val scroll = rememberLazyListState()
    val tear = remember { Tear() }
    var previous by remember { mutableStateOf(state.text to state.category) }
    LaunchedEffect(state.text,state.category) {
        val current = state.text to state.category
        if (previous != current) scroll.scrollToItem(0)
        previous = current
    }
    var timelineMenu by remember { mutableStateOf<String?>(null) }
    timelineMenu?.let { ProjectMenu(it,onEvent) { timelineMenu=null } }
    val recent=state.rows(state.shelves[Shelf.Recent].orEmpty())
    RefreshableFeed(scroll, headerHeight, Edge, state.loading, { onEvent(Click.Retry) },
        modifier = Modifier.ticketOverlay(tear)) {
        if(!state.searching && !state.focused) item(key="hero", contentType="hero") {
            FeedBlock {
                StoreShortcuts(state,library,updates)
                Spacer(Modifier.height(Edge))
                TicketHero(onEvent,tear,state)
                Spacer(Modifier.height(Small))
                Text("Fresh releases",style=MaterialTheme.typography.titleLarge)
                Text("Hold a release for more options",style=MaterialTheme.typography.bodySmall,
                    color=MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(Small))
                recent.take(5).forEachIndexed { index,row ->
                    LaunchedEffect(row.id) { onEvent(Action.Visible(row.id)) }
                    TimelineRow(row.id,state.releases[row.id]?.firstOrNull()?.tag,row.avatar,
                        TagColors[index%TagColors.size],index==0,index==minOf(4,recent.lastIndex),hold={ timelineMenu=row.id }) {
                        onEvent(Action.Detail(row.id))
                    }
                }
                if (recent.isEmpty() && !state.loading) Text(str(R.string.empty_shelf))
                Rule()
                Text("Discover",style=MaterialTheme.typography.titleLarge)
            }
        }
        if (state.focused && state.text.isEmpty()) item(key="searchStart") {
            FeedBlock {
                Text("Find a project",style=MaterialTheme.typography.headlineMedium)
                Text("Search by name, @owner or GitHub link",color=MaterialTheme.colorScheme.onSurfaceVariant,
                    style=MaterialTheme.typography.bodyMedium)
                if(state.history.isNotEmpty()) LazyRow(horizontalArrangement=Arrangement.spacedBy(Small)) {
                    items(state.history,key={it}) { term ->
                        AssistChip({ onEvent(Action.Text(term)) }, {
                            Text(term,Modifier.widthIn(max=190.dp),maxLines=1,overflow=TextOverflow.Ellipsis)
                        },shape=CircleShape)
                    }
                }
            }
        }
        if (!state.exactLookup && state.text.isBlank()) item(key="topics",contentType="topics") {
            FeedBlock { CategoryBar(state.category, onEvent) }
        }
        if ((expanded && !state.exactLookup) || state.loading || state.error) item(key="filters", contentType="filters") {
            FeedBlock {
                if (expanded && !state.exactLookup) {
                    Search.candidate(state.text)?.let { login ->
                        FilledTonalButton({
                            focus.clearFocus()
                            onEvent(Action.Text("@$login"))
                        },Modifier.fillMaxWidth()) { Text("Browse @$login repositories", maxLines=1, overflow=TextOverflow.Ellipsis) }
                    }
                    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(Small)) {
                        val scopes = listOf(str(R.string.android_apps), str(R.string.all_repos))
                        val scope = if (state.android) 0 else 1
                        ChoiceMenu(scopes[scope], scopes, scope, Modifier.weight(1f)) {
                            onEvent(Action.Android(it == 0))
                        }
                        if (state.searching) {
                            val sorts = Sort.entries.map { str(sortTitle(it)) }
                            ChoiceMenu("Sort · " + sorts[state.sort.ordinal], sorts, state.sort.ordinal, Modifier.weight(1f)) {
                                onEvent(Action.Order(Sort.entries[it]))
                            }
                        }
                    }
                    Toggle(R.string.show_all,state.showAll) { onEvent(Click.ShowAll) }
                }
                if (state.loading && state.ids.isEmpty() && state.shelves.isEmpty()) Skeleton() else if(state.loading) LinearProgressIndicator(Modifier.fillMaxWidth())
                if (state.error) TextButton({ onEvent(Click.Retry) }) { Text(str(R.string.retry)) }
            }
        }
        if (state.searching) {
            val rows = if (state.exactLookup) state.ids.mapNotNull(state.repos::get) else state.rows(state.ids)
            if (state.exactLookup) item(key="lookup") {
                FeedBlock {
                    Text(Search.owner(state.text)?.let { "@$it" } ?: "Repository",style=MaterialTheme.typography.headlineLarge)
                    Text(if(Search.owner(state.text)!=null) "Public repositories · Recently updated" else "Direct GitHub link",
                        style=MaterialTheme.typography.bodyMedium,color=MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            if (rows.isEmpty() && !state.loading && !state.error) item(key="empty", contentType="empty") { FeedBlock {
                Text(when {
                    state.exactLookup -> "No public repositories found."
                    state.ids.isNotEmpty() -> "No APK found on this page."
                    else -> str(R.string.no_results)
                })
                if (!state.exactLookup && state.ids.isNotEmpty() && !state.showAll)
                    TextButton({ onEvent(Click.ShowAll) }) { Text(str(R.string.show_all)) }
            } }
            items(rows,key={it.id},contentType={"row"}) { RepoCard(it,state,onEvent) }
            if (state.more && !state.loading) item(key="more", contentType="more") { PressableButton({ onEvent(Click.More) },Modifier.padding(horizontal=Edge)) { Text(str(R.string.more)) } }
        } else {
            if (state.shelves.isEmpty() && !state.loading && !state.error) {
                item(key="fallback", contentType="fallback") { FeedBlock {
                Text(when {
                    state.exactLookup -> "No public repositories found."
                    state.ids.isNotEmpty() -> "No APK found on this page."
                    else -> str(R.string.no_results)
                })
                if (!state.exactLookup && state.ids.isNotEmpty() && !state.showAll)
                    TextButton({ onEvent(Click.ShowAll) }) { Text(str(R.string.show_all)) }
            } }
            }
            Shelf.entries.forEach { shelf ->
                val ids = state.shelves[shelf] ?: return@forEach
                val rows = state.rows(ids).filter { shelf != Shelf.Starred || it.status == ApkStatus.HasApk }
                    .drop(if(shelf==Shelf.Recent && !state.focused) 5 else 0)
                if(shelf==Shelf.Recent && rows.isEmpty()) return@forEach
                item(key="section/"+shelf.name,contentType="section") {
                    FeedBlock {
                        Title(when (shelf) {
                            Shelf.Popular -> R.string.popular
                            Shelf.Recent -> R.string.recent
                            Shelf.Starred -> R.string.starred
                        })
                        if (rows.isEmpty()) Text(str(R.string.empty_shelf))
                        Spacer(Modifier.height(Gap))
                    }
                    if(shelf!=Shelf.Recent) LazyRow(Modifier.fillMaxWidth(),
                        contentPadding=PaddingValues(horizontal=Edge),
                        horizontalArrangement=Arrangement.spacedBy(Gap)) {
                        items(rows,key={it.id},contentType={"portrait"}) { RepoCard(it,state,onEvent,true) }
                    }
                }
                if(shelf==Shelf.Recent) items(rows,key={"recent/"+it.id},contentType={"row"}) { RepoCard(it,state,onEvent) }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DetailScreen(state: StoreState, onEvent: (Action) -> Unit, back:()->Unit) {
    val id = state.selected
    val row = state.repos[id]
    val calm = LocalAppearance.current.reduced
    val release = state.latest
    val installed = state.library.firstOrNull { it.app.repoId == id }
    val apk = state.chosen
    val open = installed != null && (release == null || !VersionComparator.newer(release.tag,installed.version))
    val downloading=state.transfer?.let { it.request.repo==id && it.stage==Stage.Downloading } == true
    Column(Modifier.fillMaxSize()) {
    val systemBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    LazyColumn(Modifier.weight(1f),contentPadding = PaddingValues(start=Edge, end=Edge, top=Edge,
        bottom=if (downloading) Edge else Edge + systemBottom),verticalArrangement = Arrangement.spacedBy(Gap)) {
        item(key="detail", contentType="detail") {
            val context=LocalContext.current
            val colors=MaterialTheme.colorScheme
            Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(Small)) {
                IconButton(back,Modifier.background(colors.surface,CircleShape)) {
                    Icon(Icons.AutoMirrored.Outlined.ArrowBack,str(R.string.back))
                }
                Text("App details",Modifier.weight(1f),style=MaterialTheme.typography.titleLarge)
                IconButton({
                    val share=android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                        type="text/plain"
                        putExtra(android.content.Intent.EXTRA_TEXT,"https://github.com/$id")
                    }
                    context.startActivity(android.content.Intent.createChooser(share,null))
                },Modifier.background(colors.surface,CircleShape)) { Icon(Icons.Outlined.Share,"Share") }
            }
            Spacer(Modifier.height(Regular))
            Column(Modifier.fillMaxWidth().background(colors.primary,RoundedCornerShape(28.dp))
                .then(if(calm) Modifier else Modifier.animateContentSize()).padding(Edge),
                verticalArrangement=Arrangement.spacedBy(Regular)) {
                Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(Gap)) {
                    AppIcon(id,60.dp,row?.avatar)
                    Column(Modifier.weight(1f)) {
                        Code(id.substringBefore('/'),color=Ink)
                        val title=displayName(id)
                        val readable=if(title.length>20) title.replace('-', ' ').replace('_',' ') else title
                        Text(readable,style=if(title.length>15) MaterialTheme.typography.headlineMedium
                            else MaterialTheme.typography.headlineLarge,color=Ink,maxLines=3,overflow=TextOverflow.Ellipsis)
                    }
                }
                if(release!=null) {
                    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(Small)) {
                        listOf("Version" to release.tag, "Size" to (apk?.let { "%.1f MB".format(it.size/1e6) } ?: "—"),
                            "Stars" to (row?.stars?.toString() ?: "—")).forEach { (label,value) ->
                            Column(Modifier.weight(1f)) {
                                Text(label,color=Ink,style=MaterialTheme.typography.bodySmall)
                                Text(value,color=Ink,style=MaterialTheme.typography.titleMedium,maxLines=2,overflow=TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
            if (state.detailLoading) LinearProgressIndicator(Modifier.fillMaxWidth())
            if (state.error) TextButton({ onEvent(Action.Detail(id)) }) { Text(str(R.string.retry)) }
        }
        if (release==null && !state.detailLoading && !state.error) item(key="unavailable", contentType="unavailable") { Text(str(R.string.no_apk)) }
        if (open || release!=null || state.transfer?.request?.repo==id) item(key="install", contentType="install") {
            Column(Modifier.fillMaxWidth()) {
            val transfer=state.transfer?.takeIf { it.request.repo==id }
            if(transfer!=null && transfer.stage!=Stage.Installed) {
                if(transfer.stage==Stage.Downloading) {
                    Surface(shape=ButtonShape,color=MaterialTheme.colorScheme.surface) {
                        Column(Modifier.fillMaxWidth().padding(Regular)) {
                            Text(transfer.request.apk.name,style=MaterialTheme.typography.labelLarge)
                            Text("%.1f MB".format(transfer.request.apk.size/1e6),style=MaterialTheme.typography.bodySmall)
                            Perforation(MaterialTheme.colorScheme.outline)
                            DownloadPill(id,transfer.bytes,transfer.total)
                        }
                    }
                    Text("%.1f MB/s".format(transfer.speed/1e6),style=MaterialTheme.typography.bodySmall)
                } else if(transfer.stage==Stage.Failed) {
                    Text(str(transfer.error ?: R.string.install_error),color=MaterialTheme.colorScheme.error)
                    PressableButton({onEvent(Click.RetryInstall)},Modifier.fillMaxWidth().heightIn(min=ActionHeight)) {
                        Text(str(R.string.retry))
                    }
                    if(transfer.canContinue) TextButton({onEvent(Click.SkipFailed)}) { Text(str(R.string.continue_queue)) }
                } else if(transfer.stage==Stage.Permission) {
                    Text("Allow installs from RepoStore")
                    PressableButton({onEvent(Click.Permission)},Modifier.fillMaxWidth()) { Text("Open settings") }
                } else {
                    Surface(color=MaterialTheme.colorScheme.surfaceContainerHigh,contentColor=MaterialTheme.colorScheme.onSurface,shape=CircleShape) {
                        Row(Modifier.fillMaxWidth().heightIn(min=ActionHeight),horizontalArrangement=Arrangement.Center,
                            verticalAlignment=Alignment.CenterVertically) {
                            CircularProgressIndicator(Modifier.size(Spinner),color=MaterialTheme.colorScheme.primary,strokeWidth=Hairline)
                            Spacer(Modifier.width(Small))
                            Text(str(if(transfer.stage==Stage.Verifying) R.string.verifying else R.string.installing))
                        }
                    }
                }
                if(!downloading && transfer.stage!=Stage.Installing) TextButton({onEvent(Click.Cancel)}) { Text(str(R.string.cancel)) }
            } else PressableButton({
                if (open) onEvent(Action.Open(installed!!.app.packageName)) else onEvent(Click.Install)
            },Modifier.fillMaxWidth().heightIn(min=ActionHeight),enabled = open || (apk != null && state.transfer == null)) {
                Text(str(when {
                    open -> R.string.launch
                    installed != null -> R.string.update
                    else -> R.string.install
                }))
            }
        }
        }
        state.transfer?.takeIf { it.request.repo==id }?.let { t ->
            if(t.hash.isNotEmpty()) item(key="hash", contentType="hash") { Text(str(if(t.verified) R.string.verified else R.string.hash,t.hash),style=MaterialTheme.typography.bodySmall) }
            if(t.stage==Stage.Installed) item(key="installed", contentType="installed") {
                InstallStamp()
                TextButton({onEvent(Click.Cancel)}) { Text(str(R.string.installed)+" · "+str(R.string.close)) }
            }
        }
        if(release!=null) item(key="variants", contentType="variants") {
            Row(verticalAlignment=Alignment.CenterVertically) {
                val abi=apk?.let { ApkPicker.pick(listOf(it),android.os.Build.SUPPORTED_ABIS.toList()).abi }
                Text(abi?.let { "Matches your phone: $it" } ?: if(apk!=null) "Universal APK" else str(R.string.incompatible),
                    Modifier.weight(1f),fontSize=Caption)
                TextButton({ onEvent(Click.Variants) }) { Text("Choose APK") }
            }
            apk?.let { Text(it.name,fontSize=Caption) }
            apk?.digest?.removePrefix("sha256:")?.takeIf { it.matches(Regex("[A-Fa-f0-9]{64}")) }?.let {
                Code("Published SHA-256 · ${it.take(16)}…",color=MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        release?.body?.takeIf { it.isNotBlank() }?.let { body ->
            item(key="notes", contentType="notes") {
                var expanded by remember(id) { mutableStateOf(false) }
                var clipped by remember(body) { mutableStateOf(false) }
                Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface,RoundedCornerShape(22.dp))
                    .then(if(calm) Modifier else Modifier.animateContentSize()).padding(Regular),
                    verticalArrangement=Arrangement.spacedBy(Small)) {
                    Text("Release notes",style=MaterialTheme.typography.titleLarge)
                    release.publishedAt?.let { Code(it.take(10),color=MaterialTheme.colorScheme.onSurfaceVariant) }
                    Text(remember(body) { releaseNotes(body) },maxLines=if(expanded) Int.MAX_VALUE else 4,
                        overflow=TextOverflow.Ellipsis,onTextLayout={ if(!expanded) clipped=it.hasVisualOverflow })
                    if(clipped || expanded) TextButton({expanded=!expanded}) {
                        Text(if(expanded) "Show less" else "Show more")
                    }
                }
            }
        }
        item(key="about", contentType="about") {
            Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface,RoundedCornerShape(22.dp))
                .padding(Regular),verticalArrangement=Arrangement.spacedBy(Small)) {
                Text("About",style=MaterialTheme.typography.titleLarge)
                Text(id,style=MaterialTheme.typography.bodyMedium,color=MaterialTheme.colorScheme.primary)
                row?.description?.takeIf { it.isNotBlank() }?.let { Text(it) }
                row?.let {
                    val license=it.license ?: str(R.string.unknown)
                    Text(if(release==null) str(R.string.metadata,it.stars,license) else "License · $license",
                        style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
                }
                TextButton({ onEvent(Action.Readme(id)) }) { Text(str(R.string.readme)) }
            }
            if(apk!=null) Text("Android verifies the app signature during install.",Modifier.padding(Regular),
                style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    if(downloading) {
        OutlinedButton({onEvent(Click.Cancel)},Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal=Edge,vertical=Small)
            .heightIn(min=Touch),shape=ButtonShape) { Text(str(R.string.cancel)) }
    }
    }
    if (state.variants) ModalBottomSheet(onDismissRequest = { onEvent(Click.Variants) }) {
        LazyColumn {
            item(key="automatic", contentType="automatic") { TextButton({ onEvent(Action.Choose(null)) }) { Text(str(R.string.automatic)) } }
            items(state.pick.candidates,key={"asset/"+it.name},contentType={"asset"}) { file ->
                ListItem(headlineContent = { Text(file.name+" · %.1f MB".format(file.size/1e6)+(if(file==state.pick.best) " · Recommended" else "")) },modifier = Modifier.clickable { onEvent(Action.Choose(file)) })
            }
        }
    }
}

data class ListState(val store: StoreState,val updates: Boolean)
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(state: ListState, onEvent: (Action) -> Unit, browse:()->Unit) {
    val s=state.store
    var history by rememberSaveable { mutableStateOf(false) }
    val rows=if(state.updates) s.updates else if(history) s.library.sortedByDescending { it.app.installedAt } else s.library
    val refresh={ onEvent(Click.Refresh) }
    val pull=rememberPullToRefreshState()
    PullToRefreshBox(isRefreshing=s.refreshing,onRefresh=refresh,state=pull,modifier=Modifier.fillMaxSize(),
        indicator={ Box(Modifier.align(Alignment.TopCenter)) { RefreshBadge(pull,s.refreshing) } }) {
    val scroll = rememberLazyListState()
    LazyColumn(Modifier.fillMaxSize(),state=scroll,contentPadding=PaddingValues(start=Edge,end=Edge,top=Edge,bottom=Edge+WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()),
        verticalArrangement=Arrangement.spacedBy(Gap)) {
        item(key="library", contentType="library") {
            if(state.updates) {
                Masthead("App","updates","APK",rows.size,"available")
                Rule()
                Text(s.lastChecked?.let { "Last checked " + DateFormat.getDateTimeInstance(DateFormat.SHORT,DateFormat.SHORT).format(Date(it)) }
                    ?: "Pull down to check for updates",style=MaterialTheme.typography.bodySmall)
                if(rows.isNotEmpty()) PressableButton({onEvent(Click.UpdateAll)},enabled=s.transfer==null) {
                    Text(str(R.string.update_all)+" (${rows.size})")
                }
            } else {
                Masthead("Your","library","LOCAL",s.library.size,"installed")
                Rule()
                SegmentedControl(listOf("Installed","History"),if(history) 1 else 0) { history=it==1 }
            }
            if(s.refreshing && rows.isEmpty()) Skeleton()
            else if(s.error) EmptyState("Couldn’t refresh apps","Retry",refresh)
            else if(rows.isEmpty()) {
                if(state.updates) EmptyState("You're all caught up","Check again",refresh) { RepoCat(asleep=true) }
                else EmptyState(if(history) "No installation history" else "Nothing installed yet","Browse apps",browse) { RepoCat() }
            }
        }
        items(rows,key={it.app.repoId},contentType={if(history) "history" else "app"}) { row ->
            if(history) ListItem(headlineContent={Text(displayName(row.app.repoId))},
                supportingContent={Text(row.app.installedTag+" · Installed "+DateFormat.getDateInstance().format(Date(row.app.installedAt)))},
                leadingContent={AppIcon(row.app.repoId,Touch,s.repos[row.app.repoId]?.avatar)})
            else Surface(shape=CardShape,color=MaterialTheme.colorScheme.surface) {
                Column(Modifier.fillMaxWidth().padding(Gap)) {
                    Row(verticalAlignment=Alignment.CenterVertically) {
                        AppIcon(row.app.repoId,Touch,s.repos[row.app.repoId]?.avatar)
                        TextButton({ onEvent(Action.Detail(row.app.repoId)) }) { Text(displayName(row.app.repoId)) }
                    }
                    Text(if(row.update) row.version+" to "+row.latest!!.tag else row.version,fontSize=Caption)
                    if(row.update) row.latest?.body?.takeIf { it.isNotBlank() }?.let { notes ->
                        var expanded by rememberSaveable(row.app.repoId) { mutableStateOf(false) }
                        TextButton({expanded=!expanded}) { Text(if(expanded) "Hide changes" else "What’s new") }
                        if (expanded) { Text(remember(notes) { releaseNotes(notes) }) }
                    }
                    if(row.update) row.latest?.publishedAt?.let { Text(it.take(10),style=MaterialTheme.typography.bodySmall) }
                    Row {
                        if (!state.updates) {
                            TextButton({ onEvent(Action.Open(row.app.packageName)) }) { Text(str(R.string.launch)) }
                            TextButton({ onEvent(Action.Remove(row.app.packageName)) }) { Text(str(R.string.remove)) }
                        } else {
                            TextButton({ onEvent(Action.Detail(row.app.repoId)) }) { Text(str(R.string.update)) }
                            TextButton({ onEvent(Action.Pref(row.pref.copy(skipped = row.latest?.tag))) }) { Text(str(R.string.skip)) }
                        }
                    }
                    if (!state.updates && row.pref.skipped != null)
                        TextButton({ onEvent(Action.Pref(row.pref.copy(skipped = null))) }) { Text(str(R.string.unskip)) }
                    Toggle(R.string.ignore,row.pref.ignored) { onEvent(Action.Pref(row.pref.copy(ignored = it))) }
                }
            }
        }
    }
    }
}

@Composable
fun Status(state: StoreState, onEvent: (Action) -> Unit,detail:Boolean) {
    Column(Modifier.fillMaxWidth().padding(horizontal = Edge)) {
        if (state.blockedUntil > System.currentTimeMillis())
            Text(str(R.string.rate_limit,DateFormat.getTimeInstance().format(Date(state.blockedUntil))))
        else if (state.error) TextButton({ onEvent(Click.Dismiss) }) { Text(str(R.string.cached)) }
        val t = state.transfer ?: return@Column
        if(detail && t.request.repo==state.selected) return@Column
        Text(t.request.repo)
        when (t.stage) {
            Stage.Downloading -> {
                val percent = downloadPercent(t.bytes, t.total)
                Text(downloadLabel(t.bytes, t.total) + " · %.1f MB/s".format(t.speed/1e6))
                if (percent == null) LinearProgressIndicator(Modifier.fillMaxWidth())
                else LinearProgressIndicator(progress = { percent / 100f },modifier = Modifier.fillMaxWidth())
            }
            Stage.Permission -> PressableButton({ onEvent(Click.Permission) }) { Text(str(R.string.permission)) }
            Stage.Verifying -> Text(str(R.string.verifying))
            Stage.Installing -> Text(str(R.string.installing))
            Stage.Installed -> InstallStamp()
            Stage.Failed -> {
                Text(str(t.error ?: R.string.install_error))
                if (t.canContinue) TextButton({ onEvent(Click.SkipFailed) }) { Text(str(R.string.continue_queue)) }
                TextButton({ onEvent(Click.RetryInstall) }) { Text(str(R.string.retry)) }
            }
        }
        if (t.hash.isNotEmpty()) Text(str(if (t.verified) R.string.verified else R.string.hash,t.hash),style = MaterialTheme.typography.bodySmall)
        if (t.stage != Stage.Installing) TextButton({ onEvent(Click.Cancel) }) {
            Text(str(if (t.stage == Stage.Installed || t.stage == Stage.Failed) R.string.close else R.string.cancel))
        }
    }
}
