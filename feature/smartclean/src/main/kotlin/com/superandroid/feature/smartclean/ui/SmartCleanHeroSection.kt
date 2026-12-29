package com.superandroid.feature.smartclean.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.superandroid.core.designsystem.R
import com.superandroid.core.designsystem.components.GlowingCircularCta
import com.superandroid.core.designsystem.components.TelemetryGlassRing
import com.superandroid.core.designsystem.haptics.LocalHapticEngine
import com.superandroid.core.designsystem.theme.LocalSuperColors
import com.superandroid.core.designsystem.theme.SuperTextStyles
import com.superandroid.core.domain.model.ByteFormatter
import com.superandroid.core.domain.model.DeleteMode
import com.superandroid.core.liquidglass.GlassElevation
import com.superandroid.core.liquidglass.LiquidGlassOrbSurface
import com.superandroid.core.liquidglass.LiquidGlassSurface
import com.superandroid.feature.smartclean.SmartCleanUiState

@Composable
internal fun SmartCleanHeroSection(
    state: SmartCleanUiState,
    accentA: Color,
    accentB: Color,
    contentPadding: PaddingValues,
    onScan: () -> Unit,
    onOpenVault: () -> Unit,
    onToggleNearDuplicates: (Boolean) -> Unit,
) {
    val colors = LocalSuperColors.current
    val haptics = LocalHapticEngine.current
    val storageProgress = (state.storageUsedBytes.toFloat() / state.storageTotalBytes.coerceAtLeast(1L)).coerceIn(0f, 1f)
    val memProgress = (state.memoryUsedBytes.toFloat() / state.memoryTotalBytes.coerceAtLeast(1L)).coerceIn(0f, 1f)
    val batProgress = (state.battery.percent / 100f).coerceIn(0f, 1f)

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding =
            PaddingValues(
                top = contentPadding.calculateTopPadding() + 8.dp,
                bottom = contentPadding.calculateBottomPadding() + 24.dp,
                start = 18.dp,
                end = 18.dp,
            ),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Box(
                modifier = Modifier.size(188.dp),
                contentAlignment = Alignment.Center,
            ) {
                LiquidGlassOrbSurface(
                    accentA = accentA,
                    accentB = accentB,
                    onTouchImpulse = { haptics?.tick() },
                )
            }
        }
        item {
            Text(
                text = stringResource(R.string.sc_headline),
                style = SuperTextStyles.Hero,
                color = colors.inkPrimary,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.sc_subtitle),
                style = SuperTextStyles.Body,
                color = colors.inkMuted,
                textAlign = TextAlign.Center,
            )
        }
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            ) {
                FeaturePill(stringResource(R.string.sc_pill_one_click))
                FeaturePill(stringResource(R.string.sc_pill_trash_first))
                FeaturePill(stringResource(R.string.sc_pill_offline))
            }
        }
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                TelemetryGlassRing(
                    label = stringResource(R.string.sc_metric_storage),
                    value = ByteFormatter.format(state.storageFreeBytes),
                    subtitle = stringResource(R.string.sc_metric_free_suffix, ByteFormatter.format(state.storageTotalBytes)),
                    progress = storageProgress,
                    accentColor = accentA,
                    modifier = Modifier.weight(1f),
                )
                TelemetryGlassRing(
                    label = stringResource(R.string.sc_metric_memory),
                    value = ByteFormatter.format(state.memoryUsedBytes),
                    subtitle = stringResource(R.string.sc_metric_info_only),
                    progress = memProgress,
                    accentColor = colors.infoSky,
                    modifier = Modifier.weight(1f),
                )
                TelemetryGlassRing(
                    label = stringResource(R.string.sc_metric_battery),
                    value = "${state.battery.temperatureCelsius}°C",
                    subtitle = state.battery.healthStatus,
                    progress = batProgress,
                    accentColor = colors.successEmerald,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        item {
            GlowingCircularCta(
                label = stringResource(R.string.action_scan),
                accentA = accentA,
                accentB = accentB,
                onClick = onScan,
            )
        }
        item {
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                LiquidGlassSurface(elevation = GlassElevation.Pill, isDarkTheme = colors.isDark) {
                    Text(
                        text =
                            if (state.deleteMode == DeleteMode.QUARANTINE_TRASH) {
                                stringResource(R.string.sc_mode_trash_vault)
                            } else {
                                stringResource(R.string.sc_mode_direct_delete)
                            },
                        style = SuperTextStyles.Micro,
                        color = if (state.deleteMode == DeleteMode.DIRECT_PERMANENT) colors.dangerCoral else colors.inkMuted,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    )
                }
                LiquidGlassSurface(
                    elevation = GlassElevation.Pill,
                    isDarkTheme = colors.isDark,
                    onClick = onOpenVault,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(Icons.Rounded.Inventory2, contentDescription = null, tint = colors.inkPrimary, modifier = Modifier.size(14.dp))
                        Text(
                            text = "${stringResource(R.string.sc_quarantine_vault)} (${state.vaultItems.size})",
                            style = SuperTextStyles.Micro,
                            color = colors.inkPrimary,
                        )
                    }
                }
            }
        }
        item {
            LiquidGlassSurface(
                modifier = Modifier.fillMaxWidth(),
                elevation = GlassElevation.Card,
                isDarkTheme = colors.isDark,
                cornerRadius = 18.dp,
            ) {
                Row(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = stringResource(R.string.sc_near_duplicates_toggle),
                        style = SuperTextStyles.Body,
                        color = colors.inkPrimary,
                        modifier = Modifier.weight(1f),
                    )
                    Switch(checked = state.includeNearDuplicates, onCheckedChange = onToggleNearDuplicates)
                }
            }
        }
    }
}

@Composable
private fun FeaturePill(text: String) {
    val colors = LocalSuperColors.current
    LiquidGlassSurface(elevation = GlassElevation.Pill, isDarkTheme = colors.isDark) {
        Text(
            text = text,
            style = SuperTextStyles.Micro,
            color = colors.inkMuted,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            maxLines = 1,
        )
    }
}
