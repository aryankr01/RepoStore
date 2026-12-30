package com.repostore.app.ui.screens

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.*
import com.repostore.app.ui.theme.*
import kotlinx.coroutines.delay

@Composable
fun InstallStamp() {
    val calm = LocalAppearance.current.reduced
    var seen by rememberSaveable { mutableStateOf(false) }
    val opacity = remember { Animatable(if (calm || seen) 1f else 0f) }
    LaunchedEffect(calm) {
        seen = true
        if (calm) opacity.snapTo(1f) else opacity.animateTo(1f, fade())
    }
    Row(Modifier.fillMaxWidth().graphicsLayer { alpha = opacity.value },
        verticalAlignment=Alignment.CenterVertically, horizontalArrangement=Arrangement.spacedBy(Gap)) {
        RepoCat(modifier=Modifier.size(Touch))
        Text("INSTALLED", Modifier.background(MaterialTheme.colorScheme.secondaryContainer,ChipShape)
            .padding(horizontal=Regular,vertical=Small), style=MaterialTheme.typography.titleMedium,color=Ink,letterSpacing=Tracking)
    }
}

@Preview(name="Night",uiMode=android.content.res.Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun FeedbackPreview() {
    val context=androidx.compose.ui.platform.LocalContext.current
    CompositionLocalProvider(LocalAppearance provides remember { Appearance(context) }) {
        MaterialTheme(colorScheme=Night) {
            Surface { Column { RepoCat(true); InstallStamp(); DownloadPill("sample/test",50,100) } }
        }
    }
}
