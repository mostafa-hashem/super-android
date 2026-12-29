package com.superandroid.feature.settings

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.superandroid.core.designsystem.R
import com.superandroid.core.designsystem.components.LtrIsolatedText
import com.superandroid.core.designsystem.theme.LocalSuperColors
import com.superandroid.core.designsystem.theme.SuperTextStyles
import com.superandroid.core.domain.model.AppLanguage
import com.superandroid.core.domain.model.DeleteMode
import com.superandroid.core.domain.model.PrivilegePreference
import com.superandroid.core.domain.model.ThemeMode
import com.superandroid.core.liquidglass.GlassElevation
import com.superandroid.core.liquidglass.GlassTier
import com.superandroid.core.liquidglass.LiquidGlassSurface

@Composable
fun SettingsScreen(
    contentPadding: PaddingValues,
    onBack: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val colors = LocalSuperColors.current
    val prefs = state.prefs

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding =
            PaddingValues(
                top = contentPadding.calculateTopPadding() + 6.dp,
                bottom = contentPadding.calculateBottomPadding() + 30.dp,
                start = 16.dp,
                end = 16.dp,
            ),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                IconButton(onClick = onBack) {
                    Icon(
                        Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = stringResource(R.string.action_back),
                        tint = colors.inkPrimary,
                    )
                }
                Text(stringResource(R.string.settings_title), style = SuperTextStyles.Title, color = colors.inkPrimary)
            }
        }

        // Appearance & Liquid Glass.
        item {
            SettingsCard(title = stringResource(R.string.settings_sec_appearance)) {
                Text(stringResource(R.string.settings_theme), style = SuperTextStyles.Micro, color = colors.inkMuted)
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ThemeMode.entries.forEach { mode ->
                        ChoicePill(
                            label = mode.name.replace('_', ' '),
                            selected = prefs.themeMode == mode,
                            onClick = { viewModel.setTheme(mode) },
                        )
                    }
                }
                Text(stringResource(R.string.settings_glass_tier), style = SuperTextStyles.Micro, color = colors.inkMuted)
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GlassTier.entries.forEach { tier ->
                        ChoicePill(
                            label = tier.name.replace('_', ' '),
                            selected = prefs.glassTier == tier,
                            onClick = { viewModel.setGlassTier(tier) },
                        )
                    }
                }
                ToggleRow(stringResource(R.string.settings_material_you), prefs.materialYouHarmony, viewModel::setMaterialYou)
                ToggleRow(stringResource(R.string.settings_high_contrast), prefs.highContrastManual, viewModel::setHighContrast)
            }
        }

        // Safety & Deletion.
        item {
            SettingsCard(title = stringResource(R.string.settings_sec_safety)) {
                Text(stringResource(R.string.settings_delete_mode), style = SuperTextStyles.Micro, color = colors.inkMuted)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ChoicePill(
                        label = stringResource(R.string.sc_mode_trash_vault),
                        selected = prefs.deleteMode == DeleteMode.QUARANTINE_TRASH,
                        onClick = { viewModel.setDeleteMode(DeleteMode.QUARANTINE_TRASH) },
                    )
                    ChoicePill(
                        label = stringResource(R.string.sc_mode_direct_delete),
                        selected = prefs.deleteMode == DeleteMode.DIRECT_PERMANENT,
                        onClick = { viewModel.setDeleteMode(DeleteMode.DIRECT_PERMANENT) },
                    )
                }
                if (prefs.deleteMode == DeleteMode.DIRECT_PERMANENT) {
                    Text(
                        stringResource(R.string.warning_permanent_delete),
                        style = SuperTextStyles.Micro,
                        color = colors.dangerCoral,
                    )
                }
                if (state.exclusions.isNotEmpty()) {
                    Text(stringResource(R.string.settings_whitelist), style = SuperTextStyles.Micro, color = colors.inkMuted)
                    state.exclusions.forEach { rule ->
                        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            LtrIsolatedText(rule.value, modifier = Modifier.weight(1f), maxLines = 1)
                            IconButton(onClick = { viewModel.removeExclusion(rule.id) }) {
                                Icon(
                                    Icons.Rounded.DeleteOutline,
                                    contentDescription = stringResource(R.string.action_clear),
                                    tint = colors.dangerCoral,
                                )
                            }
                        }
                    }
                }
            }
        }

        // Privilege Hub.
        item {
            SettingsCard(title = stringResource(R.string.settings_sec_privilege)) {
                val priv = state.privilegeStatus
                Text(
                    "${stringResource(R.string.settings_shizuku_status)}: ${priv.activeTier.name} (running=${priv.isShizukuRunning})",
                    style = SuperTextStyles.BodyMedium,
                    color = colors.inkPrimary,
                )
                Text(stringResource(R.string.settings_shizuku_guide), style = SuperTextStyles.Micro, color = colors.inkMuted)
                TextButton(onClick = viewModel::requestShizukuPermission) {
                    Text(stringResource(R.string.action_grant))
                }
                ToggleRow(
                    label = stringResource(R.string.settings_root_opt_in),
                    checked = prefs.privilegePreference == PrivilegePreference.ROOT_OPT_IN,
                    onToggle = viewModel::setRootOptIn,
                )
                Text(stringResource(R.string.settings_root_warning), style = SuperTextStyles.Micro, color = colors.warningAmber)
                Text(stringResource(R.string.settings_accessibility_disclosure), style = SuperTextStyles.Micro, color = colors.inkMuted)
                TextButton(onClick = viewModel::openAccessibilitySettings) {
                    Text(stringResource(R.string.settings_accessibility_helper))
                }
            }
        }

        // General.
        item {
            SettingsCard(title = stringResource(R.string.settings_sec_general)) {
                Text(stringResource(R.string.settings_language), style = SuperTextStyles.Micro, color = colors.inkMuted)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ChoicePill(stringResource(R.string.settings_lang_system), prefs.language == AppLanguage.SYSTEM) {
                        viewModel.setLanguage(AppLanguage.SYSTEM)
                    }
                    ChoicePill(stringResource(R.string.settings_lang_en), prefs.language == AppLanguage.ENGLISH) {
                        viewModel.setLanguage(AppLanguage.ENGLISH)
                    }
                    ChoicePill(stringResource(R.string.settings_lang_ar), prefs.language == AppLanguage.ARABIC) {
                        viewModel.setLanguage(AppLanguage.ARABIC)
                    }
                }
                ToggleRow(stringResource(R.string.settings_haptics), prefs.hapticsEnabled, viewModel::setHaptics)
                ToggleRow(stringResource(R.string.settings_reminder), prefs.periodicReminderEnabled, viewModel::setReminder)
                Text(stringResource(R.string.settings_about), style = SuperTextStyles.BodyMedium, color = colors.inkPrimary)
                Text(stringResource(R.string.settings_about_body), style = SuperTextStyles.Micro, color = colors.inkMuted)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    LiquidGlassSurface(
                        modifier = Modifier.weight(1f),
                        elevation = GlassElevation.Pill,
                        isDarkTheme = colors.isDark,
                        onClick = { viewModel.openExternalUrl("https://github.com/mostafa-hashem/super-android") },
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Code,
                                contentDescription = null,
                                tint = colors.inkPrimary,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = stringResource(R.string.settings_link_github),
                                style = SuperTextStyles.Micro.copy(fontWeight = FontWeight.SemiBold),
                                color = colors.inkPrimary,
                                maxLines = 1,
                            )
                        }
                    }
                    LiquidGlassSurface(
                        modifier = Modifier.weight(1f),
                        elevation = GlassElevation.Pill,
                        isDarkTheme = colors.isDark,
                        onClick = { viewModel.openExternalUrl("https://mostafa-hashem-portfolio.pages.dev/") },
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Language,
                                contentDescription = null,
                                tint = colors.inkPrimary,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = stringResource(R.string.settings_link_portfolio),
                                style = SuperTextStyles.Micro.copy(fontWeight = FontWeight.SemiBold),
                                color = colors.inkPrimary,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsCard(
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
private fun ToggleRow(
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
private fun ChoicePill(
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
