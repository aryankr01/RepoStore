package com.repostore.app.ui.screens

import android.app.NotificationManager
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil.compose.AsyncImage
import com.repostore.app.BuildConfig
import com.repostore.app.R
import com.repostore.app.ui.theme.*
import java.text.DateFormat
import java.util.Date

private val cardEdge = BorderStroke(1.dp, Night.outline)
private val cardCorners = RoundedCornerShape(24.dp)

@Composable
internal fun AccountScreen(state:SessionState,onEvent:(Event)->Unit,store:StoreState,
    send:(Action)->Unit,back:()->Unit,updates:()->Unit,library:()->Unit) {
    val calmMotion = LocalAppearance.current.reduced
    val signedIn = state.phase==Phase.SIGNED_IN
    var confirm by rememberSaveable { mutableStateOf(false) }
    MaterialTheme(colorScheme=Night) {
        CompositionLocalProvider(LocalContentColor provides Night.onSurface) {
            Box(Modifier.fillMaxSize().background(Ink).background(rememberMatteGrain())) {
                Column(Modifier.fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top+WindowInsetsSides.Horizontal))) {
                    Row(Modifier.fillMaxWidth().padding(horizontal=Edge,vertical=Small),
                        verticalAlignment=Alignment.CenterVertically) {
                        IconButton(back,Modifier.background(Night.surface,CircleShape).border(cardEdge,CircleShape)) {
                            Icon(Icons.AutoMirrored.Outlined.ArrowBack,stringResource(R.string.back))
                        }
                        Spacer(Modifier.width(Regular))
                        Text("Account",Modifier.weight(1f),style=MaterialTheme.typography.headlineLarge)
                        AccountShapes(calmMotion)
                    }
                    val bottom=WindowInsets.safeDrawing.asPaddingValues().calculateBottomPadding()
                    Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState())
                        .padding(start=Edge,end=Edge,top=Small,bottom=Large+bottom),
                        horizontalAlignment=Alignment.CenterHorizontally,
                        verticalArrangement=Arrangement.spacedBy(Regular)) {
                        Column(Modifier.fillMaxWidth()) {
                            AccountProfile(state,onEvent)
                            OfflineNotice()
                            Status(store,send,detail=false)
                        }
                        StoreShortcuts(store,library,updates)
                        RepoStoreUpdates(store, send)
                        AccountSettings(store,send,signedIn)
                        if(signedIn) TextButton(onClick={ confirm=true },
                            modifier=Modifier.fillMaxWidth()) {
                            Text("Sign out",color=Night.error)
                        }
                    }
                }
            }
            if(confirm && signedIn) AlertDialog(
                onDismissRequest={confirm=false},
                title={ Text("Sign out of GitHub?") },
                text={ Text("You’ll need to sign in again to access your account.") },
                confirmButton={ TextButton({ confirm=false; onEvent(Event.LOGOUT) }) { Text("Sign out") } },
                dismissButton={ TextButton({ confirm=false }) { Text("Cancel") } }
            )
        }
    }
}

@Composable
private fun AccountProfile(state:SessionState,onEvent:(Event)->Unit) {
    val user=state.profile
    val signedIn=state.phase==Phase.SIGNED_IN
    val avatar=user?.avatar?.takeIf { it.startsWith("https://avatars.githubusercontent.com/") }
    Surface(Modifier.fillMaxWidth(),shape=cardCorners,color=MatteGreen,contentColor=Ink) {
        Row(Modifier.padding(Edge),verticalAlignment=Alignment.CenterVertically,
            horizontalArrangement=Arrangement.spacedBy(Regular)) {
            Box(Modifier.size(68.dp).clip(CircleShape).background(Ink),
                contentAlignment=Alignment.Center) {
                Icon(Icons.Outlined.AccountCircle,null,Modifier.size(52.dp),tint=MatteGreen)
                if(avatar!=null) AsyncImage(avatar,null,Modifier.fillMaxSize())
            }
            Column(Modifier.weight(1f)) {
                Code(if(signedIn) "GITHUB" else "LOCAL PROFILE",color=Ink)
                Text(when {
                    user!=null -> stringResource(R.string.handle,user.login)
                    signedIn -> "GitHub account"
                    else -> "Guest"
                },style=MaterialTheme.typography.headlineMedium)
                Text(if(signedIn) "Signed in with GitHub" else stringResource(R.string.warning),
                    style=MaterialTheme.typography.bodyMedium)
                if(signedIn && user==null) {
                    Text(stringResource(R.string.offline),style=MaterialTheme.typography.bodySmall)
                    TextButton({onEvent(Event.RETRY)}) { Text(stringResource(R.string.retry),color=Ink) }
                }
                if(!signedIn) Button({onEvent(Event.LOGOUT)},
                    colors=ButtonDefaults.buttonColors(containerColor=Ink,contentColor=MatteGreen)) {
                    Text(stringResource(R.string.login))
                }
            }
        }
    }
}

