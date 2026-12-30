package com.repostore.app.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.repostore.app.R
import com.repostore.app.ui.theme.LocalAppearance

// One claim per process. Recreating the Activity must not replay the animation.
internal class ColdStartGate {
    private var first = true
    fun claim(restoring: Boolean): Boolean {
        val show = first && !restoring
        first = false
        return show
    }
}

@Composable
internal fun BootOverlay(dismiss: () -> Unit) {
    val opacity = remember { Animatable(1f) }
    var finished by remember { mutableStateOf(false) }
    val reduced = LocalAppearance.current.reduced
    LaunchedEffect(finished, reduced) {
        if (finished || reduced) {
            if (!reduced) opacity.animateTo(0f, tween(220))
            dismiss()
        }
    }
    Box(Modifier.fillMaxSize().graphicsLayer { alpha = opacity.value }
        .background(Color(0xFF181818))
        .clickable(interactionSource=remember { MutableInteractionSource() }, indication=null,
            role=Role.Button, onClickLabel="Skip animation", onClick=dismiss),
        contentAlignment=Alignment.Center) {
        BootLogo { finished = true }
        Text(stringResource(R.string.app_name), Modifier.offset(y=78.dp),
            color=Color(0xFFEEF2F6), style=MaterialTheme.typography.headlineLarge)
    }
}
