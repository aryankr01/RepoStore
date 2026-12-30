package com.repostore.app.ui.navigation

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView

internal data class DockBackdrop(
    val source: Modifier = Modifier,
    val bottom: Modifier = Modifier,
    val header: Modifier = Modifier
)

internal fun supportsDockBlur(api: Int, accelerated: Boolean) = api >= 31 && accelerated

internal fun edgeIntensity(position: Float, header: Boolean): Float =
    (if (header) 1f - position else position).coerceIn(0f, 1f)

internal fun edgeBrush(color: Color, header: Boolean) = Brush.verticalGradient(
    listOf(0f, 1f).map { color.copy(alpha = color.alpha * edgeIntensity(it, header)) }
)

@Composable
internal fun rememberDockBackdrop(): DockBackdrop {
    if (supportsDockBlur(Build.VERSION.SDK_INT, LocalView.current.isHardwareAccelerated)) {
        return blurredDock()
    }
    val paper = MaterialTheme.colorScheme.background
    return remember(paper) {
        DockBackdrop(
            bottom = Modifier.background(edgeBrush(paper.copy(alpha=.65f),header=false)),
            header = Modifier.background(edgeBrush(paper,header=true))
        )
    }
}
