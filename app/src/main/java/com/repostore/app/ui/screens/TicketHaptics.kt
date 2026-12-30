package com.repostore.app.ui.screens

import android.media.AudioAttributes
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.provider.Settings
import android.view.HapticFeedbackConstants
import android.view.View
import kotlinx.coroutines.*
import kotlin.math.abs

internal fun tearAmplitude(final: Boolean, strength: Float) =
    if (final) .34f else .18f + .10f * strength.coerceIn(0f,1f)

internal class TicketHaptics(private val view: View, private val scope: CoroutineScope) {
    private val pulses = TearFeedback()
    private var playback: Job? = null
    private var strength = 0f

    @Suppress("DEPRECATION")
    private val vibrator by lazy { view.context.getSystemService(Vibrator::class.java) }
    @Suppress("DEPRECATION")
    private val enabled by lazy {
        view.isHapticFeedbackEnabled && Settings.System.getInt(view.context.contentResolver,
            Settings.System.HAPTIC_FEEDBACK_ENABLED, 1) != 0
    }
    private val attributes by lazy {
        AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
    }

    fun advance(snapped: Int, speed: Float) {
        if (!enabled) return
        strength = (abs(speed)/1100f).coerceIn(0f,1f)
        pulses.advance(snapped)
        if (playback?.isActive == true) return
        playback = scope.launch(start=CoroutineStart.UNDISPATCHED) {
            while (isActive) {
                val pulse = pulses.next() ?: break
                play(pulse)
                if (pulse == TearPulse.Final) break
                delay(Paper.tickInterval)
            }
        }
    }

    suspend fun finish() { playback?.join() }

    @Suppress("DEPRECATION")
    private fun play(pulse: TearPulse) {
        val final = pulse == TearPulse.Final
        val amplitude = tearAmplitude(final, strength)
        val played = runCatching {
            val motor = vibrator ?: return@runCatching false
            if (!motor.hasVibrator()) return@runCatching false
            if (Build.VERSION.SDK_INT >= 31) {
                val primitive = if (final) VibrationEffect.Composition.PRIMITIVE_CLICK
                    else VibrationEffect.Composition.PRIMITIVE_TICK
                if (motor.areAllPrimitivesSupported(primitive)) {
                    motor.vibrate(VibrationEffect.startComposition()
                        .addPrimitive(primitive, amplitude).compose(), attributes)
                    return@runCatching true
                }
            }
            // Leave a gap between pulses even on motors without amplitude control.
            val level = if (motor.hasAmplitudeControl()) (255*amplitude).toInt()
                else VibrationEffect.DEFAULT_AMPLITUDE
            motor.vibrate(VibrationEffect.createOneShot(if (final) 10L else 4L,level),attributes)
            true
        }.getOrDefault(false)
        if (!played) view.performHapticFeedback(
            when {
                final -> HapticFeedbackConstants.CLOCK_TICK
                Build.VERSION.SDK_INT >= 34 -> HapticFeedbackConstants.SEGMENT_FREQUENT_TICK
                else -> HapticFeedbackConstants.KEYBOARD_TAP
            })
    }
}
