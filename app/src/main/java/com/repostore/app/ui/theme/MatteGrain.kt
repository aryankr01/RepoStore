package com.repostore.app.ui.theme

import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.*
import kotlin.random.Random

private const val tileSize = 192

internal fun mattePixels(): IntArray {
    val random = Random(42)
    val base = MatteBlack.toArgb()
    return IntArray(tileSize * tileSize) {
        // Center the grain on the background and change all channels equally.
        val delta = random.nextInt(3) - random.nextInt(3)
        base + delta * 0x010101
    }
}

// Tile one static image behind the feed, outside the scrolling and blur layers.
@Composable
internal fun rememberMatteGrain(): Brush = remember {
    val bitmap = Bitmap.createBitmap(mattePixels(), tileSize, tileSize, Bitmap.Config.ARGB_8888)
    ShaderBrush(ImageShader(bitmap.asImageBitmap(), TileMode.Repeated, TileMode.Repeated))
}
