package com.superandroid.feature.storage.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.superandroid.core.designsystem.R
import com.superandroid.core.designsystem.components.LtrIsolatedText
import com.superandroid.core.designsystem.theme.LocalSuperColors
import com.superandroid.core.designsystem.theme.SuperTextStyles
import com.superandroid.core.domain.model.ByteFormatter
import com.superandroid.core.domain.model.StorageNode
import com.superandroid.core.liquidglass.GlassElevation
import com.superandroid.core.liquidglass.LiquidGlassSurface
import com.superandroid.feature.storage.VisualMapStyle
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

@Composable
internal fun GlassSunburstCard(
    activeNode: StorageNode?,
    style: VisualMapStyle,
    onToggleStyle: () -> Unit,
    onTapChild: (StorageNode) -> Unit,
) {
    val colors = LocalSuperColors.current
    val chartColors = colors.chartPalette
    val children = activeNode?.children?.take(6).orEmpty()
    val total = children.sumOf { it.sizeBytes }.coerceAtLeast(1L).toFloat()

    LiquidGlassSurface(
        modifier = Modifier.fillMaxWidth(),
        elevation = GlassElevation.Card,
        isDarkTheme = colors.isDark,
        cornerRadius = 22.dp,
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(activeNode?.name ?: "", style = SuperTextStyles.Heading, color = colors.inkPrimary)
                LiquidGlassSurface(elevation = GlassElevation.Pill, isDarkTheme = colors.isDark, onClick = onToggleStyle) {
                    Text(
                        text =
                            stringResource(
                                if (style == VisualMapStyle.SUNBURST) R.string.storage_bubble_label else R.string.storage_sunburst_label,
                            ),
                        style = SuperTextStyles.Micro,
                        color = colors.inkPrimary,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    )
                }
            }
            Spacer(modifier = Modifier.height(14.dp))
            Box(modifier = Modifier.size(200.dp), contentAlignment = Alignment.Center) {
                Canvas(
                    modifier =
                        Modifier
                            .size(200.dp)
                            .pointerInput(children, style) {
                                detectTapGestures { tap ->
                                    if (children.isEmpty() || style != VisualMapStyle.SUNBURST) return@detectTapGestures
                                    val dx = tap.x - size.width / 2f
                                    val dy = tap.y - size.height / 2f
                                    val dist = hypot(dx, dy)
                                    val minDim = minOf(size.width, size.height).toFloat()
                                    val minR = minDim * 0.24f
                                    val maxR = minDim * 0.50f
                                    if (dist in minR..maxR) {
                                        // Convert touch vector to degrees clockwise from 12 o'clock (-90°).
                                        var angle = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat() + 90f
                                        if (angle < 0f) angle += 360f
                                        var cursor = 0f
                                        for (child in children) {
                                            val sweep = ((child.sizeBytes / total) * 360f).coerceAtLeast(4f)
                                            if (angle in cursor..(cursor + sweep)) {
                                                if (child.isDirectory) onTapChild(child)
                                                break
                                            }
                                            cursor += sweep
                                        }
                                    }
                                }
                            },
                ) {
                    if (style == VisualMapStyle.SUNBURST) {
                        val stroke = 24.dp.toPx()
                        var startAngle = -90f
                        children.forEachIndexed { i, child ->
                            val sweep = ((child.sizeBytes / total) * 360f).coerceAtLeast(4f)
                            drawArc(
                                color = chartColors[i % chartColors.size],
                                startAngle = startAngle,
                                sweepAngle = (sweep - 2f).coerceAtLeast(2f),
                                useCenter = false,
                                topLeft = Offset(stroke, stroke),
                                size = Size(size.width - stroke * 2f, size.height - stroke * 2f),
                                style = Stroke(width = stroke, cap = StrokeCap.Butt),
                            )
                            startAngle += sweep
                        }
                    } else {
                        children.forEachIndexed { i, child ->
                            val ratio = (child.sizeBytes / total).coerceIn(0.08f, 0.45f)
                            val radius = (size.minDimension * ratio * 0.65f).coerceIn(18f, 70f)
                            val angle = i * (Math.PI * 2.0 / children.size.coerceAtLeast(1))
                            val dist = size.minDimension * 0.28f
                            drawCircle(
                                color = chartColors[i % chartColors.size].copy(alpha = 0.72f),
                                radius = radius,
                                center =
                                    Offset(
                                        size.width / 2f + cos(angle).toFloat() * dist,
                                        size.height / 2f + sin(angle).toFloat() * dist,
                                    ),
                            )
                        }
                    }
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    LtrIsolatedText(
                        text = ByteFormatter.format(activeNode?.sizeBytes ?: 0L),
                        style = SuperTextStyles.MetricValue,
                        color = colors.inkPrimary,
                    )
                    Text(
                        stringResource(R.string.storage_files_count, activeNode?.fileCount ?: 0),
                        style = SuperTextStyles.Micro,
                        color = colors.inkMuted,
                    )
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            children.forEachIndexed { idx, child ->
                Row(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { onTapChild(child) }
                            .padding(vertical = 4.dp, horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier =
                            Modifier
                                .size(10.dp)
                                .clip(RoundedCornerShape(3.dp))
                                .background(chartColors[idx % chartColors.size]),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        child.name,
                        style = SuperTextStyles.Micro,
                        color = colors.inkPrimary,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    LtrIsolatedText(ByteFormatter.format(child.sizeBytes))
                }
            }
        }
    }
}
