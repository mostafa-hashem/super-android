package com.superandroid.core.liquidglass

import android.os.Build
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlin.math.PI
import kotlin.math.sin

/**
 * Signature 3D refractive Liquid Glass hero orb with swirling mode-colored plasma,
 * two angled orbital rings with traveling specular glints, gentle buoyant breathing (±6dp / 4.2s),
 * gyroscope tilt coupling, touch ripple/pull, and vortex-collapse transition into scanning.
 */
@Composable
fun LiquidGlassOrbSurface(
    accentA: Color,
    accentB: Color,
    modifier: Modifier = Modifier,
    collapseProgress: Float = 0f,
    onTouchImpulse: () -> Unit = {},
) {
    val env = LocalLiquidGlassEnvironment.current
    val tilt = LocalDeviceTilt.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var elapsed by remember { mutableFloatStateOf(0f) }
    var touchOffset by remember { mutableStateOf(Offset.Zero) }
    var touchStrength by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(lifecycleOwner, env.allowsMotion) {
        if (!env.allowsMotion) return@LaunchedEffect
        val start = System.nanoTime()
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                withFrameNanos { frameNanos ->
                    elapsed = ((frameNanos - start) / 1_000_000_000.0).toFloat()
                    if (touchStrength > 0.005f) {
                        touchStrength *= 0.92f
                    }
                }
            }
        }
    }

    val breathDp =
        if (env.allowsMotion) {
            sin(elapsed * (2f * PI.toFloat() / 4.2f)) * 6f
        } else {
            0f
        }

    val dragModifier =
        if (env.allowsMotion) {
            Modifier.pointerInput(Unit) {
                detectDragGestures(
                    onDragStart = {
                        touchStrength = 1f
                        onTouchImpulse()
                    },
                    onDragEnd = { touchOffset = Offset.Zero },
                    onDragCancel = { touchOffset = Offset.Zero },
                    onDrag = { change, _ ->
                        val halfW = (size.width / 2f).coerceAtLeast(1f)
                        val halfH = (size.height / 2f).coerceAtLeast(1f)
                        touchOffset =
                            Offset(
                                x = ((change.position.x - halfW) / halfW).coerceIn(-1f, 1f),
                                y = ((change.position.y - halfH) / halfH).coerceIn(-1f, 1f),
                            )
                        touchStrength = 1f
                    },
                )
            }
        } else {
            Modifier
        }

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
        env.resolvedTier == ResolvedGlassTier.TIER_A_FULL_LIQUID
    ) {
        val shader = remember { AgslShaders.createHeroOrbShader() }
        val brush = remember(shader) { AgslShaders.shaderBrush(shader) }
        Canvas(
            modifier =
                modifier
                    .fillMaxSize()
                    .graphicsLayer { translationY = breathDp.dp.toPx() }
                    .then(dragModifier),
        ) {
            shader.setFloatUniform("uResolution", size.width.coerceAtLeast(1f), size.height.coerceAtLeast(1f))
            shader.setFloatUniform("uTime", elapsed)
            AgslShaders.updateColorUniform(shader, "uAccentA", accentA)
            AgslShaders.updateColorUniform(shader, "uAccentB", accentB)
            shader.setFloatUniform("uTilt", tilt.x, tilt.y)
            shader.setFloatUniform("uTouch", touchOffset.x, touchOffset.y)
            shader.setFloatUniform("uTouchStrength", touchStrength)
            shader.setFloatUniform("uCollapse", collapseProgress.coerceIn(0f, 1f))
            drawRect(brush = brush)
            drawOrbitalRings(accentA, accentB, elapsed, collapseProgress)
        }
    } else {
        Canvas(
            modifier =
                modifier
                    .fillMaxSize()
                    .graphicsLayer { translationY = breathDp.dp.toPx() }
                    .then(dragModifier),
        ) {
            val radius = size.minDimension * (0.34f * (1f - collapseProgress * 0.65f))
            val center = Offset(size.width / 2f, size.height / 2f)
            // Outer bloom halo.
            drawCircle(
                brush =
                    Brush.radialGradient(
                        colors = listOf(accentA.copy(alpha = 0.36f), accentB.copy(alpha = 0.14f), Color.Transparent),
                        center = center,
                        radius = radius * 1.9f,
                    ),
                radius = radius * 1.9f,
                center = center,
            )
            // Core glass sphere.
            drawCircle(
                brush =
                    Brush.radialGradient(
                        colors =
                            listOf(
                                Color.White.copy(alpha = 0.85f),
                                accentA.copy(alpha = 0.88f),
                                accentB.copy(alpha = 0.82f),
                                Color(0xFF141126).copy(alpha = 0.72f),
                            ),
                        center =
                            Offset(
                                center.x - radius * 0.32f + tilt.x * 16f,
                                center.y - radius * 0.34f + tilt.y * 16f,
                            ),
                        radius = radius * 1.35f,
                    ),
                radius = radius,
                center = center,
            )
            // Crisp specular rim.
            drawCircle(
                color = Color.White.copy(alpha = 0.42f),
                radius = radius,
                center = center,
                style = Stroke(width = 1.5.dp.toPx()),
            )
            drawOrbitalRings(accentA, accentB, elapsed, collapseProgress)
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawOrbitalRings(
    accentA: Color,
    accentB: Color,
    elapsed: Float,
    collapseProgress: Float,
) {
    val scale = (1f - collapseProgress * 0.55f).coerceAtLeast(0.3f)
    val rx = size.minDimension * 0.46f * scale
    val ry = size.minDimension * 0.17f * scale
    val topLeft = Offset((size.width - rx * 2f) / 2f, (size.height - ry * 2f) / 2f)
    val ringSize = Size(rx * 2f, ry * 2f)
    val stroke = Stroke(width = 1.4.dp.toPx())

    rotate(degrees = -22f + elapsed * 4f) {
        drawOval(color = accentA.copy(alpha = 0.46f), topLeft = topLeft, size = ringSize, style = stroke)
    }
    rotate(degrees = 28f - elapsed * 3.2f) {
        drawOval(color = accentB.copy(alpha = 0.38f), topLeft = topLeft, size = ringSize, style = stroke)
    }
}

/**
 * Expanding radial Liquid Glass shockwave played when a verified cleanup succeeds.
 */
@Composable
fun PurgeWaveOverlay(
    progress: Float,
    accentColor: Color,
    modifier: Modifier = Modifier,
) {
    if (progress <= 0f || progress >= 1f) return
    val env = LocalLiquidGlassEnvironment.current
    if (!env.allowsMotion) return

    Canvas(modifier = modifier.fillMaxSize()) {
        val maxRadius = size.maxDimension * 0.85f
        val radius = maxRadius * progress
        val alpha = (1f - progress) * 0.52f
        val center = Offset(size.width / 2f, size.height * 0.65f)
        drawCircle(
            color = accentColor.copy(alpha = alpha),
            radius = radius,
            center = center,
            style = Stroke(width = (18.dp.toPx() * (1f - progress)).coerceAtLeast(2f)),
        )
        drawCircle(
            color = Color.White.copy(alpha = alpha * 0.65f),
            radius = (radius - 10.dp.toPx()).coerceAtLeast(1f),
            center = center,
            style = Stroke(width = 2.dp.toPx()),
        )
    }
}
