package com.repostore.app.ui.navigation

import com.repostore.app.ui.theme.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.animation.*
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.ui.graphics.TransformOrigin
import com.repostore.app.ui.theme.LocalAppearance
import androidx.compose.material3.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.navigation.compose.*
import com.repostore.app.ui.screens.*

internal enum class Tab(val title: String) {
    Games("Games"), Apps("Apps"), Web("Web Apps"), Reads("Reads")
}

internal fun switchingTabs(from:String?, to:String?):Boolean =
    from != to && Tab.entries.any { it.name==from } && Tab.entries.any { it.name==to }

private fun tabEnter(calm:Boolean):EnterTransition {
    if (calm) return fadeIn(tween(120))
    return fadeIn(tween(180, easing=LinearOutSlowInEasing)) +
        scaleIn(tween(210, easing=LinearOutSlowInEasing), initialScale=.985f,
            transformOrigin=TransformOrigin(.5f,.08f))
}

private fun tabExit() = fadeOut(tween<Float>(110))

internal fun tabScheme(tab: Tab): ColorScheme = when (tab) {
    Tab.Games -> gameScheme
    Tab.Web -> portalScheme
    Tab.Apps, Tab.Reads -> palette(tab).copy(
        background=MatteBlack, surfaceDim=MatteBlack, surfaceContainerLowest=MatteBlack
    )
}

@Composable
fun Root(state: SessionState, store: StoreState, coldStart: Boolean, session: (Event) -> Unit, dispatch: (Action) -> Unit) {
    val appearance = LocalAppearance.current
    var showingLogo by remember { mutableStateOf(coldStart && !appearance.reduced) }
    val inStore = state.phase == Phase.SIGNED_IN || state.phase == Phase.GUEST
    if (inStore) {
        androidx.lifecycle.compose.LifecycleResumeEffect(Unit) {
            dispatch(Action.Click.AutoCheck)
            onPauseOrDispose { }
        }
    }
    val nav = if (inStore) rememberNavController() else null
    val route = nav?.currentBackStackEntryAsState()?.value?.destination?.route
    val active = Tab.entries.firstOrNull { it.name == route }
    val tabColors = remember(active) { active?.let(::tabScheme) }
    var launch by remember { mutableStateOf<PortalLaunch?>(null) }
    val colors = tabColors ?: MaterialTheme.colorScheme
    Surface(Modifier.fillMaxSize(), color = colors.background, contentColor = colors.onBackground) {
        Box(Modifier.fillMaxSize()) {
            if (active != null) Spacer(Modifier.matchParentSize().background(rememberMatteGrain()))
            val safeSides = if (route=="account") Modifier
                else Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
            Box(Modifier.fillMaxSize().then(safeSides).imePadding()) {
                if (nav == null) {
                    Scaffold { padding -> Box(Modifier.padding(padding)) { LoginScreen(state,session) } }
                } else StoreContent(nav, tabColors, state, store, session, dispatch) { if (launch==null) launch=it }
            }
            launch?.let { target ->
                if (active == Tab.Web) PortalTransition(target,appearance.reduced) { launch=null }
                else LaunchedEffect(target) { launch=null }
            }
            if (inStore && !showingLogo && store.showUpdate && store.transfer == null &&
                store.updateTag != null && !store.variants && !store.focused) {
                val dismiss = { dispatch(Action.Click.HideUpdate) }
                AlertDialog(
                    onDismissRequest = dismiss,
                    title = { Text("RepoStore ${store.updateTag} is ready") },
                    text = { Text("See what changed and download the APK from GitHub. You can also find this release in Account.") },
                    confirmButton = {
                        Button(onClick = { dispatch(Action.Click.ViewRelease); dismiss() }) { Text("View release") }
                    },
                    dismissButton = { TextButton(onClick = dismiss) { Text("Dismiss") } }
                )
            }
            if (showingLogo) BootOverlay { showingLogo = false }
        }
    }
}

