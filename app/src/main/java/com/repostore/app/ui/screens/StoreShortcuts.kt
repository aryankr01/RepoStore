package com.repostore.app.ui.screens

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.repostore.app.ui.theme.*

@Composable
internal fun StoreShortcuts(store:StoreState, library:()->Unit, updates:()->Unit) {
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min),horizontalArrangement=Arrangement.spacedBy(Gap)) {
        Shortcut("Library",store.library.size,false,library,store)
        Shortcut("Updates",store.updates.size,true,updates,store)
    }
}

@Composable
private fun RowScope.Shortcut(label:String,count:Int,updates:Boolean,open:()->Unit,store:StoreState) {
    val calm = LocalAppearance.current.reduced
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val pressure = animateFloatAsState(if(pressed && !calm) 1f else 0f,
        spring(dampingRatio=.72f,stiffness=600f),label="Shortcut press")
    val arrival = remember { Animatable(if(calm) 1f else 0f) }
    LaunchedEffect(calm) {
        if(calm) arrival.snapTo(1f)
        else arrival.animateTo(1f,tween(380,if(updates) 75 else 0,LinearOutSlowInEasing))
    }
    val hue = if(!updates) MatteBlue else if(count==0) MatteGreen else MattePink
    Column(Modifier.weight(1f).fillMaxHeight().graphicsLayer {
        scaleX=1f-.045f*pressure.value
        scaleY=scaleX
        translationY=(1f-arrival.value)*14.dp.toPx()
        alpha=arrival.value
    }.clip(RoundedCornerShape(24.dp)).background(Night.surface)
        .clickable(interaction,LocalIndication.current,role=Role.Button,onClick=open)
        .padding(horizontal=Regular,vertical=Gap)) {
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) {
            Canvas(Modifier.size(36.dp)) {
                val u=size.width/36
                val t=arrival.value-pressure.value*.55f
                drawRoundRect(hue,cornerRadius=CornerRadius(u*(11+7*pressure.value)))
                if(updates) {
                    drawArc(Ink,-90f,360f*t,true,Offset(7*u,7*u),Size(22*u,22*u))
                    val points=if(count==0) listOf(13 to 18,17 to 22,23 to 15)
                        else listOf(18 to 12,18 to 23,14 to 19,18 to 23,22 to 19)
                    points.zipWithNext { a,b ->
                        drawLine(hue,Offset(a.first*u,a.second*u),Offset(b.first*u,b.second*u),2*u,StrokeCap.Round)
                    }
                } else {
                    for(i in -1..1) rotate(i*18f*t,Offset(18*u,25*u)) {
                        drawRoundRect(Ink,Offset(11*u,9*u),Size(14*u,18*u),CornerRadius(3*u))
                        drawRoundRect(hue,Offset(11*u,9*u),Size(14*u,18*u),CornerRadius(3*u),style=Stroke(1.4f*u))
                    }
                    drawLine(hue,Offset(15*u,14*u),Offset(21*u,14*u),2*u,StrokeCap.Round)
                }
            }
            if(calm) Code(count.toString(),color=hue)
            else AnimatedContent(count,transitionSpec={
                slideInVertically { it } + fadeIn() togetherWith slideOutVertically { -it } + fadeOut()
            },label="Repository count") { Code(it.toString(),color=hue) }
        }
        Spacer(Modifier.height(Small))
        Text(label,style=MaterialTheme.typography.titleMedium)
        Text(when {
            !updates -> if(count==0) "Nothing installed" else "Installed apps"
            store.refreshing -> "Checking…"
            count>0 -> "Ready to install"
            store.library.isEmpty() -> "Check for updates"
            store.lastChecked==null || store.error -> "Check for updates"
            else -> "Up to date"
        },style=MaterialTheme.typography.bodySmall,color=Night.onSurfaceVariant)
    }
}
