package com.superandroid.core.designsystem.components

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.HealthAndSafety
import androidx.compose.material.icons.rounded.PieChart
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.superandroid.core.designsystem.R
import com.superandroid.core.designsystem.haptics.LocalHapticEngine
import com.superandroid.core.designsystem.theme.LocalSuperColors
import com.superandroid.core.designsystem.theme.SuperTextStyles
import com.superandroid.core.domain.model.PrivilegeTier
import com.superandroid.core.domain.model.SuperMode
import com.superandroid.core.liquidglass.GlassElevation
import com.superandroid.core.liquidglass.LiquidGlassSurface

private data class NavTabMeta(
    val mode: SuperMode,
    val labelRes: Int,
    val icon: ImageVector,
)

private val SuperTabs =
    listOf(
        NavTabMeta(SuperMode.SMART_CLEAN, R.string.mode_smart_clean, Icons.Rounded.AutoAwesome),
        NavTabMeta(SuperMode.APPS, R.string.mode_apps, Icons.Rounded.Apps),
        NavTabMeta(SuperMode.STORAGE_LENS, R.string.mode_storage_lens, Icons.Rounded.PieChart),
        NavTabMeta(SuperMode.HEALTH, R.string.mode_health, Icons.Rounded.HealthAndSafety),
    )

/**
 * Compact-width floating Liquid Glass capsule dock with spring-animated active pill and
 * horizontal finger-scrubbing across modes with per-tab CLOCK_TICK micro-haptics.
 */
