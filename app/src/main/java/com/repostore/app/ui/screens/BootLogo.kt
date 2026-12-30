package com.repostore.app.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val pixels = listOf(
    "000011110000",
    "001110011100",
    "011000000110",
    "110100001011",
    "110011110011",
    "110001100011",
    "110001100011",
    "110001100011",
    "011001100110",
    "001111111100",
    "000011110000",
)

@Composable
fun BootLogo(modifier: Modifier = Modifier, onFinished: () -> Unit = {}) {
    val time = remember { Animatable(0f) }
    val finished by rememberUpdatedState(onFinished)
    val easing = remember { CubicBezierEasing(0.2f, 0.7f, 0.3f, 1f) }
    LaunchedEffect(Unit) {
        time.animateTo(876f, tween(876, easing = LinearEasing))
        finished()
    }
    Canvas(modifier.size(width = 96.dp, height = 88.dp)) {
        val cell = size.width / 12f
        pixels.forEachIndexed { y, row ->
            row.forEachIndexed { x, bit ->
                if (bit == '1') {
                    val delay = ((x * 11 + y * 7) % 13) * 43
                    val p = easing.transform(((time.value - delay) / 360f).coerceIn(0f, 1f))
                    val side = cell * (0.3f + 0.7f * p)
                    val inset = (cell - side) / 2f
                    drawRect(
                        color = if (y < 4) Color(0xFFC8F169) else Color(0xFF3DDCCB),
                        topLeft = Offset(x * cell + inset, y * cell + inset + 7f * cell * (1f - p)),
                        size = Size(side, side),
                        alpha = p.coerceIn(0f, 1f),
                    )
                }
            }
        }
    }
}
