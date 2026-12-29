package com.superandroid.feature.health

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.superandroid.core.designsystem.R
import com.superandroid.core.designsystem.components.LtrIsolatedText
import com.superandroid.core.designsystem.theme.LocalSuperColors
import com.superandroid.core.designsystem.theme.SuperTextStyles
import com.superandroid.core.domain.model.SuperMode
import com.superandroid.core.liquidglass.GlassElevation
import com.superandroid.core.liquidglass.LiquidGlassSurface
import com.superandroid.feature.health.ui.BatteryHealthSection
import com.superandroid.feature.health.ui.DiagnosticItemCard
import com.superandroid.feature.health.ui.MaintenanceActionsCard
import com.superandroid.feature.health.ui.SystemShortcutsSection

@Composable
fun HealthScreen(
    contentPadding: PaddingValues,
    viewModel: HealthViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val colors = LocalSuperColors.current
    val (accentA, accentB) = colors.accentPair(SuperMode.HEALTH)

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding =
            PaddingValues(
                top = contentPadding.calculateTopPadding() + 8.dp,
                bottom = contentPadding.calculateBottomPadding() + 28.dp,
                start = 16.dp,
                end = 16.dp,
            ),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.health_title), style = SuperTextStyles.Title, color = colors.inkPrimary)
                    Text(stringResource(R.string.health_subtitle), style = SuperTextStyles.Micro, color = colors.inkMuted)
                }
                IconButton(onClick = viewModel::refresh) {
                    Icon(Icons.Rounded.Refresh, contentDescription = stringResource(R.string.health_refresh), tint = colors.inkPrimary)
                }
            }
        }

        state.actionStatus?.let { msg ->
            item {
                LiquidGlassSurface(elevation = GlassElevation.Card, isDarkTheme = colors.isDark, accentColor = accentB) {
                    Text(msg, style = SuperTextStyles.Micro, color = colors.inkPrimary, modifier = Modifier.padding(14.dp))
                }
            }
        }

        item {
            BatteryHealthSection(
                battery = state.battery,
                securityPatch = state.securityPatch,
                accentA = accentA,
                accentB = accentB,
            )
        }

        items(state.diagnostics, key = { it.id }) { item ->
            DiagnosticItemCard(item = item, onOpenAction = viewModel::openSettingsAction)
        }

        item {
            MaintenanceActionsCard(
                canCompileArt = state.canCompileArt,
                canRunFstrim = state.canRunFstrim,
                isActionRunning = state.isActionRunning,
                onReindex = viewModel::reindexMediaStore,
                onOptimizeArt = viewModel::optimizeArtProfiles,
                onRunFstrim = viewModel::runFstrim,
            )
        }

        if (state.specialAccessApps.isNotEmpty()) {
            item {
                Text(stringResource(R.string.health_sec_privacy), style = SuperTextStyles.Heading, color = colors.inkPrimary)
            }
            items(state.specialAccessApps.take(15), key = { it.packageName }) { audit ->
                LiquidGlassSurface(
                    modifier = Modifier.fillMaxWidth(),
                    elevation = GlassElevation.Card,
                    isDarkTheme = colors.isDark,
                    onClick = { viewModel.openAppBatterySettings(audit.packageName) },
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(audit.appName, style = SuperTextStyles.BodyMedium, color = colors.inkPrimary)
                        LtrIsolatedText(audit.accessTypes.joinToString(" · "))
                    }
                }
            }
        }

        item {
            SystemShortcutsSection(onOpenAction = viewModel::openSettingsAction)
        }
    }
}
