package com.repostore.app.ui.screens

import android.view.HapticFeedbackConstants
import androidx.compose.animation.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import com.repostore.app.ui.theme.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun RefreshBadge(pull:PullToRefreshState,busy:Boolean) {
    val view=LocalView.current
    val calm=LocalAppearance.current.reduced
    val ready by remember(pull) { derivedStateOf { pull.distanceFraction>=1f } }
    val visible by remember(pull) { derivedStateOf { pull.distanceFraction>.08f } }
    var ticked by remember { mutableStateOf(false) }
    LaunchedEffect(ready,visible,busy) {
        if(!visible && !busy) ticked=false
        if(ready && !busy && !ticked && !pull.isAnimating) {
            ticked=true
            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        }
    }
    AnimatedVisibility(busy || visible,enter=if(calm) EnterTransition.None else fadeIn()+scaleIn(initialScale=.8f),
        exit=if(calm) ExitTransition.None else fadeOut()+scaleOut(targetScale=.85f)) {
        val colors=MaterialTheme.colorScheme
        val active=busy || ready
        val ink=if(active) colors.onPrimary else colors.onSurface
        Row(Modifier.padding(top=Small).background(if(active) colors.primary else colors.surfaceContainerHigh,CircleShape)
            .semantics { liveRegion=LiveRegionMode.Polite }
            .padding(horizontal=Regular,vertical=Gap),verticalAlignment=Alignment.CenterVertically,
            horizontalArrangement=Arrangement.spacedBy(Small)) {
            if(busy && !calm) CircularProgressIndicator(Modifier.size(18.dp),color=ink,strokeWidth=2.dp)
            else Icon(Icons.Outlined.Refresh,null,Modifier.size(20.dp).graphicsLayer {
                rotationZ=if(calm) 0f else 270f*pull.distanceFraction.coerceIn(0f,1f)
            },tint=ink)
            Text(when { busy -> "Refreshing…"; ready -> "Release to refresh"; else -> "Pull to refresh" },
                style=MaterialTheme.typography.labelLarge,color=ink)
        }
    }
}
