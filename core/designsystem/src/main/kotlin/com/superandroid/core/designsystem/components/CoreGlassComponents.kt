package com.superandroid.core.designsystem.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.WarningAmber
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.text.BidiFormatter
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.superandroid.core.designsystem.R
import com.superandroid.core.designsystem.theme.LocalSuperColors
import com.superandroid.core.designsystem.theme.SuperTextStyles
import com.superandroid.core.domain.model.ByteFormatter
import com.superandroid.core.domain.model.SafetyTag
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
 * Renders paths, package IDs, version strings, and byte values in strict LTR isolation
 * so punctuation never scrambles inside Arabic RTL text.
 */
@Composable
fun LtrIsolatedText(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = LocalSuperColors.current.inkMuted,
    style: androidx.compose.ui.text.TextStyle = SuperTextStyles.Micro,
    maxLines: Int = 1,
    overflow: TextOverflow = TextOverflow.Ellipsis,
) {
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val formatted =
        remember(text, isRtl) {
            if (isRtl) BidiFormatter.getInstance(true).unicodeWrap(text) else text
        }
    Text(
        text = formatted,
        modifier = modifier,
        color = color,
        style = style,
        maxLines = maxLines,
        overflow = overflow,
    )
}

/**
 * Glowing circular hero CTA (`Scan` / `Map`) with generous transparent outer canvas padding
 * so its radial bloom halo is never clipped by sibling bounds.
 */
@Composable
fun GlowingCircularCta(
    label: String,
    accentA: Color,
    accentB: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    diameter: Dp = 118.dp,
    enabled: Boolean = true,
) {
    val env = LocalLiquidGlassEnvironment.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed && enabled && env.allowsMotion) 0.94f else 1f,
        animationSpec = spring(dampingRatio = 0.68f, stiffness = 480f),
        label = "ctaScale",
    )

    Box(
        modifier =
            modifier
                .size(diameter + 56.dp)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
                .semantics {
                    role = Role.Button
                    contentDescription = label
                },
        contentAlignment = Alignment.Center,
    ) {
        if (!env.highContrast) {
            Canvas(modifier = Modifier.size(diameter + 56.dp)) {
                val r = size.minDimension / 2f
                drawCircle(
                    brush =
                        Brush.radialGradient(
                            colors =
                                listOf(
                                    accentA.copy(alpha = if (isPressed) 0.56f else 0.42f),
                                    accentB.copy(alpha = if (isPressed) 0.28f else 0.18f),
                                    Color.Transparent,
                                ),
                            center = Offset(size.width / 2f, size.height / 2f),
                            radius = r,
                        ),
                    radius = r,
                )
            }
        }
        Box(
            modifier =
                Modifier
                    .size(diameter)
                    .clip(CircleShape)
                    .background(
                        brush =
                            Brush.linearGradient(
                                colors = if (enabled) listOf(accentA, accentB) else listOf(Color.Gray, Color.DarkGray),
                            ),
                    )
                    .clickable(
                        enabled = enabled,
                        interactionSource = interactionSource,
                        indication = null,
                        onClick = onClick,
                    ),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(modifier = Modifier.size(diameter)) {
                drawCircle(
                    color = Color.White.copy(alpha = 0.34f),
                    radius = (size.minDimension / 2f) - 2.dp.toPx(),
                    style = Stroke(width = 1.6.dp.toPx()),
                )
            }
            Text(
                text = label,
                style = SuperTextStyles.Heading.copy(fontWeight = FontWeight.Bold),
                color = Color.White,
                maxLines = 2,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 12.dp),
            )
        }
    }
}

/**
 * Live telemetry ring widget displaying real device API metrics (Storage, Memory, Battery/Thermal)
 * with tabular numerals and calm glass framing.
 */
