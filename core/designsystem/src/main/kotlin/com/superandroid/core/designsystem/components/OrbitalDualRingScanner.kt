package com.superandroid.core.designsystem.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.superandroid.core.designsystem.R
import com.superandroid.core.designsystem.theme.LocalSuperColors
import com.superandroid.core.designsystem.theme.SuperTextStyles
import com.superandroid.core.domain.model.ByteFormatter
import com.superandroid.core.domain.model.ScanStageProgress
import com.superandroid.core.domain.model.ScanStageStatus
import com.superandroid.core.liquidglass.GlassElevation
import com.superandroid.core.liquidglass.LiquidGlassSurface
import com.superandroid.core.liquidglass.LocalLiquidGlassEnvironment
import kotlinx.collections.immutable.ImmutableList
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Upgraded Orbital Dual-Ring + Particle Scanner with rolling tabular byte odometer,
 * single-line LTR-isolated live path ticker, staggered Liquid Glass stage checklist cards,
 * and an immediately reachable Cancel button. Zero bouncing linear progress bars.
 */
@Composable
fun OrbitalDualRingScanner(
    accentA: Color,
    accentB: Color,
    discoveredBytes: Long,
    currentPath: String,
    stages: ImmutableList<ScanStageProgress>,
    stageTitleResolver: (ScanStageProgress) -> String,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalSuperColors.current
    val env = LocalLiquidGlassEnvironment.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var elapsed by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(lifecycleOwner, env.allowsMotion) {
        if (!env.allowsMotion) return@LaunchedEffect
        val start = System.nanoTime()
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                withFrameNanos { frameNanos ->
                    elapsed = ((frameNanos - start) / 1_000_000_000.0).toFloat()
                }
            }
        }
    }

    val moteAngles = remember { FloatArray(14) { (it * (2f * PI.toFloat() / 14f)) } }
    val moteSeeds = remember { FloatArray(14) { (it * 0.173f) % 1f } }

    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier.size(216.dp),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(modifier = Modifier.size(216.dp)) {
                val outerStroke = 6.dp.toPx()
                val innerStroke = 4.5.dp.toPx()
                val cx = size.width / 2f
                val cy = size.height / 2f
                val outerR = size.minDimension * 0.44f
                val innerR = size.minDimension * 0.34f

                drawCircle(
                    color = colors.inkSubtle.copy(alpha = 0.22f),
                    radius = outerR,
                    style = Stroke(width = outerStroke),
                )
                rotate(degrees = elapsed * 92f) {
                    drawArc(
                        brush =
                            Brush.sweepGradient(
                                colors = listOf(Color.Transparent, accentA.copy(alpha = 0.4f), accentA, accentB),
                            ),
                        startAngle = 0f,
                        sweepAngle = 215f,
                        useCenter = false,
                        topLeft = Offset(cx - outerR, cy - outerR),
                        size = Size(outerR * 2f, outerR * 2f),
                        style = Stroke(width = outerStroke, cap = StrokeCap.Round),
                    )
                }
                rotate(degrees = -elapsed * 124f) {
                    drawArc(
                        brush =
                            Brush.sweepGradient(
                                colors = listOf(Color.Transparent, accentB.copy(alpha = 0.35f), accentB, accentA),
                            ),
                        startAngle = 90f,
                        sweepAngle = 175f,
                        useCenter = false,
                        topLeft = Offset(cx - innerR, cy - innerR),
                        size = Size(innerR * 2f, innerR * 2f),
                        style = Stroke(width = innerStroke, cap = StrokeCap.Round),
                    )
                }
                if (env.allowsMotion) {
                    for (i in moteAngles.indices) {
                        val phase = (elapsed * 0.35f + moteSeeds[i]) % 1f
                        val r = outerR * (1.08f - phase * 0.62f)
                        val angle = moteAngles[i] + elapsed * 0.4f
                        val alpha = sin(phase * PI.toFloat()) * 0.72f
                        drawCircle(
                            color = if (i % 2 == 0) accentA.copy(alpha = alpha) else accentB.copy(alpha = alpha),
                            radius = 2.6.dp.toPx(),
                            center = Offset(cx + cos(angle) * r, cy + sin(angle) * r),
                        )
                    }
                }
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                AnimatedContent(
                    targetState = ByteFormatter.format(discoveredBytes),
                    transitionSpec = {
                        (slideInVertically { it / 3 } + fadeIn()) togetherWith
                            (slideOutVertically { -it / 3 } + fadeOut())
                    },
                    label = "odometerBytes",
                ) { formatted ->
                    LtrIsolatedText(
                        text = formatted,
                        style = SuperTextStyles.Odometer,
                        color = colors.inkPrimary,
                    )
                }
                Text(
                    text = stringResource(R.string.scan_discovered_so_far),
                    style = SuperTextStyles.Micro,
                    color = colors.inkMuted,
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))
        LtrIsolatedText(
            text = currentPath.ifEmpty { stringResource(R.string.scan_preparing) },
            style = SuperTextStyles.Micro,
            color = colors.inkSubtle,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp),
            maxLines = 1,
            overflow = TextOverflow.StartEllipsis,
        )

        Spacer(modifier = Modifier.height(18.dp))
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            stages.forEach { stage ->
                StageChecklistCard(
                    stage = stage,
                    title = stageTitleResolver(stage),
                    accentColor = accentA,
                    elapsed = elapsed,
                )
            }
        }

        Spacer(modifier = Modifier.height(18.dp))
        LiquidGlassSurface(
            elevation = GlassElevation.Pill,
            isDarkTheme = colors.isDark,
            accentColor = colors.dangerCoral,
            onClick = onCancel,
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 22.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = null,
                    tint = colors.inkPrimary,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = stringResource(R.string.action_cancel_scan),
                    style = SuperTextStyles.BodyMedium,
                    color = colors.inkPrimary,
                )
            }
        }
    }
}

