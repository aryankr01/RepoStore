package com.repostore.app.ui.screens

import android.graphics.Bitmap
import android.graphics.Paint
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.graphics.layer.*
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.repostore.app.ui.theme.*
import kotlinx.coroutines.*
import kotlin.math.*

internal class Tear {
    var active by mutableStateOf<Stub?>(null)
    val page get() = active?.index ?: -1
}

internal class Stub(val index: Int, val origin: Offset, val fromLeft: Boolean) {
    var bitmap by mutableStateOf<Bitmap?>(null)
    var snapped by mutableIntStateOf(0)
    var lift by mutableFloatStateOf(0f)
    var translation by mutableStateOf(Offset.Zero)
    var rotation by mutableFloatStateOf(0f)

    suspend fun rebound() {
        animate(lift, 0f, animationSpec=spring(dampingRatio=Paper.damping, stiffness=Paper.stiffness)) { y, _ ->
            lift = y
        }
        delay(Paper.resetDelay)
    }

    suspend fun fall(vx: Float, vy: Float, distance: Float) {
        val flight = PaperFlight(vx, vy, fromLeft)
        val startLift = lift
        var last = withFrameNanos { it }
        while (flight.y < distance && flight.seconds < Paper.maxFlight) {
            val now = withFrameNanos { it }
            flight.step((now-last) * 1e-9f)
            last = now
            translation = Offset(flight.x, flight.y)
            rotation = flight.angle
            lift = startLift * flight.bend
        }
    }
}

@Composable
internal fun Modifier.tearGesture(tear: Tear, index: Int, layer: GraphicsLayer, open: () -> Unit): Modifier {
    val view = LocalView.current
    val prefs = LocalAppearance.current
    val scope = rememberCoroutineScope()
    val openCurrent by rememberUpdatedState(open)
    val anchor = remember(index) { mutableStateOf(Offset.Zero) }
    DisposableEffect(tear, index) {
        onDispose { if (tear.page == index) tear.active = null }
    }
    return onGloballyPositioned { anchor.value = it.positionInRoot() }.pointerInput(index, prefs.reduced) {
        val threshold = Paper.threshold.dp.toPx()
        awaitEachGesture {
            val down = awaitFirstDown(false, PointerEventPass.Initial)
            if (tear.active != null || size.width <= 0 || size.height <= 0 || !threshold.positive())
                return@awaitEachGesture
            val pull = TicketPull(threshold, prefs.reduced)
            val tracker = VelocityTracker()
            tracker.addPosition(down.uptimeMillis, down.position)
            val feedback = TicketHaptics(view,scope)
            var stub: Stub? = null
            var capture: Job? = null
            try {
                while (true) {
                    val change = awaitPointerEvent(PointerEventPass.Initial).changes.singleOrNull() ?: break
                    if (change.id != down.id || change.isConsumed) break
                    val delta = change.position - down.position
                    tracker.addPosition(change.uptimeMillis, change.position)
                    if (stub == null) {
                        if (delta.getDistance() < viewConfiguration.touchSlop) {
                            if (!change.pressed) break
                            continue
                        }
                        if (!downwardPull(delta.x, delta.y)) break
                        change.consume()
                        if (prefs.reduced) {
                            openCurrent()
                            break
                        }
                        val piece = Stub(index, anchor.value, down.position.x < size.width / 2f)
                        stub = piece
                        tear.active = piece
                        // The recorded layer contains both paper and the real child views.
                        // Snapshot it just once, before hiding the live stub.
                        capture = scope.launch {
                            try {
                                piece.bitmap = layer.toImageBitmap().asAndroidBitmap()
                            } catch (e: CancellationException) {
                                throw e
                            } catch (e: Exception) {
                                android.util.Log.w("Ticket", "Unable to capture ticket", e)
                            }
                        }
                    }
                    change.consume()
                    if (pull.committed) {
                        if (!change.pressed) break
                        continue
                    }
                    val commit = pull.advance(delta.y)
                    val crossed = pull.snapped > stub.snapped
                    stub.snapped = pull.snapped
                    stub.lift = pull.lift
                    if (crossed) {
                        val v = tracker.calculateVelocity()
                        val elapsed = (change.uptimeMillis-down.uptimeMillis).coerceAtLeast(1)
                        val vy = (if (v.y == 0f) delta.y*1000f/elapsed else v.y) / density
                        feedback.advance(pull.snapped,vy)
                        if (commit) {
                            val released = stub
                            val vx = v.x / density
                            // Allow for the trailing corner as the sheet rotates out.
                            val radius = hypot(size.width.toFloat(), size.height.toFloat()) / 2f
                            val distance = (view.height - released.origin.y + radius - size.height/2f) / density
                            scope.launch {
                                try {
                                    capture?.join()
                                    if (released.bitmap != null) released.fall(vx, vy, distance)
                                    feedback.finish()
                                    if (tear.active === released) {
                                        prefs.rememberTear()
                                        openCurrent()
                                    }
                                } finally {
                                    if (tear.active === released) tear.active = null
                                }
                            }
                        }
                    }
                    if (!change.pressed) break
                }
            } finally {
                val partial = stub
                if (partial != null && !pull.committed) {
                    scope.launch {
                        try {
                            capture?.join()
                            if (partial.bitmap != null && partial.snapped > 0) partial.rebound()
                            feedback.finish()
                        } finally {
                            if (tear.active === partial) tear.active = null
                        }
                    }
                }
            }
        }
    }
}

