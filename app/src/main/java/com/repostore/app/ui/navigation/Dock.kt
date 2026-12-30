package com.repostore.app.ui.navigation

import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.View
import android.os.VibrationEffect
import android.os.Vibrator
import android.provider.Settings
import android.media.AudioAttributes
import androidx.compose.animation.core.Animatable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.*
import com.repostore.app.ui.theme.*
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch
import kotlinx.coroutines.Job
import kotlin.math.*

private val lastSlot = Tab.entries.lastIndex.toFloat()

internal fun dockPosition(start: Float, dx: Float, step: Float, rtl: Boolean): Float {
    val travel = if (rtl) -dx else dx
    return (start + travel / step.coerceAtLeast(1f)).coerceIn(0f, lastSlot)
}

internal fun nearestTab(position: Float) = position.roundToInt().coerceIn(Tab.entries.indices)

internal fun dockVelocity(pxPerSecond: Float, step: Float, rtl: Boolean): Float {
    if (step <= 0f || !pxPerSecond.isFinite()) return 0f
    // Position and velocity use tab widths. Limit fast flings to the selected slot.
    return ((if (rtl) -pxPerSecond else pxPerSecond) / step).coerceIn(-8f, 8f)
}

internal fun tabBlend(position: Float, slot: Int) = (1f - abs(position.coerceIn(0f, lastSlot) - slot)).coerceIn(0f, 1f)

internal fun startsSlide(dx: Float, dy: Float, slop: Float) =
    abs(dx) > slop && abs(dx) > abs(dy)

// Keep the grab offset on the selected tab. Elsewhere the indicator centers
// under the finger as soon as the horizontal gesture wins.
internal fun slideStart(chosen: Int, downX: Float, stride: Float, rtl: Boolean): Float {
    val logicalX = if (rtl) stride * Tab.entries.size - downX else downX
    val slot = logicalX / stride - .5f
    return if (abs(slot - chosen) < .5f) chosen.toFloat() else slot
}

