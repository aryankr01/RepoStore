package com.repostore.app.ui.navigation

import androidx.compose.animation.core.LinearEasing
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import com.repostore.app.ui.theme.*
import dev.chrisbanes.haze.*

@OptIn(ExperimentalHazeApi::class)
@Composable
internal fun blurredDock(): DockBackdrop {
    val state = remember { HazeState() }
    val paper = MaterialTheme.colorScheme.background
    return remember(state, paper) {
        fun edge(header: Boolean): Modifier {
            val gradient = HazeProgressive.verticalGradient(
                easing = LinearEasing,
                startIntensity = edgeIntensity(0f, header),
                endIntensity = edgeIntensity(1f, header),
                preferPerformance = true
            )
            // Haze alone controls blur intensity. A second alpha mask would curve the ramp.
            val overlay = if (header) {
                val tint = edgeBrush(paper.copy(alpha = .68f), header = true)
                Modifier.drawWithContent {
                    drawContent()
                    drawRect(tint)
                }
            } else Modifier
            return overlay.hazeEffect(state = state) {
                blurEnabled = true
                backgroundColor = paper
                blurRadius = DockBlurRadius
                progressive = gradient
                inputScale = HazeInputScale.Fixed(1f / 3f)
                tints = emptyList()
                noiseFactor = 0f
                fallbackTint = HazeTint(paper.copy(alpha=.25f))
            }
        }
        DockBackdrop(
            source = Modifier.hazeSource(state),
            bottom = edge(header=false),
            header = edge(header=true)
        )
    }
}
