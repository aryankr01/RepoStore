package com.repostore.app.ui.navigation

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import com.repostore.app.ui.theme.Touch
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.lerp
import com.repostore.app.ui.theme.*
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.graphics.drawscope.rotate

internal fun accountBounds(center: Offset, radius: Float, screen: Size, progress: Float) =
    lerp(Rect(center, radius), Rect(Offset.Zero, screen), progress.coerceIn(0f, 1f))

@Composable
internal fun AccountSplash(center:Offset, open:()->Unit, dismiss:()->Unit) {
    val view=LocalView.current
    val progress = remember { Animatable(0f) }
    val opacity = remember { Animatable(1f) }
    var opened by remember { mutableStateOf(false) }
    BackHandler(!opened) { dismiss() }
    LaunchedEffect(Unit) {
        view.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY)
        progress.animateTo(1f,tween(340,easing=FastOutSlowInEasing))
        opened = true
        open()
        // Hold full coverage until the destination has had a frame to compose.
        withFrameNanos { }
        opacity.animateTo(0f,tween(210,easing=LinearOutSlowInEasing))
        dismiss()
    }
    Canvas(Modifier.fillMaxSize().pointerInput(Unit) {
        // Keep a second tap from activating a control on the incoming screen.
        awaitPointerEventScope {
            while (true) awaitPointerEvent().changes.forEach { it.consume() }
        }
    }) {
        val t = progress.value
        val bounds = accountBounds(center, Touch.toPx()/2, size, t)
        val corner = bounds.minDimension * .5f * (1f-t)
        drawRoundRect(Ink,bounds.topLeft,bounds.size,CornerRadius(corner),alpha=opacity.value)
        val radius=Touch.toPx()*.42f
        val spread=t*radius*2.5f
        val alpha=opacity.value
        rotate(-90f*(1-t),bounds.center) {
            drawRoundRect(MatteBlue,bounds.center-Offset(spread+radius,radius),
                Size(radius*2,radius*2),CornerRadius(radius*(1-t)),alpha=alpha)
            drawCircle(MattePink,radius,bounds.center+Offset(spread,0f),alpha=alpha)
            drawCircle(MatteGreen,radius,bounds.center,alpha=alpha)
        }
    }
}