@Composable
fun TelemetryGlassRing(
    label: String,
    value: String,
    subtitle: String,
    progress: Float,
    accentColor: Color,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
) {
    val colors = LocalSuperColors.current
    val animatedProgress by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessLow),
        label = "telemetryRing",
    )

    LiquidGlassSurface(
        modifier = modifier,
        elevation = GlassElevation.Card,
        isDarkTheme = colors.isDark,
        accentColor = accentColor,
        cornerRadius = 20.dp,
        onClick = onClick,
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier = Modifier.size(58.dp),
                contentAlignment = Alignment.Center,
            ) {
                Canvas(modifier = Modifier.size(58.dp)) {
                    val strokePx = 5.5.dp.toPx()
                    val inset = strokePx / 2f
                    val arcSize = Size(size.width - strokePx, size.height - strokePx)
                    drawArc(
                        color = colors.inkSubtle.copy(alpha = 0.28f),
                        startAngle = 0f,
                        sweepAngle = 360f,
                        useCenter = false,
                        topLeft = Offset(inset, inset),
                        size = arcSize,
                        style = Stroke(width = strokePx, cap = StrokeCap.Round),
                    )
                    drawArc(
                        color = accentColor,
                        startAngle = -90f,
                        sweepAngle = 360f * animatedProgress,
                        useCenter = false,
                        topLeft = Offset(inset, inset),
                        size = arcSize,
                        style = Stroke(width = strokePx, cap = StrokeCap.Round),
                    )
                }
                Text(
                    text = "${(animatedProgress * 100).toInt()}%",
                    style =
                        SuperTextStyles.Micro.copy(
                            fontWeight = FontWeight.Bold,
                            fontFeatureSettings = SuperTextStyles.TabularFeature,
                        ),
                    color = colors.inkPrimary,
                    maxLines = 1,
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = label,
                style = SuperTextStyles.Micro,
                color = colors.inkMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(2.dp))
            LtrIsolatedText(
                text = value,
                style =
                    SuperTextStyles.BodyMedium.copy(
                        fontWeight = FontWeight.Bold,
                        fontFeatureSettings = SuperTextStyles.TabularFeature,
                    ),
                color = colors.inkPrimary,
            )
            Text(
                text = subtitle,
                style = SuperTextStyles.Micro,
                color = colors.inkSubtle,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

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

                // Outer calm track.
                drawCircle(
                    color = colors.inkSubtle.copy(alpha = 0.22f),
                    radius = outerR,
                    style = Stroke(width = outerStroke),
                )
                // Counter-rotating plasma arc 1.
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
                // Counter-rotating plasma arc 2.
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
                // Sparse ambient energy motes drifting inward toward core (zero allocations).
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

@Composable
fun SafetyBadge(
    tag: SafetyTag,
    modifier: Modifier = Modifier,
) {
    val colors = LocalSuperColors.current
    val (labelRes, tint, icon) =
        when (tag) {
            SafetyTag.SAFE -> Triple(R.string.badge_safe, colors.successEmerald, Icons.Rounded.Shield)
            SafetyTag.REVIEW -> Triple(R.string.badge_review, colors.warningAmber, Icons.Rounded.WarningAmber)
            SafetyTag.PROTECTED -> Triple(R.string.badge_protected, colors.infoSky, Icons.Rounded.Lock)
            SafetyTag.CRITICAL_LOCKED -> Triple(R.string.badge_critical_locked, colors.dangerCoral, Icons.Rounded.Lock)
        }
    Row(
        modifier =
            modifier
                .clip(RoundedCornerShape(999.dp))
                .background(tint.copy(alpha = 0.16f))
                .padding(horizontal = 8.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(12.dp),
        )
        Text(
            text = stringResource(labelRes),
            style = SuperTextStyles.Micro.copy(fontWeight = FontWeight.SemiBold),
            color = tint,
            maxLines = 1,
        )
    }
}

/**
 * Inline frosted coral confirmation bar for destructive workflows. Separate confirmations are
 * enforced for uninstall vs leftover cleanup and permanent delete shows an explicit warning.
 */
@Composable
fun InlineCoralConfirmationBar(
    title: String,
    subtitle: String,
    confirmLabel: String,
    isPermanentDelete: Boolean,
    onConfirm: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
    optionalCheckboxLabel: String? = null,
    optionalCheckboxChecked: Boolean = false,
    onOptionalCheckboxToggle: ((Boolean) -> Unit)? = null,
) {
    val colors = LocalSuperColors.current
    LiquidGlassSurface(
        modifier =
            modifier
                .fillMaxWidth()
                .semantics { liveRegion = LiveRegionMode.Polite },
        elevation = GlassElevation.Bar,
        isDarkTheme = colors.isDark,
        tintColor = if (colors.isDark) Color(0xFF2B121B) else Color(0xFFFFF1F3),
        accentColor = colors.dangerCoral,
        cornerRadius = 22.dp,
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(
                    imageVector = Icons.Rounded.WarningAmber,
                    contentDescription = null,
                    tint = colors.dangerCoral,
                    modifier = Modifier.size(22.dp),
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = SuperTextStyles.Heading,
                        color = colors.inkPrimary,
                    )
                    Text(
                        text = subtitle,
                        style = SuperTextStyles.Micro,
                        color = colors.inkMuted,
                    )
                }
            }
            if (isPermanentDelete) {
                Text(
                    text = stringResource(R.string.warning_permanent_delete),
                    style = SuperTextStyles.Micro.copy(fontWeight = FontWeight.SemiBold),
                    color = colors.dangerCoral,
                )
            }
            if (optionalCheckboxLabel != null && onOptionalCheckboxToggle != null) {
                Row(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onOptionalCheckboxToggle(!optionalCheckboxChecked) }
                            .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    androidx.compose.material3.Checkbox(
                        checked = optionalCheckboxChecked,
                        onCheckedChange = onOptionalCheckboxToggle,
                    )
                    Text(
                        text = optionalCheckboxLabel,
                        style = SuperTextStyles.Body,
                        color = colors.inkPrimary,
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                LiquidGlassSurface(
                    modifier = Modifier.weight(1f),
                    elevation = GlassElevation.Pill,
                    isDarkTheme = colors.isDark,
                    onClick = onCancel,
                ) {
                    Text(
                        text = stringResource(R.string.action_cancel),
                        style = SuperTextStyles.BodyMedium,
                        color = colors.inkPrimary,
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .padding(vertical = 12.dp),
                        textAlign = TextAlign.Center,
                    )
                }
                Box(
                    modifier =
                        Modifier
                            .weight(1.3f)
                            .clip(RoundedCornerShape(999.dp))
                            .background(colors.dangerCoral)
                            .clickable(onClick = onConfirm)
                            .padding(vertical = 12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = confirmLabel,
                        style = SuperTextStyles.BodyMedium.copy(fontWeight = FontWeight.Bold),
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}
