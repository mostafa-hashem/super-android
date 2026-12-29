package com.superandroid.feature.health.ui

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.superandroid.core.designsystem.R
import com.superandroid.core.designsystem.components.LtrIsolatedText
import com.superandroid.core.designsystem.components.TelemetryGlassRing
import com.superandroid.core.designsystem.theme.LocalSuperColors
import com.superandroid.core.designsystem.theme.SuperTextStyles
import com.superandroid.core.domain.model.BatteryTelemetry
import com.superandroid.core.domain.model.HealthDiagnosticItem
import com.superandroid.core.domain.model.HealthSeverity
import com.superandroid.core.liquidglass.GlassElevation
import com.superandroid.core.liquidglass.LiquidGlassSurface

@Composable
internal fun BatteryHealthSection(
    battery: BatteryTelemetry,
    securityPatch: String,
    accentA: Color,
    accentB: Color,
) {
    val colors = LocalSuperColors.current
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        TelemetryGlassRing(
            label = stringResource(R.string.sc_metric_battery),
            value = "${battery.temperatureCelsius}°C",
            subtitle = "${battery.voltageMv} mV",
            progress = battery.percent / 100f,
            accentColor = accentB,
            modifier = Modifier.weight(1f),
        )
        LiquidGlassSurface(
            modifier = Modifier.weight(1f),
            elevation = GlassElevation.Card,
            isDarkTheme = colors.isDark,
            accentColor = accentA,
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Icon(Icons.Rounded.BatteryChargingFull, contentDescription = null, tint = accentA, modifier = Modifier.size(20.dp))
                Text(battery.healthStatus, style = SuperTextStyles.Heading, color = colors.inkPrimary)
                LtrIsolatedText("${"%.2f".format(battery.estimatedWatts)} W")
                battery.cycleCount?.let {
                    Text(stringResource(R.string.health_cycles_label, it), style = SuperTextStyles.Micro, color = colors.inkMuted)
                }
                if (securityPatch.isNotEmpty()) {
                    LtrIsolatedText(stringResource(R.string.health_patch_label, securityPatch))
                }
            }
        }
    }
}

@Composable
internal fun DiagnosticItemCard(
    item: HealthDiagnosticItem,
    onOpenAction: (String) -> Unit,
) {
    val colors = LocalSuperColors.current
    val (icon, tint) =
        when (item.severity) {
            HealthSeverity.HEALTHY -> Icons.Rounded.CheckCircle to colors.successEmerald
            HealthSeverity.INFO -> Icons.Rounded.Info to colors.infoSky
            HealthSeverity.WARNING -> Icons.Rounded.WarningAmber to colors.warningAmber
            HealthSeverity.CRITICAL -> Icons.Rounded.WarningAmber to colors.dangerCoral
        }
    LiquidGlassSurface(
        modifier = Modifier.fillMaxWidth(),
        elevation = GlassElevation.Card,
        isDarkTheme = colors.isDark,
        accentColor = tint,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    item.title,
                    style = SuperTextStyles.BodyMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = colors.inkPrimary,
                )
                Text(item.summary, style = SuperTextStyles.Micro, color = colors.inkMuted)
                item.deepLinkAction?.let { action ->
                    TextButton(onClick = { onOpenAction(action) }) {
                        Text(stringResource(R.string.action_open))
                    }
                }
            }
        }
    }
}

@Composable
internal fun MaintenanceActionsCard(
    canCompileArt: Boolean,
    canRunFstrim: Boolean,
    isActionRunning: Boolean,
    onReindex: () -> Unit,
    onOptimizeArt: () -> Unit,
    onRunFstrim: () -> Unit,
) {
    val colors = LocalSuperColors.current
    LiquidGlassSurface(modifier = Modifier.fillMaxWidth(), elevation = GlassElevation.Card, isDarkTheme = colors.isDark) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.health_sec_art), style = SuperTextStyles.Heading, color = colors.inkPrimary)
            Text(stringResource(R.string.health_art_notice), style = SuperTextStyles.Micro, color = colors.inkMuted)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = onReindex, enabled = !isActionRunning) {
                    Text(stringResource(R.string.health_action_reindex))
                }
                TextButton(onClick = onOptimizeArt, enabled = canCompileArt && !isActionRunning) {
                    Text(stringResource(R.string.health_action_optimize_art))
                }
                TextButton(onClick = onRunFstrim, enabled = canRunFstrim && !isActionRunning) {
                    Text(stringResource(R.string.health_action_fstrim))
                }
            }
        }
    }
}

@Composable
internal fun SystemShortcutsSection(onOpenAction: (String) -> Unit) {
    val colors = LocalSuperColors.current
    val shortcuts =
        listOf(
            R.string.health_shortcut_storage to Settings.ACTION_INTERNAL_STORAGE_SETTINGS,
            R.string.health_shortcut_battery to Intent.ACTION_POWER_USAGE_SUMMARY,
            R.string.health_shortcut_security to Settings.ACTION_SECURITY_SETTINGS,
            R.string.health_shortcut_dns to Settings.ACTION_WIRELESS_SETTINGS,
        )

    Text(stringResource(R.string.health_sec_shortcuts), style = SuperTextStyles.Heading, color = colors.inkPrimary)
    Spacer(modifier = Modifier.height(6.dp))
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        shortcuts.take(2).forEach { (label, action) ->
            LiquidGlassSurface(
                modifier = Modifier.weight(1f),
                elevation = GlassElevation.Card,
                isDarkTheme = colors.isDark,
                onClick = { onOpenAction(action) },
            ) {
                Text(
                    stringResource(label),
                    style = SuperTextStyles.BodyMedium,
                    color = colors.inkPrimary,
                    modifier = Modifier.padding(14.dp),
                )
            }
        }
    }
    Spacer(modifier = Modifier.height(8.dp))
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        shortcuts.drop(2).forEach { (label, action) ->
            LiquidGlassSurface(
                modifier = Modifier.weight(1f),
                elevation = GlassElevation.Card,
                isDarkTheme = colors.isDark,
                onClick = { onOpenAction(action) },
            ) {
                Text(
                    stringResource(label),
                    style = SuperTextStyles.BodyMedium,
                    color = colors.inkPrimary,
                    modifier = Modifier.padding(14.dp),
                )
            }
        }
    }
}
