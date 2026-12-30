package com.repostore.app.ui.screens

import com.repostore.app.ui.theme.MatteBlue
import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ShaderBrush

private const val AURORA = """
uniform float2 size;
uniform float time;
uniform float3 accent;

float soft(float d, float k) { return exp(-d * d * k); }

half4 main(float2 fragCoord) {
    float2 uv = fragCoord / size;
    float2 p = uv;
    p.x += 0.08 * sin(uv.y * 5.0 + time * 0.55) + 0.04 * sin(uv.y * 11.0 - time * 0.8);
    p.y += 0.06 * sin(uv.x * 4.0 + time * 0.45);

    float3 night = float3(0.027, 0.055, 0.110);
    float3 navy  = float3(0.055, 0.135, 0.215);
    float3 teal  = accent * 0.42;
    float3 highlight = accent * 0.76;

    float3 col = mix(night, navy, uv.y);

    float line = 0.25 - 0.14 * p.x + 0.03 * sin(time * 0.3);
    col = mix(col, teal, soft(p.y - line, 55.0) * smoothstep(-0.2, 0.9, p.x) * 0.85);

    float2 c = float2(-0.05 + 0.05 * sin(time * 0.35), 0.34 + 0.08 * sin(time * 0.27));
    float d = length((p - c) * float2(1.6, 1.0));
    col = mix(col, teal, soft(d, 4.5));
    col = mix(col, highlight, soft(d, 13.0));

    float2 s = float2(0.1 + 0.08 * sin(time * 0.22), 0.82);
    col = mix(col, night, soft(length(p - s), 9.0));

    float grain = fract(sin(dot(mod(fragCoord, 251.0), float2(12.9898, 78.233))) * 43758.5453);
    col += (grain - 0.5) * 0.035;
    return half4(half3(col), 1.0);
}
"""

@Composable
fun AuroraBackground(
    modifier: Modifier = Modifier,
    calm: Boolean = false,
    content: @Composable () -> Unit,
) {
    val background = if (Build.VERSION.SDK_INT >= 33) {
        Modifier.aurora(calm)
    } else {
        Modifier.background(
            Brush.linearGradient(listOf(Color(MatteBlue.red * .42f, MatteBlue.green * .42f, MatteBlue.blue * .42f), Color(0xFF0E2236), Color(0xFF070E1C)))
        )
    }
    Box(modifier.then(background)) { content() }
}

@RequiresApi(33)
@Composable
private fun Modifier.aurora(calm: Boolean): Modifier {
    val shader = remember {
        RuntimeShader(AURORA).apply {
            setFloatUniform("accent", MatteBlue.red, MatteBlue.green, MatteBlue.blue)
        }
    }
    val brush = remember { ShaderBrush(shader) }
    var time by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(calm) {
        if (calm) return@LaunchedEffect
        var last = withFrameNanos { it }
        while (true) {
            withFrameNanos { now ->
                time += (now - last) / 1_000_000_000f
                last = now
            }
        }
    }
    return drawBehind {
        shader.setFloatUniform("size", size.width, size.height)
        shader.setFloatUniform("time", time)
        drawRect(brush)
    }
}
