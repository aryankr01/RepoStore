package com.repostore.app.ui.screens

import kotlin.math.*

// Distances are dp, times are seconds, rotation is in degrees.
internal object Paper {
    const val columns = 24
    const val rows = 6
    const val bridgeStrength = 4f
    const val threshold = columns * bridgeStrength
    const val resistance = .46f
    const val liftRatio = .78f
    const val exponent = 1.6f
    const val pullIn = .16f
    const val tooth = 2.2f
    const val gravity = 3800f
    const val drag = 1.25f
    const val angularDrag = 1.9f
    const val spin = 58f
    const val flattenRate = 7f
    const val maxSpeed = 2600f
    const val maxFlight = 1.2f
    const val damping = .55f
    const val stiffness = 240f
    const val resetDelay = 90L
    const val tickInterval = 30L
}

internal const val Dashes = Paper.columns
internal fun Float.positive() = isFinite() && this > 0f
internal fun downwardPull(dx: Float, dy: Float) = dx.isFinite() && dy.isFinite() && dy > abs(dx)
internal fun brokenDashes(pull: Float) = if (pull.positive()) (pull.coerceAtMost(1f) * Dashes).toInt() else 0

internal fun dashPitch(width: Float, height: Float, notch: Float): Float {
    if (!width.positive() || !height.positive() || !notch.positive() || height <= notch || width <= 2*notch) return 0f
    return width / Dashes
}

internal class TicketPull(private val threshold: Float, private val calm: Boolean) {
    var progress = 0f
        private set
    var snapped = 0
        private set
    var committed = false
        private set

    // Between snaps the next bridge resists, then releases its stored travel.
    val lift: Float get() {
        val force = progress * Dashes
        val travel = if (force < snapped) force else snapped + (force-snapped)*(1f-Paper.resistance)
        return travel * Paper.bridgeStrength * Paper.liftRatio
    }

    fun advance(distance: Float): Boolean {
        if (committed) return false
        progress = if (threshold.positive() && distance.positive())
            (distance / threshold).coerceAtMost(1f) else 0f
        snapped = max(snapped, brokenDashes(progress))
        committed = snapped == Dashes || (calm && progress > 0f)
        return committed
    }
}

internal enum class TearPulse { Bridge, Final }

// A single MotionEvent can cross many perforations. Track the highest one
// separately from playback so a fast flick never drops or repeats a tick.
internal class TearFeedback {
    private var reached = 0
    private var played = 0

    fun advance(snapped: Int) {
        reached = max(reached, snapped.coerceIn(0, Dashes))
    }

    fun next(): TearPulse? {
        if (played >= reached) return null
        played++
        return if (played == Dashes) TearPulse.Final else TearPulse.Bridge
    }
}

// The crack tip always coincides with a column. Each cell on its fixed
// side therefore has four stationary vertices, even on narrow screens.
internal class PaperMesh {
    val vertices = FloatArray(2 * (Paper.columns + 1) * (Paper.rows + 1))
    fun update(width: Float, height: Float, snapped: Int, fromLeft: Boolean, lift: Float) {
        val count = snapped.coerceIn(0, Dashes)
        val pitch = width / Paper.columns
        val inward = min(abs(lift)*Paper.pullIn, count*pitch*.24f) * if (fromLeft) 1f else -1f
        for (i in 0..Paper.columns) {
            val distance = if (fromLeft) i else Paper.columns-i
            val t = if (distance >= count) 0f else (count-distance).toFloat()/count
            val curve = t.pow(Paper.exponent)
            val x = i*pitch + inward*curve
            val dy = lift*curve
            for (j in 0..Paper.rows) {
                val k = 2 * (j*(Paper.columns+1)+i)
                vertices[k] = x
                vertices[k+1] = j*height/Paper.rows + dy
            }
        }
    }
}

internal class PaperFlight(vx: Float, vy: Float, fromLeft: Boolean) {
    private var speedX = vx.coerceIn(-Paper.maxSpeed, Paper.maxSpeed)
    private var speedY = vy.coerceIn(0f, Paper.maxSpeed)
    private var spin = (if (fromLeft) -1f else 1f) * (Paper.spin + speedY*.05f) + speedX*.025f
    var seconds = 0f
        private set
    var x = 0f
        private set
    var y = 0f
        private set
    var angle = 0f
        private set
    val bend get() = exp(-Paper.flattenRate * seconds)

    fun step(dt: Float) {
        if (!dt.positive()) return
        val decay = exp(-Paper.drag * dt)
        val terminal = Paper.gravity / Paper.drag
        val travel = (1f-decay) / Paper.drag
        x += speedX * travel
        y += terminal*dt + (speedY-terminal)*travel
        speedX *= decay
        speedY = terminal + (speedY-terminal)*decay
        val spinDecay = exp(-Paper.angularDrag*dt)
        angle += spin*(1f-spinDecay)/Paper.angularDrag
        spin *= spinDecay
        seconds += dt
    }
}
