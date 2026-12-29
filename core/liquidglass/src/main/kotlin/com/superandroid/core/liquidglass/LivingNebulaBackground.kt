package com.superandroid.core.liquidglass

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlin.math.cos
import kotlin.math.sin

private val CrossfadeEaseOut = CubicBezierEasing(0.22f, 1.0f, 0.36f, 1.0f)

/**
 * Full-bleed living per-mode nebula background with 420ms ease-out crossfade across mode accents.
 * Uses procedural AGSL on API 33+ and falls back to low-cost layered Canvas radial gradients on
 * API 26-32. Automatically pauses animation loops when stopped, Reduce Motion, or High-Contrast.
 */
@Composable
fun LivingNebulaBackground(
    baseColor: Color,
    accentStart: Color,
    accentEnd: Color,
    isDarkTheme: Boolean,
    environment: LiquidGlassEnvironment,
    tilt: TiltVector,
    modifier: Modifier = Modifier,
    animate: Boolean = true,
) {
    val animBase by animateColorAsState(baseColor, tween(420, easing = CrossfadeEaseOut), label = "nebulaBase")
    val animAccentA by animateColorAsState(accentStart, tween(420, easing = CrossfadeEaseOut), label = "nebulaA")
    val animAccentB by animateColorAsState(accentEnd, tween(420, easing = CrossfadeEaseOut), label = "nebulaB")

    if (environment.highContrast) {
        Box(modifier = modifier.fillMaxSize().background(baseColor))
        return
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    var elapsedSeconds by remember { mutableFloatStateOf(0f) }
    val shouldAnimate = animate && environment.allowsMotion

    LaunchedEffect(lifecycleOwner, shouldAnimate) {
        if (!shouldAnimate) return@LaunchedEffect
        val startNanos = System.nanoTime()
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                withFrameNanos { frameNanos ->
                    elapsedSeconds = ((frameNanos - startNanos) / 1_000_000_000.0).toFloat()
                }
            }
        }
    }

    val intensity = if (isDarkTheme) 0.72f else 0.30f

    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU &&
        environment.resolvedTier == ResolvedGlassTier.TIER_A_FULL_LIQUID
    ) {
        AgslNebulaCanvas(
            baseColor = animBase,
            accentA = animAccentA,
            accentB = animAccentB,
            elapsedSeconds = elapsedSeconds,
            tilt = tilt,
            intensity = intensity,
            modifier = modifier,
        )
    } else {
        FallbackNebulaCanvas(
            baseColor = animBase,
            accentA = animAccentA,
            accentB = animAccentB,
            elapsedSeconds = elapsedSeconds,
            tilt = tilt,
            intensity = intensity,
            modifier = modifier,
        )
    }
}

@Composable
private fun AgslNebulaCanvas(
    baseColor: Color,
    accentA: Color,
    accentB: Color,
    elapsedSeconds: Float,
    tilt: TiltVector,
    intensity: Float,
    modifier: Modifier,
) {
    if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.TIRAMISU) return
    val shader = remember { AgslShaders.createNebulaShader() }
    val brush = remember(shader) { AgslShaders.shaderBrush(shader) }

    Canvas(modifier = modifier.fillMaxSize()) {
        shader.setFloatUniform("uResolution", size.width.coerceAtLeast(1f), size.height.coerceAtLeast(1f))
        shader.setFloatUniform("uTime", elapsedSeconds)
        AgslShaders.updateColorUniform(shader, "uBaseColor", baseColor)
        AgslShaders.updateColorUniform(shader, "uAccentA", accentA)
        AgslShaders.updateColorUniform(shader, "uAccentB", accentB)
        shader.setFloatUniform("uTilt", tilt.x, tilt.y)
        shader.setFloatUniform("uIntensity", intensity)
        drawRect(brush = brush)
    }
}

@Composable
private fun FallbackNebulaCanvas(
    baseColor: Color,
    accentA: Color,
    accentB: Color,
    elapsedSeconds: Float,
    tilt: TiltVector,
    intensity: Float,
    modifier: Modifier,
) {
    Canvas(modifier = modifier.fillMaxSize()) {
        drawRect(color = baseColor)
        val t = elapsedSeconds * 0.14f
        val cxA = size.width * (0.28f + sin(t) * 0.08f + tilt.x * 0.04f)
        val cyA = size.height * (0.22f + cos(t * 0.8f) * 0.06f + tilt.y * 0.04f)
        val radiusA = size.maxDimension * 0.65f
        drawCircle(
            brush =
                Brush.radialGradient(
                    colors = listOf(accentA.copy(alpha = 0.42f * intensity), Color.Transparent),
                    center = Offset(cxA, cyA),
                    radius = radiusA,
                ),
            radius = radiusA,
            center = Offset(cxA, cyA),
        )
        val cxB = size.width * (0.76f + cos(t * 0.7f) * 0.08f - tilt.x * 0.04f)
        val cyB = size.height * (0.68f + sin(t * 0.9f) * 0.06f - tilt.y * 0.04f)
        val radiusB = size.maxDimension * 0.68f
        drawCircle(
            brush =
                Brush.radialGradient(
                    colors = listOf(accentB.copy(alpha = 0.34f * intensity), Color.Transparent),
                    center = Offset(cxB, cyB),
                    radius = radiusB,
                ),
            radius = radiusB,
            center = Offset(cxB, cyB),
        )
    }
}