// Use a distinct confirmation click for both taps and completed slides.
@Suppress("DEPRECATION")
private fun View.tabClick() {
    if (!isHapticFeedbackEnabled || Settings.System.getInt(context.contentResolver,
            Settings.System.HAPTIC_FEEDBACK_ENABLED, 1) == 0) return
    val played = runCatching {
        val motor = context.getSystemService(Vibrator::class.java) ?: return@runCatching false
        if (!motor.hasVibrator()) return@runCatching false
        val effect = if (Build.VERSION.SDK_INT >= 29)
            VibrationEffect.createPredefined(VibrationEffect.EFFECT_CLICK)
        else VibrationEffect.createOneShot(12L, VibrationEffect.DEFAULT_AMPLITUDE)
        motor.vibrate(effect, AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
        true
    }.getOrDefault(false)
    if (!played) performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
}

// The two shoulders touch the horizontal bar and the circular recess tangentially.
internal class DockCurve(val radius: Float, val shoulder: Float) {
    val halfWidth = sqrt(radius * (radius + 2f * shoulder))
    val angle = Math.toDegrees(atan2(shoulder, halfWidth).toDouble()).toFloat()

    fun trace(path: Path, x: Float) {
        path.reset()
        path.moveTo(x-halfWidth, 0f)
        path.arcTo(Rect(Offset(x-halfWidth, shoulder), shoulder), -90f, 90f-angle, false)
        path.arcTo(Rect(Offset(x, 0f), radius), 180f-angle, 2f*angle-180f, false)
        path.arcTo(Rect(Offset(x+halfWidth, shoulder), shoulder), 180f+angle, 90f-angle, false)
        path.close()
    }
}

// Apply resistance outside the end tabs without stopping the returning spring.
internal fun dockVisualPosition(raw: Float): Float {
    val edge = raw.coerceIn(0f, lastSlot)
    return edge + .095f * tanh((raw - edge) / .095f)
}

private class DockMotion(initial: Int) {
    val position = Animatable(initial.toFloat())
    var settling: Job? = null
    var releaseVelocity = 0f

    suspend fun settle(slot: Int, calm: Boolean, velocity: Float = 0f) {
        val target = slot.toFloat()
        if (calm) position.snapTo(target)
        else position.animateTo(target, dockSpring(abs(target - position.value)), initialVelocity=velocity)
    }
}

@Composable
internal fun FloatingDock(route: String?, calm: Boolean,
    backdrop: Modifier = Modifier.background(DockFallback), select: (Tab) -> Unit) {
    val shape = RoundedCornerShape(17.dp)
    val chosen = Tab.entries.indexOfFirst { it.name == route }.coerceAtLeast(0)
    val motion = remember { DockMotion(chosen) }
    val currentSelect by rememberUpdatedState(select)
    val scope = rememberCoroutineScope()
    val view = LocalView.current
    fun switchTab(index: Int) {
        if (index == chosen) return
        view.tabClick()
        currentSelect(Tab.entries[index])
    }
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    LaunchedEffect(chosen, calm) {
        motion.settling?.cancel()
        val velocity = motion.releaseVelocity
        motion.releaseVelocity = 0f
        motion.settle(chosen, calm, velocity)
    }

    val slide = Modifier.pointerInput(chosen, calm, rtl) {
        val inset = DockInset.roundToPx().toFloat()
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed=false, pass=PointerEventPass.Initial)
            val stride = (size.width - 2f * inset) / Tab.entries.size
            if (stride <= 0f) return@awaitEachGesture
            val start = slideStart(chosen, down.position.x - inset, stride, rtl)
            val tracker = VelocityTracker()
            tracker.addPosition(down.uptimeMillis, down.position)
            val slop = viewConfiguration.touchSlop
            var dragging = false
            var hovered = chosen
            var released = false
            try {
                while (true) {
                    val change = awaitPointerEvent(PointerEventPass.Initial).changes.singleOrNull() ?: break
                    if (change.id != down.id || change.isConsumed) break
                    val delta = change.position - down.position
                    tracker.addPosition(change.uptimeMillis, change.position)
                    if (!dragging) {
                        if (!startsSlide(delta.x, delta.y, slop)) {
                            if (!change.pressed || abs(delta.y) > slop) break
                            continue
                        }
                        motion.settling?.cancel()
                        dragging = true
                    }
                    // Consume only after slop. This cancels the underlying selectable
                    // click and leaves normal taps and accessibility actions intact.
                    change.consume()
                    val next = dockPosition(start, delta.x, stride, rtl)
                    scope.launch(start=CoroutineStart.UNDISPATCHED) { motion.position.snapTo(next) }
                    val slot = nearestTab(next)
                    if (slot != hovered) {
                        hovered = slot
                        view.performHapticFeedback(if (Build.VERSION.SDK_INT >= 34)
                            HapticFeedbackConstants.SEGMENT_FREQUENT_TICK else HapticFeedbackConstants.CLOCK_TICK)
                    }
                    if (!change.pressed) {
                        released = true
                        val velocity = dockVelocity(tracker.calculateVelocity().x, stride, rtl)
                        if (slot != chosen) {
                            // Begin navigation on release. The new route drives the same spring as a tap.
                            motion.releaseVelocity = velocity
                            switchTab(slot)
                        } else {
                            motion.settling = scope.launch {
                                motion.settle(slot, calm, velocity)
                                view.performHapticFeedback(if (Build.VERSION.SDK_INT >= 27)
                                    HapticFeedbackConstants.VIRTUAL_KEY_RELEASE else HapticFeedbackConstants.VIRTUAL_KEY)
                            }
                        }
                        break
                    }
                }
            } finally {
                if (dragging && !released) {
                    motion.settling = scope.launch { motion.settle(chosen, calm) }
                }
            }
        }
    }

    Box(Modifier.fillMaxWidth().padding(horizontal=Regular,vertical=Small)
        .height(DockHeight).then(slide)) {
        // Cut a moving recess out of the backdrop only. Hit targets stay rectangular.
        Box(Modifier.fillMaxSize().padding(top=22.dp).clip(shape).drawWithCache {
            val path = Path()
            val inset = DockInset.toPx()
            val step = (size.width-2*inset)/Tab.entries.size
            val curve = DockCurve(28.dp.toPx(), min(18.dp.toPx(), step.coerceAtLeast(1f)*.22f))
            onDrawWithContent {
                val logical = inset + (dockVisualPosition(motion.position.value)+.5f)*step
                val x = if(rtl) size.width-logical else logical
                curve.trace(path, x)
                clipPath(path,ClipOp.Difference) { this@onDrawWithContent.drawContent() }
            }
        }.then(backdrop))
        Row(Modifier.fillMaxSize().padding(horizontal=DockInset).selectableGroup()) {
            Tab.entries.forEachIndexed { index, tab ->
                val interactions = remember(tab) { MutableInteractionSource() }
                Box(Modifier.weight(1f).fillMaxHeight()
                    .selectable(index == chosen, interactionSource=interactions,
                        indication=null, role=Role.Tab) {
                        motion.settling?.cancel()
                        if (chosen == index) {
                            motion.settling = scope.launch { motion.settle(chosen, calm) }
                        } else {
                            switchTab(index)
                        }
                    }, contentAlignment=Alignment.BottomCenter) {
                    Column(Modifier.padding(bottom=6.dp),horizontalAlignment=Alignment.CenterHorizontally) {
                        TabIcon(tab,DockForeground,Modifier.graphicsLayer {
                            alpha = (1f-tabBlend(motion.position.value,index)*1.6f).coerceIn(0f,1f)
                        })
                        Text(tab.title,style=MaterialTheme.typography.labelMedium,color=DockForeground,
                            maxLines=1,overflow=androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                    }
                }
            }
        }
        Box(Modifier.fillMaxSize().padding(horizontal=DockInset).clearAndSetSemantics {}) {
            Box(Modifier.fillMaxWidth(1f/Tab.entries.size).graphicsLayer {
                translationX = dockVisualPosition(motion.position.value) * size.width * (if(rtl) -1f else 1f)
            },contentAlignment=Alignment.Center) {
                Box(Modifier.size(44.dp).shadow(3.dp,CircleShape).background(DockSelection,CircleShape),
                    contentAlignment=Alignment.Center) {
                    Tab.entries.forEachIndexed { i,tab ->
                        TabIcon(tab,Ink,Modifier.graphicsLayer { alpha=tabBlend(motion.position.value,i) })
                    }
                }
            }
        }
    }
}

