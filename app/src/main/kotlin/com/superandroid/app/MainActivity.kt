package com.superandroid.app

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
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
import androidx.compose.material3.windowsizeclass.ExperimentalMaterial3WindowSizeClassApi
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.material3.windowsizeclass.calculateWindowSizeClass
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
import com.superandroid.core.designsystem.components.CompactGlassTopBar
import com.superandroid.core.designsystem.components.FloatingCapsuleDock
import com.superandroid.core.designsystem.components.LiquidGlassSidebar
import com.superandroid.core.designsystem.haptics.LocalHapticEngine
import com.superandroid.core.designsystem.haptics.rememberHapticEngine
import com.superandroid.core.designsystem.theme.LocalSuperColors
import com.superandroid.core.designsystem.theme.SuperTheme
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
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : AppCompatActivity() {
    @Inject
    lateinit var prefsRepo: PreferencesRepository

    @Inject
    lateinit var privilegeCoordinator: PrivilegeCoordinator

    @OptIn(ExperimentalMaterial3WindowSizeClassApi::class, ExperimentalSharedTransitionApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        setContent {
            val prefs by prefsRepo.preferences.collectAsStateWithLifecycle(initialValue = UserPreferences())
            val privilegeStatus by privilegeCoordinator.status.collectAsStateWithLifecycle()
            val windowSizeClass = calculateWindowSizeClass(this)
            val isExpanded = windowSizeClass.widthSizeClass != WindowWidthSizeClass.Compact

            var activeMode by rememberSaveable { mutableStateOf(SuperMode.SMART_CLEAN) }
            var showSettings by rememberSaveable { mutableStateOf(false) }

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
                                Row(
                                    modifier =
                                        Modifier
                                            .fillMaxSize()
                                            .windowInsetsPadding(WindowInsets.safeDrawing),
                                ) {
                                    LiquidGlassSidebar(
                                        activeMode = activeMode,
                                        privilegeTier = privilegeStatus.activeTier,
                                        onSelectMode = { mode ->
                                            showSettings = false
                                            activeMode = mode
                                        },
                                        onOpenSettings = { showSettings = true },
                                    )
                                    Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                                        ModeContent(
                                            activeMode = activeMode,
                                            showSettings = showSettings,
                                            contentPadding = PaddingValues(top = 12.dp, bottom = 20.dp),
                                            onCloseSettings = { showSettings = false },
                                        )
                                    }
                                }
                            } else {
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
                                        onCloseSettings = { showSettings = false },
                                    )
                                    if (!showSettings) {
                                        CompactGlassTopBar(
                                            eyebrow = modeTitle(activeMode),
                                            privilegeTier = privilegeStatus.activeTier,
                                            onOpenSettings = { showSettings = true },
                                            modifier =
                                                Modifier
                                                    .align(Alignment.TopCenter)
                                                    .windowInsetsPadding(WindowInsets.statusBars),
                                        )
                                        FloatingCapsuleDock(
                                            activeMode = activeMode,
                                            onSelectMode = { activeMode = it },
                                            modifier = Modifier.align(Alignment.BottomCenter),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@androidx.compose.runtime.Composable
private fun ModeContent(
    activeMode: SuperMode,
    showSettings: Boolean,
    contentPadding: PaddingValues,
    onCloseSettings: () -> Unit,
) {
    AnimatedContent(
        targetState = if (showSettings) "settings" else activeMode.name,
        transitionSpec = { fadeIn(tween(240)) togetherWith fadeOut(tween(180)) },
        label = "modeSwitch",
    ) { target ->
        when (target) {
            "settings" -> SettingsScreen(contentPadding = contentPadding, onBack = onCloseSettings)
            SuperMode.SMART_CLEAN.name -> SmartCleanScreen(contentPadding = contentPadding)
            SuperMode.APPS.name -> AppsScreen(contentPadding = contentPadding)
            SuperMode.STORAGE_LENS.name -> StorageLensScreen(contentPadding = contentPadding)
            SuperMode.HEALTH.name -> HealthScreen(contentPadding = contentPadding)
        }
    }
}

@androidx.compose.runtime.Composable
private fun modeTitle(mode: SuperMode): String =
    stringResource(
        when (mode) {
            SuperMode.SMART_CLEAN -> com.superandroid.core.designsystem.R.string.mode_smart_clean
            SuperMode.APPS -> com.superandroid.core.designsystem.R.string.mode_apps
            SuperMode.STORAGE_LENS -> com.superandroid.core.designsystem.R.string.mode_storage_lens
            SuperMode.HEALTH -> com.superandroid.core.designsystem.R.string.mode_health
        },
    )