@Composable
private fun AccountShapes(calm: Boolean) {
    val progress = remember { Animatable(if (calm) 1f else 0f) }
    LaunchedEffect(calm) {
        if (calm) progress.snapTo(1f) else progress.animateTo(1f,tween(460))
    }
    Canvas(Modifier.size(76.dp,22.dp)) {
        val side = size.height
        val shift = (size.width-side)/2 * progress.value
        drawRect(MatteBlue,Offset(center.x-side/2-shift,0f),androidx.compose.ui.geometry.Size(side,side))
        drawPath(Path().apply {
            moveTo(center.x+shift+side/2,0f)
            lineTo(center.x+shift+side/2,side)
            lineTo(center.x+shift-side/2,side)
            close()
        },MattePink)
        drawCircle(MatteGreen,side/2,center)
    }
}

@Composable
private fun AccountCard(content:@Composable ColumnScope.()->Unit) {
    Column(Modifier.fillMaxWidth().clip(cardCorners).background(Night.surface),content=content)
}

@Composable
private fun SettingsCard(name:String,content:@Composable ColumnScope.()->Unit) {
    AccountCard {
        Column(Modifier.fillMaxWidth().padding(horizontal=Edge,vertical=Regular)) {
            Text(name,style=MaterialTheme.typography.titleMedium,color=MatteBlue)
            Spacer(Modifier.height(Small))
            content()
        }
    }
}

@Composable
private fun RepoStoreUpdates(store: StoreState, send: (Action) -> Unit) {
    val calm = LocalAppearance.current.reduced
    val checking = store.selfCheck == CheckStatus.Checking
    SettingsCard("RepoStore") {
        Text("Installed  ·  v${BuildConfig.VERSION_NAME}", color = Night.onSurfaceVariant)
        androidx.compose.animation.Crossfade(
            targetState = store.selfCheck, animationSpec = tween(if (calm) 0 else 220),
            label = "Release status"
        ) { status ->
            Text(when (status) {
                CheckStatus.Idle -> "Check GitHub for a new version"
                CheckStatus.Checking -> "Checking GitHub…"
                CheckStatus.Current -> "You’re up to date"
                CheckStatus.Available -> "${store.updateTag} is available"
                CheckStatus.Failed -> "Couldn’t check GitHub. Try again."
            }, modifier = Modifier.padding(vertical = Small), color = Night.onSurface)
        }
        store.updateTag?.let { tag ->
            Button(onClick = { send(Action.Click.ViewRelease) }, modifier = Modifier.fillMaxWidth()) {
                Text("View $tag on GitHub")
            }
        }
        OutlinedButton(onClick = { send(Action.Click.CheckNow) }, enabled = !checking,
            modifier = Modifier.fillMaxWidth()) {
            if (checking && !calm) {
                CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(Small))
            }
            Text(if (checking) "Checking…" else "Check for updates")
        }
    }
}

@Composable
private fun AccountSettings(store:StoreState,send:(Action)->Unit,signedIn:Boolean) {
    val appearance=LocalAppearance.current
    SettingsCard("Downloads") {
        RepoSwitch(stringResource(R.string.pre),"Include preview builds",store.options.pre) {
            send(Action.Settings(store.options.copy(pre=it)))
        }
        RepoSwitch(stringResource(R.string.wifi),"Save mobile data",store.options.wifi) {
            send(Action.Settings(store.options.copy(wifi=it)))
        }
    }
    SettingsCard("Appearance") {
        RepoSwitch("Calm motion","Reduce movement",appearance.calm,change=appearance::motion)
    }
    SettingsCard("Notifications") { NotificationOptions(send) }
    SettingsCard("API limit") {
        Text(store.remaining?.let { "%,d requests left".format(it) } ?: stringResource(R.string.unknown))
        store.remaining?.let { left ->
            LinearProgressIndicator(progress={ (left / (if(signedIn) 5000f else 60f)).coerceIn(0f,1f) },
                modifier=Modifier.fillMaxWidth().padding(vertical=Gap),color=MatteBlue,
                trackColor=Night.onSurface.copy(alpha=.18f))
        }
        if(store.blockedUntil>System.currentTimeMillis()) {
            Text("Retry after "+DateFormat.getTimeInstance().format(Date(store.blockedUntil)),
                style=MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun NotificationOptions(send:(Action)->Unit) {
    val context=LocalContext.current
    val lifecycle=LocalLifecycleOwner.current.lifecycle
    val manager=remember(context) { context.getSystemService(NotificationManager::class.java) }
    var enabled by remember { mutableStateOf(manager?.areNotificationsEnabled()==true) }
    DisposableEffect(lifecycle,manager) {
        val observer=LifecycleEventObserver { _,event ->
            if(event==Lifecycle.Event.ON_RESUME) enabled=manager?.areNotificationsEnabled()==true
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    var requested by rememberSaveable { mutableStateOf(false) }
    val ask=Build.VERSION.SDK_INT>=33 && !enabled && !requested
    Text(if(enabled) "Update alerts are on" else "Update alerts are off")
    Spacer(Modifier.height(Small))
    OutlinedButton(onClick={
        if(ask) {
            requested=true
            send(Action.Click.Notifications)
        } else {
            val intent=Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE,context.packageName)
            runCatching { context.startActivity(intent) }.onFailure { send(Action.Click.Failed) }
        }
    },border=BorderStroke(1.dp,Night.onSurface.copy(alpha=.55f))) {
        Text(if(ask) stringResource(R.string.enable_notifications) else "Manage notifications")
    }
}