// Both edges use the same two irregular tooth vertices per broken bridge.
private fun toothDepth(column: Int, second: Boolean, amplitude: Float): Float =
    if ((column % 2 == 0) == second) amplitude else .35f * amplitude

private fun torn(i: Int, count: Int, left: Boolean) = if (left) i < count else i >= Dashes - count

internal fun Modifier.ticketPaper(top: Boolean, color: Color, index: Int,
    tear: Tear, layer: GraphicsLayer, pixel: Boolean = false): Modifier = drawWithCache {
    val w = size.width
    val h = size.height
    val n = minOf(Small.toPx(), w / Dashes * .75f)
    val pitch = dashPitch(w,h,n)
    if (!pitch.positive()) return@drawWithCache onDrawWithContent { drawContent() }
    val r = minOf(14.dp.toPx(), w/2f, h-n)
    val amplitude = minOf(Paper.tooth.dp.toPx(), pitch/4f)
    val stroke = Stroke(StrokeWidth.toPx(), join=StrokeJoin.Round)
    // An independent density avoids CanvasDrawScope's self-delegation during recording.
    val recordingDensity = Density(density, fontScale)
    val cache = this
    val y = if (top) h else 0f
    val sign = if (top) -1f else 1f
    val edge = Path().apply {
        moveTo(n,y)
        arcTo(Rect(Offset(0f,y),n),0f,sign*90f,false)
        val cy = if (top) r else h-r
        val outer = if (top) 0f else h
        lineTo(0f,cy)
        if (pixel) {
            for (i in 1..3) {
                lineTo(i*r/3,cy+sign*(i-1)*r/3)
                lineTo(i*r/3,cy+sign*i*r/3)
            }
            lineTo(w-r,outer)
            for (i in 3 downTo 1) {
                lineTo(w-i*r/3,cy+sign*(i-1)*r/3)
                lineTo(w-(i-1)*r/3,cy+sign*(i-1)*r/3)
            }
        } else {
            arcTo(Rect(Offset(r,cy),r),180f,-sign*90f,false)
            lineTo(w-r,outer)
            arcTo(Rect(Offset(w-r,cy),r),sign*90f,-sign*90f,false)
        }
        lineTo(w,y+sign*n)
        arcTo(Rect(Offset(w,y),n),sign*90f,sign*90f,false)
    }
    val sheet = Path()
    val seam = Path()
    var lastCount = -1
    var lastLeft = false
    fun updateSeam(count: Int, left: Boolean) {
        if (lastCount == count && lastLeft == left) return
        lastCount = count
        lastLeft = left
        sheet.reset()
        sheet.addPath(edge)
        seam.reset()
        if (top) for (i in Dashes-1 downTo 0) {
            val a = max(n,i*pitch)
            val b = min(w-n,(i+1)*pitch)
            if (torn(i,count,left)) {
                val first = Offset(a+(b-a)*.7f,y+toothDepth(i,true,amplitude))
                val second = Offset(a+(b-a)*.3f,y+toothDepth(i,false,amplitude))
                sheet.lineTo(first.x, first.y)
                sheet.lineTo(second.x, second.y)
                // Preserve the split line while the spring rests before rejoining.
                seam.moveTo(b,y)
                seam.lineTo(first.x,first.y)
                seam.lineTo(second.x,second.y)
                seam.lineTo(a,y)
            } else {
                seam.moveTo(a+(b-a)*.18f,y)
                seam.lineTo(a+(b-a)*.82f,y)
            }
            sheet.lineTo(a,y)
        }
        sheet.close()
    }
    onDrawWithContent {
        val piece = tear.active?.takeIf { it.index == index && it.bitmap != null }
        if (top) {
            updateSeam(piece?.snapped ?: 0, piece?.fromLeft == true)
            drawPath(sheet,color)
            drawPath(edge,if(pixel) GamePlum else Ink,style=stroke)
            drawPath(seam,if(pixel) MattePink else Ink,style=stroke)
            drawContent()
        } else if (piece == null) {
            updateSeam(0, false)
            with(cache) {
                layer.record(density=recordingDensity) {
                    drawPath(sheet,color)
                    drawPath(edge,if(pixel) GamePlum else Ink,style=stroke)
                    drawContent()
                }
            }
            drawLayer(layer)
        }
    }
}

