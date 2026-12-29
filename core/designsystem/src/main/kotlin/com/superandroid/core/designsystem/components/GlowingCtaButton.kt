package com.superandroid.core.designsystem.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.superandroid.core.designsystem.theme.SuperTextStyles
import com.superandroid.core.liquidglass.LocalLiquidGlassEnvironment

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
