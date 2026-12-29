package com.superandroid.feature.settings.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.superandroid.core.designsystem.R
import com.superandroid.core.designsystem.theme.LocalSuperColors
import com.superandroid.core.designsystem.theme.SuperTextStyles
import com.superandroid.core.domain.model.ThemeMode
import com.superandroid.core.liquidglass.GlassElevation
import com.superandroid.core.liquidglass.GlassTier
import com.superandroid.core.liquidglass.LiquidGlassSurface

@Composable
internal fun SettingsCard(
    title: String,
    content: @Composable () -> Unit,
) {
    val colors = LocalSuperColors.current
    LiquidGlassSurface(
        modifier = Modifier.fillMaxWidth(),
        elevation = GlassElevation.Card,
        isDarkTheme = colors.isDark,
        cornerRadius = 20.dp,
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(title, style = SuperTextStyles.Heading, color = colors.inkPrimary)
            content()
        }
    }
}

@Composable
internal fun ToggleRow(
    label: String,
    checked: Boolean,
    onToggle: (Boolean) -> Unit,
) {
    val colors = LocalSuperColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(label, style = SuperTextStyles.Body, color = colors.inkPrimary, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onToggle)
    }
}

@Composable
internal fun ChoicePill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val colors = LocalSuperColors.current
    LiquidGlassSurface(
        elevation = GlassElevation.Pill,
        isDarkTheme = colors.isDark,
        tintColor = if (selected) colors.smartCleanA.copy(alpha = 0.36f) else null,
        onClick = onClick,
    ) {
        Text(
            text = label,
            style = SuperTextStyles.Micro.copy(fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium),
            color = colors.inkPrimary,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
        )
    }
}

@Composable
internal fun themeModeLabel(mode: ThemeMode): String =
    stringResource(
        when (mode) {
            ThemeMode.DARK_OBSIDIAN -> R.string.settings_theme_dark
            ThemeMode.LIGHT_PORCELAIN -> R.string.settings_theme_light
            ThemeMode.SYSTEM -> R.string.settings_theme_system
        },
    )

@Composable
internal fun glassTierLabel(tier: GlassTier): String =
    stringResource(
        when (tier) {
            GlassTier.AUTO -> R.string.settings_tier_auto
            GlassTier.ULTRA_LIQUID -> R.string.settings_tier_ultra
            GlassTier.BALANCED_BLUR -> R.string.settings_tier_balanced
            GlassTier.CLASSIC_FROST -> R.string.settings_tier_classic
            GlassTier.BATTERY_SAVER -> R.string.settings_tier_battery
        },
    )
