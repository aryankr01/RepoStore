package com.repostore.app.ui.screens

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import android.view.HapticFeedbackConstants
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.ui.platform.LocalView
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.semantics.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.*
import androidx.compose.ui.unit.*
import com.repostore.app.ui.theme.*

private data class Pick(val id:String, val caption:String)
private val picks = listOf(
    Pick("AntennaPod/AntennaPod","Podcasts on your own terms"),
    Pick("localsend/localsend","Share files across devices"),
    Pick("JunkFood02/Seal","Save video and audio offline")
)
private val names = mapOf("localsend" to "LocalSend","termux-app" to "Termux","jellyfin-android" to "Jellyfin",
    "MaterialFiles" to "Material Files","lawnchair" to "Lawnchair","Aegis" to "Aegis Authenticator")
fun displayName(id:String):String {
    val repo = id.substringAfter('/')
    return if (id.equals("Droid-ify/client",true)) "Droid-ify" else names[repo] ?: repo
}
@Composable
fun Accent(prefix: String, word: String, suffix: String = "", big: Boolean = false) {
    Text(prefix + word + suffix, style = if (big) MaterialTheme.typography.displayLarge else MaterialTheme.typography.headlineLarge)
}

internal val StripHeight = 28.dp
private val StripInset = 10.dp
private val PullUp = 14.dp

// Front first. Moving one ticket preserves the relative order of the others.
internal fun promoteTicket(order: IntArray, depth: Int): IntArray {
    require(depth in order.indices)
    return IntArray(order.size) { i ->
        when {
            i == 0 -> order[depth]
            i <= depth -> order[i-1]
            else -> order[i]
        }
    }
}

@Composable
internal fun TicketHero(onEvent:(Action)->Unit, tear:Tear, store:StoreState) {
    var order by rememberSaveable { mutableStateOf(IntArray(picks.size) { it }) }
    var fromDepth by remember { mutableIntStateOf(0) }
    val front = order.first()
    val view = LocalView.current
    val calm = LocalAppearance.current.reduced
    val frontTop = Touch + StripHeight
    val motion = remember(front,calm) { Animatable(if (calm || fromDepth==0) 1f else 0f) }
    LaunchedEffect(motion) {
        if (motion.value == 1f) return@LaunchedEffect
        motion.animateTo(-.2f,tween(105))
        motion.animateTo(1f,spring(dampingRatio=.76f,stiffness=320f))
        fromDepth = 0
    }

    fun promote(index:Int) {
        val depth = order.indexOf(index)
        if (tear.active != null || depth <= 0) return
        // Commit on tap, independently of animation completion or cancellation.
        fromDepth = if (calm) 0 else depth
        order = promoteTicket(order, depth)
        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
    }

    val accent = MaterialTheme.colorScheme.secondaryContainer
    fun color(index:Int) = if (index==0) accent else TagColors[index]
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,
        horizontalArrangement=Arrangement.spacedBy(Tiny)) {
        Text("Editor’s picks",Modifier.weight(1f),style=MaterialTheme.typography.headlineLarge)
        picks.indices.forEach { index ->
            val width by animateDpAsState(if(index==front) 26.dp else 8.dp,
                if(calm) snap() else spring(stiffness=460f),label="Active ticket")
            Spacer(Modifier.size(width,8.dp).background(color(index),CircleShape))
        }
    }
    Box(Modifier.fillMaxWidth().padding(bottom=Gap)) {
        // Each label and its click handler share the same node. The extra 20 dp
        // extends up for the top strip and down for the lower strip.
        Column(Modifier.fillMaxWidth()) {
            for (depth in order.lastIndex downTo 1) {
                val index = order[depth]
                val name = displayName(picks[index].id)
                val inset = StripInset*depth
                Box(Modifier.fillMaxWidth().padding(horizontal=inset).height(Touch)
                    .clickable(enabled=tear.active == null, role=Role.Button,
                        onClickLabel="Bring $name to the front",
                        interactionSource=remember { MutableInteractionSource() }, indication=null) {
                        promote(index)
                    }) {
                    Box(Modifier.fillMaxWidth().height(Touch)
                        .offset(y=if(depth==2) Touch-StripHeight else 0.dp)
                        .graphicsLayer {
                            if (depth <= fromDepth) {
                                translationY = StripHeight.toPx()*(1f-motion.value.coerceIn(0f,1f))
                            }
                        }
                        .shadow(3.dp,CardShape,clip=false)
                        .background(color(index),CardShape).border(Hairline,Ink,CardShape)) {
                        Row(Modifier.fillMaxWidth().height(StripHeight).padding(horizontal=Regular),
                            verticalAlignment=Alignment.CenterVertically) {
                            Code(name,Modifier.weight(1f),Ink)
                            Code("↑",color=Ink)
                        }
                    }
                }
            }
        }
        key(front) {
            Box(Modifier.fillMaxWidth().padding(top=frontTop).graphicsLayer {
                val travel = 1f-motion.value
                translationY = -StripHeight.toPx()*fromDepth*travel -
                    PullUp.toPx()*(-motion.value*5f).coerceIn(0f,1f)
                scaleX = 1f - fromDepth*travel.coerceIn(0f,1f)*2f*StripInset.toPx()/size.width.coerceAtLeast(1f)
            }) {
                TicketFace(front,picks[front],color(front),store,tear,fromDepth==0,onEvent)
            }
        }
    }
}

