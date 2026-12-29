package com.superandroid.core.liquidglass

import android.os.Build
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

val LocalLiquidGlassEnvironment =
    staticCompositionLocalOf {
        LiquidGlassEnvironment(
            resolvedTier = ResolvedGlassTier.TIER_C_CLASSIC_FROST,
            reduceMotion = false,
            highContrast = false,
            isLowRam = false,
            isPowerSaveMode = false,
        )
    }

val LocalDeviceTilt = staticCompositionLocalOf { TiltVector() }

val LocalGlassAccent = staticCompositionLocalOf { Color(0xFFB058FC) }

/**
 * Provides the adaptive Liquid Glass rendering environment, gyroscope tilt vector, and active
 * mode accent down the composition tree.
 */
@Composable
fun LiquidGlassProvider(
    environment: LiquidGlassEnvironment,
    accentColor: Color,
    content: @Composable () -> Unit,
) {
    val tiltState = rememberDeviceTiltState(enabled = environment.allowsContinuousShaders)
    CompositionLocalProvider(
        LocalLiquidGlassEnvironment provides environment,
        LocalDeviceTilt provides tiltState.value,
        LocalGlassAccent provides accentColor,
        content = content,
    )
}

/**
 * Core Liquid Glass container supporting Tier A (AGSL SDF bevel + dispersion + specular rim),
 * Tier B (frosted optical gradient + RenderEffect-compatible sheen), Tier C (zero-blur calibrated
 * obsidian/porcelain frost), and High-Contrast opaque surfaces with 2dp borders.
 */
@Composable
fun LiquidGlassSurface(
    modifier: Modifier = Modifier,
    elevation: GlassElevation = GlassElevation.Card,
    isDarkTheme: Boolean = true,
    tintColor: Color? = null,
    accentColor: Color = LocalGlassAccent.current,
    cornerRadius: Dp = elevation.cornerRadiusDp.dp,
    backdropLuminance: Float = if (isDarkTheme) 0.12f else 0.90f,
    onClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val env = LocalLiquidGlassEnvironment.current
    val tilt = LocalDeviceTilt.current
    val shape: Shape = remember(cornerRadius) { RoundedCornerShape(cornerRadius) }
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    var touchOrigin by remember { mutableStateOf(Offset.Zero) }

    val scale by animateFloatAsState(
        targetValue = if (isPressed && onClick != null && env.allowsMotion) 0.96f else 1.0f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 520f),
        label = "glassPressScale",
    )
    val touchAlpha by animateFloatAsState(
        targetValue = if (isPressed && env.allowsMotion) 1f else 0f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "glassTouchFlare",
    )

    val baseTint = tintColor ?: if (isDarkTheme) Color(0xFF110F1F) else Color(0xFFFFFFFF)
    val baseAlpha = if (isDarkTheme) elevation.baseTintAlphaDark else elevation.baseTintAlphaLight
    val guardedAlpha =
        AdaptiveLuminanceGuard.computeScrimAlpha(
            baseAlpha = baseAlpha,
            isDarkTheme = isDarkTheme,
            backdropLuminance = backdropLuminance,
        )
    val effectiveTint = baseTint.copy(alpha = guardedAlpha)

    val borderStroke =
        when {
            env.highContrast -> BorderStroke(2.dp, if (isDarkTheme) Color.White else Color.Black)
            else -> null
        }

    val tierModifier =
        when {
            env.highContrast ->
                Modifier
                    .background(if (isDarkTheme) Color(0xFF0A0A12) else Color(0xFFFFFFFF), shape)
                    .border(borderStroke!!, shape)
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                env.resolvedTier == ResolvedGlassTier.TIER_A_FULL_LIQUID -> {
                val shader = remember { AgslShaders.createLiquidRimShader() }
                Modifier.drawWithCache {
                    val radiusPx = cornerRadius.toPx().coerceAtMost(size.minDimension / 2f)
                    val brush = AgslShaders.shaderBrush(shader)
                    onDrawBehind {
                        shader.setFloatUniform("uResolution", size.width.coerceAtLeast(1f), size.height.coerceAtLeast(1f))
                        shader.setFloatUniform("uCornerRadius", radiusPx)
                        AgslShaders.updateColorUniform(shader, "uTintColor", effectiveTint)
                        AgslShaders.updateColorUniform(shader, "uAccentColor", accentColor)
                        shader.setFloatUniform("uTilt", tilt.x, tilt.y)
                        shader.setFloatUniform("uTouch", touchOrigin.x, touchOrigin.y)
                        shader.setFloatUniform("uTouchAlpha", touchAlpha)
                        shader.setFloatUniform("uSpecularAlpha", elevation.specularAlpha)
                        shader.setFloatUniform("uDispersionPx", elevation.dispersionPx * env.qualityScale)
                        shader.setFloatUniform("uTime", 0f)
                        drawRect(brush = brush)
                    }
                }
            }
            else ->
                Modifier.drawWithCache {
                    val radiusPx = cornerRadius.toPx().coerceAtMost(size.minDimension / 2f)
                    val corner = CornerRadius(radiusPx, radiusPx)
                    val topHighlight =
                        if (isDarkTheme) {
                            Color.White.copy(alpha = elevation.specularAlpha)
                        } else {
                            Color.White.copy(alpha = 0.85f)
                        }
                    val bottomHighlight =
                        if (isDarkTheme) {
                            accentColor.copy(alpha = 0.14f)
                        } else {
                            accentColor.copy(alpha = 0.18f)
                        }
                    val fillBrush =
                        Brush.verticalGradient(
                            colors =
                                listOf(
                                    effectiveTint.copy(alpha = (effectiveTint.alpha + 0.08f).coerceAtMost(0.95f)),
                                    effectiveTint,
                                ),
                        )
                    val rimBrush =
                        Brush.linearGradient(
                            colors = listOf(topHighlight, Color.White.copy(alpha = 0.04f), bottomHighlight),
                            start = Offset.Zero,
                            end = Offset(size.width, size.height),
                        )
                    val stroke = Stroke(width = 1.dp.toPx())
                    onDrawBehind {
                        drawRoundRect(brush = fillBrush, cornerRadius = corner)
                        if (touchAlpha > 0.01f) {
                            drawCircle(
                                brush =
                                    Brush.radialGradient(
                                        colors =
                                            listOf(
                                                accentColor.copy(alpha = 0.22f * touchAlpha),
                                                Color.Transparent,
                                            ),
                                        center = touchOrigin,
                                        radius = size.maxDimension * 0.55f,
                                    ),
                                radius = size.maxDimension * 0.55f,
                                center = touchOrigin,
                            )
                        }
                        drawRoundRect(brush = rimBrush, cornerRadius = corner, style = stroke)
                    }
                }
        }

    val touchModifier =
        if (onClick != null) {
            Modifier
                .pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent()
                            event.changes.firstOrNull()?.position?.let { touchOrigin = it }
                        }
                    }
                }
                .clickable(
                    interactionSource = interactionSource,
                    indication = null,
                    onClick = onClick,
                )
        } else {
            Modifier
        }

    Box(
        modifier =
            modifier
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
                .clip(shape)
                .then(tierModifier)
                .then(touchModifier),
        content = content,
    )
}