@Composable
private fun StoreContent(nav: androidx.navigation.NavHostController, tabColors: ColorScheme?, state: SessionState, store: StoreState, session: (Event) -> Unit,
    dispatch: (Action) -> Unit, portal:(PortalLaunch)->Unit) {
    val route = nav.currentBackStackEntryAsState().value?.destination?.route
    val send: (Action) -> Unit = {
        dispatch(it)
        if (it is Action.Detail && route != "detail") nav.navigate("detail")
    }
    val calm=LocalAppearance.current.reduced
    fun select(tab:Tab) {
        if (nav.currentDestination?.route == "library") {
            nav.popBackStack(Tab.Apps.name, inclusive=false)
        }
        if (nav.currentDestination?.route == "updates") nav.popBackStack()
        val current = nav.currentDestination?.route ?: return
        if (current == tab.name) return
        // Keep Apps as the root. Switch non-root tabs in one navigation operation.
        if (tab == Tab.Apps) {
            nav.popBackStack(Tab.Apps.name, inclusive=false, saveState=true)
            return
        }
        nav.navigate(tab.name) {
            popUpTo(Tab.Apps.name) { saveState=true }
            launchSingleTop=true
            restoreState=true
        }
    }
    val active = Tab.entries.firstOrNull { it.name==route }
    var previous by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(Tab.Apps) }
    if (active!=null) SideEffect { previous=active }
    val scheme = tabColors ?: remember(previous) { palette(previous) }
    val showDock = active != null
    var splash by remember { mutableStateOf<Offset?>(null) }
    var origin by remember { mutableStateOf(Offset.Zero) }
    fun openAccount() {
        if (nav.currentDestination?.route == route && active != null)
            nav.navigate("account") { launchSingleTop = true }
    }
    MaterialTheme(colorScheme=scheme) {
        Box(Modifier.fillMaxSize().onGloballyPositioned { origin=it.positionInRoot() }) {
            Column(Modifier.fillMaxSize()) {
                if (!showDock && route!="account") {
                    Column(Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top))) {
                        OfflineNotice()
                        Status(store,send,route=="detail")
                    }
                }
                if (route in listOf("library","updates")) {
                    IconButton({ nav.popBackStack() },Modifier.padding(start=Edge,top=Small)
                        .background(scheme.surface, androidx.compose.foundation.shape.CircleShape)) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack,"Back")
                    }
                }
                NavHost(nav, startDestination=Tab.Apps.name, modifier=Modifier.weight(1f).fillMaxWidth(),
                    enterTransition = {
                        when {
                            switchingTabs(initialState.destination.route,targetState.destination.route) -> tabEnter(calm)
                            !calm && targetState.destination.route == "account" ->
                                scaleIn(tween(240, easing=LinearOutSlowInEasing), initialScale=1.05f,
                                    transformOrigin=TransformOrigin(.5f,.2f))
                            !calm && targetState.destination.route in listOf("detail","library","updates") ->
                                fadeIn(tween(180)) + slideInVertically(tween(285,easing=LinearOutSlowInEasing)) { it/10 }
                            else -> EnterTransition.None
                        }
                    },
                    exitTransition = {
                        if (switchingTabs(initialState.destination.route,targetState.destination.route)) tabExit()
                        else ExitTransition.None
                    },
                    popEnterTransition = {
                        if (switchingTabs(initialState.destination.route,targetState.destination.route)) tabEnter(calm)
                        else EnterTransition.None
                    },
                    popExitTransition = {
                        when {
                            switchingTabs(initialState.destination.route,targetState.destination.route) -> tabExit()
                            !calm -> fadeOut(tween(145)) + slideOutVertically(tween(165)) { it/14 }
                            else -> ExitTransition.None
                        }
                    }) {
                    Tab.entries.forEach { tab ->
                        composable(tab.name) { entry ->
                            // Apps is the retained root for this store session.
                            val owner = remember(entry) { nav.getBackStackEntry(Tab.Apps.name) }
                            val catalog: Catalog = androidx.lifecycle.viewmodel.compose.viewModel(owner)
                            // Both pages are drawn briefly. Keep each one's original palette.
                            val pageColors = remember(tab) { tabScheme(tab) }
                            MaterialTheme(colorScheme=pageColors) {
                                CompositionLocalProvider(LocalContentColor provides pageColors.onBackground) {
                                    TabScreen(tab, catalog, store, send, state.profile?.avatar, portal,
                                        library = { nav.navigate("library") { launchSingleTop=true } },
                                        updates = { nav.navigate("updates") { launchSingleTop=true } },
                                        account = { center ->
                                            if (calm) openAccount()
                                            else if (splash == null) splash = center-origin
                                        })
                                }
                            }
                        }
                    }
                    composable("updates") { LibraryScreen(ListState(store,true),send) { select(Tab.Apps) } }
                    composable("library") { LibraryScreen(ListState(store,false),send) { select(Tab.Apps) } }
                    composable("account") {
                        AccountScreen(state,session,store,send,back={ nav.popBackStack() },
                            updates = { nav.navigate("updates") { launchSingleTop=true } },
                            library = { nav.navigate("library") { launchSingleTop=true } })
                    }
                    composable("detail") {
                        if (store.selected.isEmpty()) LaunchedEffect(Unit) { nav.popBackStack() }
                        else DetailScreen(store,send) { nav.popBackStack() }
                    }
                }
            }
            val density = androidx.compose.ui.platform.LocalDensity.current
            if (showDock && WindowInsets.ime.getBottom(density)==0) {
                Box(Modifier.align(Alignment.BottomCenter).navigationBarsPadding()) {
                    FloatingDock(route, calm, select=::select)
                }
            }
            splash?.let { center ->
                AccountSplash(center, ::openAccount) { splash=null }
            }
        }
    }
}

@androidx.compose.ui.tooling.preview.Preview(name="Night",uiMode=android.content.res.Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun DockPreview() {
    MaterialTheme(colorScheme=Night, typography=storeTypography()) {
        FloatingDock(Tab.Apps.name,true){}
    }
}