@Composable
private fun TabIcon(tab: Tab, color: Color, modifier: Modifier) {
        Canvas(modifier.size(DockIcon)) {
            val u = size.width / 24f
            val stroke = androidx.compose.ui.graphics.drawscope.Stroke(2*u)
            fun point(x:Int,y:Int) = androidx.compose.ui.geometry.Offset(x*u,y*u)
            fun box(x:Int,y:Int,w:Int,h:Int) = drawRoundRect(color,point(x,y),
                androidx.compose.ui.geometry.Size(w*u,h*u), androidx.compose.ui.geometry.CornerRadius(2*u),stroke)
            fun line(x:Int,y:Int,a:Int,b:Int) = drawLine(color,point(x,y),point(a,b),2*u,StrokeCap.Round)
            when (tab) {
                Tab.Games -> {
                    box(2,5,20,14)
                    line(5,12,10,12)
                    line(8,10,8,14)
                    drawCircle(color,1.4f*u,point(15,14))
                    drawCircle(color,1.4f*u,point(18,10))
                }
                Tab.Apps -> {
                    box(2,3,8,8)
                    box(14,3,8,8)
                    box(2,15,8,6)
                    line(15,18,21,18)
                    line(18,15,18,21)
                }
                Tab.Web -> {
                    box(2,4,20,16)
                    line(3,9,21,9)
                    line(7,14,9,16)
                    line(9,16,12,12)
                }
                Tab.Reads -> {
                    box(3,3,18,18)
                    line(8,4,8,20)
                    line(12,9,17,9)
                    line(12,13,15,13)
                }
            }
        }
 }