// This modifier encloses the entire Apps list, outside the ticket stack and sticky header.
@Composable
internal fun Modifier.ticketOverlay(tear: Tear): Modifier {
    val origin = remember { mutableStateOf(Offset.Zero) }
    return onGloballyPositioned { origin.value = it.positionInRoot() }.drawWithCache {
        val mesh = PaperMesh()
        val clip = android.graphics.Path()
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        onDrawWithContent {
            drawContent()
            val stub = tear.active ?: return@onDrawWithContent
            val bitmap = stub.bitmap ?: return@onDrawWithContent
            val w = bitmap.width.toFloat()
            val h = bitmap.height.toFloat()
            val n = minOf(Small.toPx(), w / Dashes * .75f)
            val pitch = dashPitch(w,h,n)
            if (!pitch.positive()) return@onDrawWithContent
            val amplitude = minOf(Paper.tooth.dp.toPx(), pitch/4f)
            val lift = stub.lift*density
            mesh.update(w,h,stub.snapped,stub.fromLeft,lift)
            val v = mesh.vertices
            // Clip in deformed coordinates. Interpolate within the very same
            // cells as drawBitmapMesh, including the two end notches.
            clip.rewind()
            clip.moveTo(v[0],v[1])
            for (i in 0 until Dashes) {
                val k = i*2
                if (torn(i,stub.snapped,stub.fromLeft)) {
                    val a = if (i == 0) n/pitch else 0f
                    val b = if (i == Dashes-1) 1f-n/pitch else 1f
                    fun point(f: Float, depth: Float) {
                        clip.lineTo(v[k]+(v[k+2]-v[k])*f,v[k+1]+(v[k+3]-v[k+1])*f+depth)
                    }
                    point(a,0f)
                    point(a+(b-a)*.3f,toothDepth(i,false,amplitude))
                    point(a+(b-a)*.7f,toothDepth(i,true,amplitude))
                    point(b,0f)
                }
                clip.lineTo(v[k+2],v[k+3])
            }
            clip.lineTo(w+1f,h+abs(lift)+1f)
            clip.lineTo(-1f,h+abs(lift)+1f)
            clip.close()
            val offset = stub.origin - origin.value + stub.translation*density
            val canvas = drawContext.canvas.nativeCanvas
            val saved = canvas.save()
            try {
                canvas.translate(offset.x,offset.y)
                canvas.rotate(stub.rotation,w/2f,h/2f)
                canvas.clipPath(clip)
                canvas.drawBitmapMesh(bitmap, Paper.columns, Paper.rows, v,0,null,0,paint)
            } finally {
                canvas.restoreToCount(saved)
            }
        }
    }
}