@Composable
private fun StageChecklistCard(
    stage: ScanStageProgress,
    title: String,
    accentColor: Color,
    elapsed: Float,
) {
    val colors = LocalSuperColors.current
    LiquidGlassSurface(
        modifier = Modifier.fillMaxWidth(),
        elevation = GlassElevation.Card,
        isDarkTheme = colors.isDark,
        accentColor = if (stage.status == ScanStageStatus.COMPLETED) colors.successEmerald else accentColor,
        cornerRadius = 16.dp,
    ) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            when (stage.status) {
                ScanStageStatus.COMPLETED -> {
                    Box(
                        modifier =
                            Modifier
                                .size(22.dp)
                                .clip(CircleShape)
                                .background(colors.successEmerald.copy(alpha = 0.2f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = null,
                            tint = colors.successEmerald,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                }
                ScanStageStatus.ACTIVE -> {
                    Canvas(modifier = Modifier.size(22.dp)) {
                        val spokeCount = 8
                        val cx = size.width / 2f
                        val cy = size.height / 2f
                        for (i in 0 until spokeCount) {
                            val angle = i * (360f / spokeCount) + elapsed * 240f
                            val rad = Math.toRadians(angle.toDouble())
                            val alpha = ((i + 1).toFloat() / spokeCount.toFloat())
                            drawLine(
                                color = accentColor.copy(alpha = alpha),
                                start =
                                    Offset(
                                        cx + cos(rad).toFloat() * size.minDimension * 0.24f,
                                        cy + sin(rad).toFloat() * size.minDimension * 0.24f,
                                    ),
                                end =
                                    Offset(
                                        cx + cos(rad).toFloat() * size.minDimension * 0.45f,
                                        cy + sin(rad).toFloat() * size.minDimension * 0.45f,
                                    ),
                                strokeWidth = 2.dp.toPx(),
                                cap = StrokeCap.Round,
                            )
                        }
                    }
                }
                else -> {
                    Canvas(modifier = Modifier.size(22.dp)) {
                        drawCircle(
                            color = colors.inkSubtle.copy(alpha = 0.55f),
                            radius = size.minDimension * 0.36f,
                            style =
                                Stroke(
                                    width = 1.6.dp.toPx(),
                                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f)),
                                ),
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = title,
                style = SuperTextStyles.BodyMedium,
                color = if (stage.status == ScanStageStatus.PENDING) colors.inkMuted else colors.inkPrimary,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (stage.discoveredBytes > 0L) {
                Spacer(modifier = Modifier.width(8.dp))
                LtrIsolatedText(
                    text = ByteFormatter.format(stage.discoveredBytes),
                    style =
                        SuperTextStyles.Micro.copy(
                            fontWeight = FontWeight.Bold,
                            fontFeatureSettings = SuperTextStyles.TabularFeature,
                        ),
                    color = colors.inkMuted,
                )
            }
        }
    }
}
