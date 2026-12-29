package com.superandroid.app.shell

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.superandroid.core.data.prefs.PreferencesRepository
import com.superandroid.core.data.prefs.UserPreferences
import com.superandroid.core.designsystem.R
import com.superandroid.core.designsystem.components.CompactGlassTopBar
import com.superandroid.core.designsystem.components.FloatingCapsuleDock
import com.superandroid.core.designsystem.components.LiquidGlassSidebar
import com.superandroid.core.designsystem.haptics.LocalHapticEngine
import com.superandroid.core.designsystem.haptics.rememberHapticEngine
import com.superandroid.core.designsystem.theme.LocalSuperColors
import com.superandroid.core.designsystem.theme.SuperTheme
import com.superandroid.core.domain.model.PrivilegeTier
import com.superandroid.core.domain.model.SuperMode
import com.superandroid.core.liquidglass.LivingNebulaBackground
import com.superandroid.core.liquidglass.LocalDeviceTilt
import com.superandroid.core.liquidglass.LocalLiquidGlassEnvironment
import com.superandroid.core.privilege.PrivilegeCoordinator
import com.superandroid.feature.apps.AppsScreen
import com.superandroid.feature.health.HealthScreen
import com.superandroid.feature.settings.SettingsScreen
import com.superandroid.feature.smartclean.SmartCleanScreen
import com.superandroid.feature.storage.StorageLensScreen

/**
 * Root declarative shell separating theme, ambient nebula backdrop, adaptive navigation chrome,
 * back handling, and mode routing from [com.superandroid.app.MainActivity].
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun SuperAppShell(
    prefsRepo: PreferencesRepository,
    privilegeCoordinator: PrivilegeCoordinator,
    isExpanded: Boolean,
) {
    val prefs by prefsRepo.preferences.collectAsStateWithLifecycle(initialValue = UserPreferences())
    val privilegeStatus by privilegeCoordinator.status.collectAsStateWithLifecycle()

    var activeMode by rememberSaveable { mutableStateOf(SuperMode.SMART_CLEAN) }
    var showSettings by rememberSaveable { mutableStateOf(false) }

    BackHandler(enabled = showSettings) {
        showSettings = false
    }

    val haptics = rememberHapticEngine(enabled = prefs.hapticsEnabled)

    SuperTheme(
        themeMode = prefs.themeMode,
        activeMode = activeMode,
        glassTier = prefs.glassTier,
        highContrastManual = prefs.highContrastManual,
        materialYouHarmony = prefs.materialYouHarmony,
    ) {
        CompositionLocalProvider(LocalHapticEngine provides haptics) {
            val colors = LocalSuperColors.current
            val env = LocalLiquidGlassEnvironment.current
            val tilt = LocalDeviceTilt.current
            val (accentA, accentB) = colors.accentPair(activeMode)

            Box(modifier = Modifier.fillMaxSize()) {
                LivingNebulaBackground(
                    baseColor = colors.voidBase,
                    accentStart = accentA,
                    accentEnd = accentB,
                    isDarkTheme = colors.isDark,
                    environment = env,
                    tilt = tilt,
                )

                SharedTransitionLayout(modifier = Modifier.fillMaxSize()) {
                    if (isExpanded) {
                        ExpandedAppScaffold(
                            activeMode = activeMode,
                            showSettings = showSettings,
                            privilegeTier = privilegeStatus.activeTier,
                            onSelectMode = { mode ->
                                showSettings = false
                                activeMode = mode
                            },
                            onOpenSettings = { showSettings = true },
                            onCloseSettings = { showSettings = false },
                        )
                    } else {
                        CompactAppScaffold(
                            activeMode = activeMode,
                            showSettings = showSettings,
                            privilegeTier = privilegeStatus.activeTier,
                            onSelectMode = { activeMode = it },
                            onOpenSettings = { showSettings = true },
                            onCloseSettings = { showSettings = false },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ExpandedAppScaffold(
    activeMode: SuperMode,
    showSettings: Boolean,
    privilegeTier: PrivilegeTier,
    onSelectMode: (SuperMode) -> Unit,
    onOpenSettings: () -> Unit,
    onCloseSettings: () -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing),
    ) {
        LiquidGlassSidebar(
            activeMode = activeMode,
            privilegeTier = privilegeTier,
            onSelectMode = onSelectMode,
            onOpenSettings = onOpenSettings,
        )
        Box(modifier = Modifier.weight(1f).fillMaxSize()) {
            ModeContent(
                activeMode = activeMode,
                showSettings = showSettings,
                contentPadding = PaddingValues(top = 12.dp, bottom = 20.dp),
                onCloseSettings = onCloseSettings,
            )
        }
    }
}

@Composable
private fun CompactAppScaffold(
    activeMode: SuperMode,
    showSettings: Boolean,
    privilegeTier: PrivilegeTier,
    onSelectMode: (SuperMode) -> Unit,
    onOpenSettings: () -> Unit,
    onCloseSettings: () -> Unit,
) {
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val compactContentPadding =
        PaddingValues(
            top = if (showSettings) statusTop + 8.dp else statusTop + 66.dp,
            bottom = if (showSettings) navBottom + 16.dp else navBottom + 108.dp,
        )

    Box(modifier = Modifier.fillMaxSize()) {
        ModeContent(
            activeMode = activeMode,
            showSettings = showSettings,
            contentPadding = compactContentPadding,
            onCloseSettings = onCloseSettings,
        )
        if (!showSettings) {
            CompactGlassTopBar(
                eyebrow = modeTitle(activeMode),
                privilegeTier = privilegeTier,
                onOpenSettings = onOpenSettings,
                modifier =
                    Modifier
                        .align(Alignment.TopCenter)
                        .windowInsetsPadding(WindowInsets.statusBars),
            )
            FloatingCapsuleDock(
                activeMode = activeMode,
                onSelectMode = onSelectMode,
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }
    }
}

@Composable
private fun ModeContent(
    activeMode: SuperMode,
    showSettings: Boolean,
    contentPadding: PaddingValues,
    onCloseSettings: () -> Unit,
) {
    AnimatedContent(
        targetState = if (showSettings) SETTINGS_ROUTE else activeMode.name,
        transitionSpec = { fadeIn(tween(240)) togetherWith fadeOut(tween(180)) },
        label = "modeSwitch",
    ) { target ->
        when (target) {
            SETTINGS_ROUTE -> SettingsScreen(contentPadding = contentPadding, onBack = onCloseSettings)
            SuperMode.SMART_CLEAN.name -> SmartCleanScreen(contentPadding = contentPadding)
            SuperMode.APPS.name -> AppsScreen(contentPadding = contentPadding)
            SuperMode.STORAGE_LENS.name -> StorageLensScreen(contentPadding = contentPadding)
            SuperMode.HEALTH.name -> HealthScreen(contentPadding = contentPadding)
        }
    }
}

@Composable
private fun modeTitle(mode: SuperMode): String =
    stringResource(
        when (mode) {
            SuperMode.SMART_CLEAN -> R.string.mode_smart_clean
            SuperMode.APPS -> R.string.mode_apps
            SuperMode.STORAGE_LENS -> R.string.mode_storage_lens
            SuperMode.HEALTH -> R.string.mode_health
        },
    )

private const val SETTINGS_ROUTE = "settings"
