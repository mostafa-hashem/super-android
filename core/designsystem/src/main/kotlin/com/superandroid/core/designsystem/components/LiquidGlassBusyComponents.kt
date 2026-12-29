package com.superandroid.core.designsystem.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.superandroid.core.designsystem.theme.LocalSuperColors
import com.superandroid.core.designsystem.theme.SuperTextStyles
import com.superandroid.core.liquidglass.GlassElevation
import com.superandroid.core.liquidglass.LiquidGlassSurface
import com.superandroid.core.liquidglass.LocalLiquidGlassEnvironment
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * 8-spoke radial Liquid Glass activity spinner modeled after Super Windows's
 * `draw_activity_spinner`. Uses a lifecycle-aware frame loop with quadratic tail fade.
 */
@Composable
fun LiquidGlassActivitySpinner(
    accentA: Color,
    accentB: Color,
    modifier: Modifier = Modifier,
    size: Dp = 24.dp,
) {
    val colors = LocalSuperColors.current
    val env = LocalLiquidGlassEnvironment.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var phase by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(lifecycleOwner, env.allowsMotion) {
        if (!env.allowsMotion) return@LaunchedEffect
        val start = System.nanoTime()
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                withFrameNanos { frameNanos ->
                    val elapsedSec = ((frameNanos - start) / 1_000_000_000.0).toFloat()
                    phase = (elapsedSec * 1.25f) % 1f
                }
            }
        }
    }

    val spokeCount = 8
    val angles = remember { FloatArray(spokeCount) { (it.toFloat() / spokeCount) * (2f * PI.toFloat()) - (PI.toFloat() * 0.5f) } }
    val cosTable = remember { FloatArray(spokeCount) { cos(angles[it]) } }
    val sinTable = remember { FloatArray(spokeCount) { sin(angles[it]) } }

    Canvas(modifier = modifier.size(size)) {
        val radius = this.size.minDimension * 0.46f
        val inner = radius * 0.44f
        val strokeWidth = (radius * 0.19f).coerceIn(1.6.dp.toPx(), 2.8.dp.toPx())
        val cx = this.size.width * 0.5f
        val cy = this.size.height * 0.5f
        val head = phase * spokeCount

        for (i in 0 until spokeCount) {
            val rawDist = (head - i) % spokeCount
            val dist = if (rawDist < 0f) rawDist + spokeCount else rawDist
            val tail = 1f - (dist / spokeCount)
            val fade = tail * tail
            val alpha = if (env.allowsMotion) 0.18f + fade * 0.82f else 0.35f + fade * 0.65f
            val baseColor = if (env.highContrast) colors.inkPrimary else lerp(accentB, accentA, fade)
            drawLine(
                color = baseColor.copy(alpha = alpha),
                start = Offset(cx + inner * cosTable[i], cy + inner * sinTable[i]),
                end = Offset(cx + radius * cosTable[i], cy + radius * sinTable[i]),
                strokeWidth = strokeWidth,
                cap = StrokeCap.Round,
            )
        }
    }
}

/**
 * Floating Liquid Glass busy dock shown during cleanup actions (mirrors Super Windows's
 * `paint_action_bar` busy mode + active bottom-edge comet shimmer ribbon).
 */
@Composable
fun LiquidGlassBusyDock(
    statusTitle: String,
    accentA: Color,
    accentB: Color,
    modifier: Modifier = Modifier,
    currentItem: String = "",
    progress: Float? = null,
) {
    val colors = LocalSuperColors.current
    val env = LocalLiquidGlassEnvironment.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var elapsed by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(lifecycleOwner, env.allowsMotion, progress) {
        if (!env.allowsMotion || progress != null) return@LaunchedEffect
        val start = System.nanoTime()
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                withFrameNanos { frameNanos ->
                    elapsed = ((frameNanos - start) / 1_000_000_000.0).toFloat()
                }
            }
        }
    }

    val animatedProgress by animateFloatAsState(
        targetValue = (progress ?: 0f).coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 180),
        label = "busyDockProgress",
    )

    LiquidGlassSurface(
        modifier =
            modifier
                .fillMaxWidth()
                .semantics { liveRegion = LiveRegionMode.Polite },
        elevation = GlassElevation.Bar,
        isDarkTheme = colors.isDark,
        tintColor = if (colors.isDark) Color(0xFF1A142B) else Color(0xFFF6F2FF),
        accentColor = accentA,
        cornerRadius = 24.dp,
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                LiquidGlassActivitySpinner(
                    accentA = accentA,
                    accentB = accentB,
                    size = 24.dp,
                )
                Spacer(modifier = Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = statusTitle,
                        style =
                            SuperTextStyles.BodyMedium.copy(
                                fontWeight = FontWeight.SemiBold,
                                fontFeatureSettings = SuperTextStyles.TabularFeature,
                            ),
                        color = colors.inkPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (currentItem.isNotEmpty()) {
                        LtrIsolatedText(
                            text = currentItem,
                            style = SuperTextStyles.Micro,
                            color = colors.inkMuted,
                            maxLines = 1,
                            overflow = TextOverflow.StartEllipsis,
                        )
                    }
                }
            }

            if (!env.highContrast) {
                Canvas(
                    modifier =
                        Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                            .height(3.dp),
                ) {
                    val h = size.height
                    val corner = CornerRadius(h * 0.5f, h * 0.5f)
                    if (progress != null) {
                        drawRoundRect(
                            color = colors.inkSubtle.copy(alpha = 0.2f),
                            size = Size(size.width, h),
                            cornerRadius = corner,
                        )
                        val fillW = (size.width * animatedProgress).coerceAtLeast(if (animatedProgress > 0f) h else 0f)
                        if (fillW > 0f) {
                            drawRoundRect(
                                brush = Brush.horizontalGradient(listOf(accentA, accentB)),
                                size = Size(fillW, h),
                                cornerRadius = corner,
                            )
                            drawCircle(
                                color = Color.White.copy(alpha = 0.85f),
                                radius = h * 0.8f,
                                center = Offset(fillW.coerceIn(h, size.width - h), h * 0.5f),
                            )
                        }
                    } else {
                        val segW = size.width * 0.34f
                        val maxX = (size.width - segW).coerceAtLeast(0f)
                        val wave = if (env.allowsMotion) 0.5f + 0.5f * sin(elapsed * 2.4f) else 0.33f
                        val startX = maxX * wave
                        drawRoundRect(
                            brush =
                                Brush.horizontalGradient(
                                    colors = listOf(accentA.copy(alpha = 0.1f), accentA, accentB),
                                    startX = startX,
                                    endX = startX + segW,
                                ),
                            topLeft = Offset(startX, 0f),
                            size = Size(segW, h),
                            cornerRadius = corner,
                        )
                    }
                }
            }
        }
    }
}