@Composable
private fun TicketFace(index:Int, pick:Pick, color:Color, store:StoreState, tear:Tear,
    ready:Boolean, onEvent:(Action)->Unit) {
    val stub = rememberGraphicsLayer()
    val showHint = !LocalAppearance.current.hasTornTicket && !LocalAppearance.current.reduced
    val open = { if (ready && tear.active == null) onEvent(Action.Detail(pick.id)) }
    val repo = store.repos[pick.id]
    val version = store.releases[pick.id]?.firstOrNull()?.tag
    Column(Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().ticketPaper(true,color,index,tear,stub)
            // Reserve the lower strip's touch extension before the front click target.
            .padding(top=Touch-StripHeight)
            .clickable(enabled=ready, role=Role.Button, onClickLabel="View app", onClick=open)
            .padding(horizontal=Regular).padding(top=Large-(Touch-StripHeight),bottom=Regular),verticalArrangement=Arrangement.spacedBy(Gap)) {
            Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(Gap)) {
                AppIcon(pick.id,Touch,repo?.avatar,Modifier.border(1.dp,Ink,MarkShape))
                Column(Modifier.weight(1f)) {
                    Text(displayName(pick.id),style=MaterialTheme.typography.headlineLarge,color=Ink,letterSpacing=(-1).sp)
                    Code(version ?: pick.id,color=Ink)
                }
                Text("↗",color=Ink,fontSize=24.sp)
            }
            Text(pick.caption,color=Ink,style=MaterialTheme.typography.bodyMedium)
        }
        val gesture = if (ready) Modifier.tearGesture(tear,index,stub) {
            onEvent(Action.Detail(pick.id))
        } else Modifier
        Row(Modifier.fillMaxWidth().then(gesture)
            .ticketPaper(false,color,index,tear,stub).clickable(enabled=ready,onClick=open)
            .padding(horizontal=Regular,vertical=Gap),
            verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(Gap)) {
            RepoBars(pick.id,Modifier.weight(1f))
            Column(horizontalAlignment=Alignment.End) {
                Code(if(showHint) "↓ Pull to tear" else repo?.let { "★ ${it.stars}" } ?: "ANDROID",color=Ink)
                Text("View app ↗",style=MaterialTheme.typography.labelLarge,color=Ink)
            }
        }
    }
}

@Composable
fun DownloadPill(id:String,bytes:Long,total:Long) {
    val calm=LocalAppearance.current.reduced
    val ratio=if(total>0) (bytes.toFloat()/total).coerceIn(0f,1f) else 0f
    val fraction by animateFloatAsState(ratio,if(calm) snap() else movement(),label="Transferred")
    val color=MaterialTheme.colorScheme.primaryContainer
    val text=downloadLabel(bytes,total)
    Box(Modifier.fillMaxWidth().heightIn(min=ActionHeight).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerHighest),
        contentAlignment=Alignment.Center) {
        Box(Modifier.matchParentSize().graphicsLayer {
            translationX = size.width * (fraction.coerceIn(0f, 1f) - 1f)
        }.background(color))
        Text(text, Modifier.padding(Small).background(MaterialTheme.colorScheme.surface, ButtonShape)
            .padding(horizontal=Gap, vertical=Tiny), color=MaterialTheme.colorScheme.onSurface, fontSize=Caption)
    }
}
