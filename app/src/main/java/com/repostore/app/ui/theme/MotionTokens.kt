package com.repostore.app.ui.theme

import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween

fun <T> movement() = spring<T>(dampingRatio = 0.85f, stiffness = 400f)
fun fade() = tween<Float>(durationMillis = 200)

fun dockSpring(distance: Float) = spring<Float>(
    dampingRatio = .53f + .08f * (distance - 1f).coerceIn(0f, 2f),
    stiffness = 610f,
    visibilityThreshold = .002f
)
