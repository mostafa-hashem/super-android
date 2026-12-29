package com.superandroid.feature.storage.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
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
import com.superandroid.core.designsystem.components.LtrIsolatedText
import com.superandroid.core.designsystem.haptics.LocalHapticEngine
import com.superandroid.core.designsystem.theme.LocalSuperColors
import com.superandroid.core.designsystem.theme.SuperTextStyles
import com.superandroid.core.domain.model.ByteFormatter
import com.superandroid.core.domain.model.StorageVolumeInfo
import com.superandroid.core.liquidglass.GlassElevation
import com.superandroid.core.liquidglass.LiquidGlassOrbSurface
import com.superandroid.core.liquidglass.LiquidGlassSurface
import com.superandroid.feature.storage.StorageLensUiState

@Composable
internal fun StorageHeroSection(
    state: StorageLensUiState,
    accentA: Color,
    accentB: Color,
    contentPadding: PaddingValues,
    onSelectVolume: (StorageVolumeInfo) -> Unit,
    onStartMap: () -> Unit,
) {
    val colors = LocalSuperColors.current
    val haptics = LocalHapticEngine.current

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
            Box(modifier = Modifier.size(182.dp), contentAlignment = Alignment.Center) {
                LiquidGlassOrbSurface(
                    accentA = accentA,
                    accentB = accentB,
                    onTouchImpulse = { haptics?.tick() },
                )
            }
        }
        item {
            Text(
                stringResource(R.string.storage_headline),
                style = SuperTextStyles.Hero,
                color = colors.inkPrimary,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                stringResource(R.string.storage_subtitle),
                style = SuperTextStyles.Body,
                color = colors.inkMuted,
                textAlign = TextAlign.Center,
            )
        }
        item {
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                state.volumes.forEach { vol ->
                    val selected = state.selectedVolume?.id == vol.id
                    LiquidGlassSurface(
                        elevation = GlassElevation.Card,
                        isDarkTheme = colors.isDark,
                        tintColor = if (selected) accentA.copy(alpha = 0.28f) else null,
                        accentColor = accentA,
                        onClick = { onSelectVolume(vol) },
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                            Text(vol.label, style = SuperTextStyles.BodyMedium, color = colors.inkPrimary)
                            LtrIsolatedText(
                                stringResource(
                                    R.string.storage_vol_free_of,
                                    ByteFormatter.format(vol.userFreeBytes),
                                    ByteFormatter.format(vol.userTotalBytes),
                                ),
                            )
                            if (vol.systemReservedBytes > 0L) {
                                Text(
                                    stringResource(
                                        R.string.storage_system_reserved,
                                        ByteFormatter.format(vol.systemReservedBytes),
                                    ),
                                    style = SuperTextStyles.Micro,
                                    color = colors.inkSubtle,
                                )
                            }
                        }
                    }
                }
            }
        }
        item {
            GlowingCircularCta(
                label = stringResource(R.string.action_map),
                accentA = accentA,
                accentB = accentB,
                onClick = {
                    haptics?.click()
                    onStartMap()
                },
            )
        }
    }
}