@Composable
fun FloatingCapsuleDock(
    activeMode: SuperMode,
    onSelectMode: (SuperMode) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalSuperColors.current
    val haptics = LocalHapticEngine.current
    val activeIndex = SuperTabs.indexOfFirst { it.mode == activeMode }.coerceAtLeast(0)
    val (accentA, accentB) = colors.accentPair(activeMode)
    var lastScrubIndex by remember(activeIndex) { mutableIntStateOf(activeIndex) }

    Box(
        modifier =
            modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(horizontal = 18.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        LiquidGlassSurface(
            modifier = Modifier.fillMaxWidth(),
            elevation = GlassElevation.Dock,
            isDarkTheme = colors.isDark,
            accentColor = accentA,
            cornerRadius = 32.dp,
        ) {
            BoxWithConstraints(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(6.dp)
                        .pointerInput(Unit) {
                            detectHorizontalDragGestures { change, _ ->
                                val idx =
                                    ((change.position.x / size.width.coerceAtLeast(1)) * SuperTabs.size)
                                        .toInt()
                                        .coerceIn(0, SuperTabs.lastIndex)
                                if (idx != lastScrubIndex) {
                                    lastScrubIndex = idx
                                    haptics?.tick()
                                    onSelectMode(SuperTabs[idx].mode)
                                }
                            }
                        },
            ) {
                val tabWidth = maxWidth / SuperTabs.size
                val pillOffset by animateDpAsState(
                    targetValue = tabWidth * activeIndex,
                    animationSpec = spring(dampingRatio = 0.72f, stiffness = 420f),
                    label = "dockPillOffset",
                )
                // Liquid active capsule pill.
                Box(
                    modifier =
                        Modifier
                            .offset(x = pillOffset)
                            .width(tabWidth)
                            .height(54.dp)
                            .clip(RoundedCornerShape(26.dp))
                            .background(
                                brush =
                                    Brush.linearGradient(
                                        colors = listOf(accentA.copy(alpha = 0.34f), accentB.copy(alpha = 0.28f)),
                                    ),
                            ),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SuperTabs.forEach { tab ->
                        val isSelected = tab.mode == activeMode
                        Column(
                            modifier =
                                Modifier
                                    .weight(1f)
                                    .height(54.dp)
                                    .clip(RoundedCornerShape(26.dp))
                                    .semantics {
                                        role = Role.Tab
                                        selected = isSelected
                                    }
                                    .clickable {
                                        if (!isSelected) {
                                            haptics?.tick()
                                            onSelectMode(tab.mode)
                                        }
                                    },
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            Icon(
                                imageVector = tab.icon,
                                contentDescription = null,
                                tint = if (isSelected) colors.inkPrimary else colors.inkMuted,
                                modifier = Modifier.size(21.dp),
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = stringResource(tab.labelRes),
                                style =
                                    SuperTextStyles.Micro.copy(
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    ),
                                color = if (isSelected) colors.inkPrimary else colors.inkMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Medium / Expanded floating left Liquid Glass sidebar (248dp) for tablets, foldables, and landscape.
 */
@Composable
fun LiquidGlassSidebar(
    activeMode: SuperMode,
    privilegeTier: PrivilegeTier,
    onSelectMode: (SuperMode) -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalSuperColors.current
    val haptics = LocalHapticEngine.current
    val (accentA, accentB) = colors.accentPair(activeMode)

    LiquidGlassSurface(
        modifier =
            modifier
                .width(248.dp)
                .fillMaxHeight()
                .padding(14.dp),
        elevation = GlassElevation.Dock,
        isDarkTheme = colors.isDark,
        accentColor = accentA,
        cornerRadius = 28.dp,
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxHeight()
                    .padding(16.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.padding(vertical = 8.dp, horizontal = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(
                        modifier =
                            Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(Brush.linearGradient(listOf(accentA, accentB))),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Shield,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    Column {
                        Text(
                            text = stringResource(R.string.app_brand_name),
                            style = SuperTextStyles.Heading,
                            color = colors.inkPrimary,
                        )
                        Text(
                            text = stringResource(R.string.app_tagline),
                            style = SuperTextStyles.Micro,
                            color = colors.inkMuted,
                        )
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                SuperTabs.forEach { tab ->
                    val isSelected = tab.mode == activeMode
                    val bg =
                        if (isSelected) {
                            Brush.linearGradient(listOf(accentA.copy(alpha = 0.28f), accentB.copy(alpha = 0.22f)))
                        } else {
                            Brush.linearGradient(listOf(Color.Transparent, Color.Transparent))
                        }
                    Row(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(bg)
                                .clickable {
                                    if (!isSelected) {
                                        haptics?.tick()
                                        onSelectMode(tab.mode)
                                    }
                                }
                                .padding(horizontal = 12.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(
                            imageVector = tab.icon,
                            contentDescription = null,
                            tint = if (isSelected) colors.inkPrimary else colors.inkMuted,
                            modifier = Modifier.size(20.dp),
                        )
                        Text(
                            text = stringResource(tab.labelRes),
                            style =
                                SuperTextStyles.BodyMedium.copy(
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                ),
                            color = if (isSelected) colors.inkPrimary else colors.inkMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                PrivilegeStatusPill(
                    tier = privilegeTier,
                    onClick = onOpenSettings,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable {
                                haptics?.tick()
                                onOpenSettings()
                            }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Settings,
                        contentDescription = null,
                        tint = colors.inkMuted,
                        modifier = Modifier.size(20.dp),
                    )
                    Text(
                        text = stringResource(R.string.mode_settings),
                        style = SuperTextStyles.BodyMedium,
                        color = colors.inkPrimary,
                    )
                }
            }
        }
    }
}

/**
 * Compact privilege tier badge pill showing Standard, Shizuku, or Root status cleanly.
 */
@Composable
fun PrivilegeStatusPill(
    tier: PrivilegeTier,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalSuperColors.current
    val (labelRes, dotColor) =
        when (tier) {
            PrivilegeTier.STANDARD -> R.string.privilege_standard to colors.inkMuted
            PrivilegeTier.SHIZUKU -> R.string.privilege_shizuku to colors.infoSky
            PrivilegeTier.ROOT -> R.string.privilege_root to colors.successEmerald
        }
    LiquidGlassSurface(
        modifier = modifier,
        elevation = GlassElevation.Pill,
        isDarkTheme = colors.isDark,
        accentColor = dotColor,
        onClick = onClick,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(
                modifier =
                    Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(dotColor),
            )
            Text(
                text = stringResource(labelRes),
                style = SuperTextStyles.Micro.copy(fontWeight = FontWeight.SemiBold),
                color = colors.inkPrimary,
                maxLines = 1,
            )
        }
    }
}

/**
 * Compact top header bar for phone layouts with mode eyebrow, privilege pill, and settings icon.
 */
@Composable
fun CompactGlassTopBar(
    eyebrow: String,
    privilegeTier: PrivilegeTier,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalSuperColors.current
    val haptics = LocalHapticEngine.current
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = eyebrow.uppercase(),
            style = SuperTextStyles.Eyebrow,
            color = colors.inkMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            PrivilegeStatusPill(
                tier = privilegeTier,
                onClick = onOpenSettings,
            )
            LiquidGlassSurface(
                modifier = Modifier.size(38.dp),
                elevation = GlassElevation.Pill,
                isDarkTheme = colors.isDark,
                cornerRadius = 999.dp,
                onClick = {
                    haptics?.tick()
                    onOpenSettings()
                },
            ) {
                Box(modifier = Modifier.size(38.dp), contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.Settings,
                        contentDescription = stringResource(R.string.mode_settings),
                        tint = colors.inkPrimary,
                        modifier = Modifier.size(19.dp),
                    )
                }
            }
        }
    }
}
