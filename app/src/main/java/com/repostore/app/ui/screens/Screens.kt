package com.repostore.app.ui.screens

import com.repostore.app.ui.theme.*
import androidx.compose.foundation.layout.*
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.repostore.app.R
import com.repostore.app.auth.Problem

@Composable
private fun Page(content: @Composable ColumnScope.() -> Unit) {
    val scroll = rememberScrollState()
    Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(Edge),
        verticalArrangement = Arrangement.spacedBy(Regular, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally, content = content)
}

private fun Problem.message() = when (this) {
    Problem.EXPIRED -> R.string.expired
    Problem.DENIED -> R.string.denied
    Problem.NETWORK -> R.string.network
    Problem.STORAGE -> R.string.storage
    Problem.CONFIGURATION -> R.string.configuration
    Problem.UNAUTHORIZED -> R.string.unauthorized
    Problem.BROWSER -> R.string.browser
    Problem.SERVICE -> R.string.service
}

@Composable
fun LoginScreen(state: SessionState, onEvent: (Event) -> Unit) = Page {
    val calm=LocalAppearance.current.reduced
    val waiting=state.phase==Phase.WAITING
    val entrance=remember { Animatable(if(calm) 1f else 0f) }
    LaunchedEffect(calm) {
        if(calm) entrance.snapTo(1f) else entrance.animateTo(1f,tween(500,easing=LinearOutSlowInEasing))
    }
    if(state.phase==Phase.LOADING) {
        CircularProgressIndicator()
        return@Page
    }
    val shape=RoundedCornerShape(28.dp)
    Box(Modifier.fillMaxWidth().padding(horizontal=Gap,vertical=Regular)) {
        for(index in 2 downTo 0) {
            val hue=if(index==0 && waiting) MatteBlue else TagColors[index]
            Column(Modifier.fillMaxWidth().graphicsLayer {
                val t=entrance.value
                rotationZ=when(index) { 2 -> -6f; 1 -> 5f; else -> 0f }*t
                translationY=(1-t)*36.dp.toPx()-index*6.dp.toPx()*t
                alpha=t
            }.background(hue,shape).padding(Edge),
                verticalArrangement=Arrangement.spacedBy(Gap)) {
                if(index==0) {
                    Tag("ANDROID  /  GITHUB",hue)
                    Text(stringResource(R.string.app_name),color=Ink,style=MaterialTheme.typography.displayLarge)
                    Perforation()
                    if(waiting) {
                        Code("YOUR DEVICE CODE",color=Ink)
                        Text(state.code,color=Ink,style=MaterialTheme.typography.headlineLarge,letterSpacing=1.sp)
                    } else RepoBars("RepoStore",Modifier.fillMaxWidth())
                } else Spacer(Modifier.height(96.dp))
            }
        }
    }
    state.problem?.let {
        val message=if(waiting && it==Problem.NETWORK) R.string.reconnecting else it.message()
        Text(stringResource(message),color=MaterialTheme.colorScheme.error)
    }
    if(waiting) {
        androidx.activity.compose.BackHandler { onEvent(Event.CANCEL) }
        Text(stringResource(R.string.instructions),textAlign=TextAlign.Center)
        var copied by remember(state.code) { mutableStateOf(false) }
        LaunchedEffect(copied) { if(copied) { kotlinx.coroutines.delay(2000); copied=false } }
        OutlinedButton({ onEvent(Event.COPY); copied=true },Modifier.fillMaxWidth().heightIn(min=Touch)) {
            Text(if(copied) "Code copied" else "Copy code")
        }
        PressableButton({ onEvent(Event.OPEN) },Modifier.fillMaxWidth().heightIn(min=ActionHeight)) {
            Text(stringResource(R.string.open))
        }
        LinearProgressIndicator()
        TextButton({ onEvent(Event.CANCEL) }) { Text(stringResource(R.string.cancel)) }
    } else {
        Text("Apps straight from GitHub",style=MaterialTheme.typography.headlineLarge,textAlign=TextAlign.Center)
        Text("Discover open-source apps and keep track of new releases.",textAlign=TextAlign.Center,
            color=MaterialTheme.colorScheme.onSurfaceVariant)
        if(!state.configured) Text(stringResource(R.string.missing),color=MaterialTheme.colorScheme.error)
        PressableButton({ onEvent(Event.SIGN_IN) },Modifier.fillMaxWidth().heightIn(min=ActionHeight),enabled=state.configured) {
            Text(stringResource(if(state.problem==Problem.EXPIRED) R.string.restart else R.string.login))
        }
        if(state.problem==Problem.NETWORK || state.problem==Problem.STORAGE)
            OutlinedButton({ onEvent(Event.RETRY) }) { Text(stringResource(R.string.retry)) }
        OutlinedButton({ onEvent(Event.GUEST) },Modifier.fillMaxWidth().heightIn(min=Touch)) {
            Text(stringResource(R.string.guest))
        }
        Text(stringResource(R.string.warning),style=MaterialTheme.typography.bodySmall,
            textAlign=TextAlign.Center,color=MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
