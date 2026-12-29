package com.superandroid.feature.smartclean

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.superandroid.core.designsystem.R
import com.superandroid.core.designsystem.components.InlineCoralConfirmationBar
import com.superandroid.core.designsystem.components.LiquidGlassBusyDock
import com.superandroid.core.designsystem.components.OrbitalDualRingScanner
import com.superandroid.core.designsystem.feedback.AppFeedback
import com.superandroid.core.designsystem.haptics.LocalHapticEngine
import com.superandroid.core.designsystem.theme.LocalSuperColors
import com.superandroid.core.designsystem.theme.SuperTextStyles
import com.superandroid.core.domain.model.ByteFormatter
import com.superandroid.core.domain.model.CleanCandidate
import com.superandroid.core.domain.model.DeleteMode
import com.superandroid.core.domain.model.QuarantineItem
import com.superandroid.core.domain.model.SuperMode
import com.superandroid.core.liquidglass.GlassElevation
import com.superandroid.core.liquidglass.LiquidGlassSurface
import com.superandroid.core.liquidglass.PurgeWaveOverlay
import com.superandroid.feature.smartclean.ui.SmartCleanCompletedSummary
import com.superandroid.feature.smartclean.ui.SmartCleanDialogs
import com.superandroid.feature.smartclean.ui.SmartCleanHeroSection
import com.superandroid.feature.smartclean.ui.SmartCleanResultsSection
import kotlinx.coroutines.delay

@Composable
fun SmartCleanScreen(
    contentPadding: PaddingValues,
    viewModel: SmartCleanViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val colors = LocalSuperColors.current
    val haptics = LocalHapticEngine.current
    val context = LocalContext.current
    val (accentA, accentB) = colors.accentPair(SuperMode.SMART_CLEAN)

    var waveProgress by remember { mutableFloatStateOf(0f) }
    var previewCandidate by remember { mutableStateOf<CleanCandidate?>(null) }
    var previewVaultItem by remember { mutableStateOf<QuarantineItem?>(null) }

    LaunchedEffect(state.purgeWaveTrigger) {
        if (state.purgeWaveTrigger > 0) {
            waveProgress = 0.01f
            for (i in 1..24) {
                waveProgress = i / 24f
                delay(22L)
            }
            waveProgress = 0f
        }
    }

    LaunchedEffect(Unit) {
        viewModel.effects.collect { effect ->
            when (effect) {
                SmartCleanEffect.PlayClick -> haptics?.click()
                SmartCleanEffect.PlayTick -> haptics?.tick()
                SmartCleanEffect.PlayWarning -> haptics?.warningDoublePulse()
                SmartCleanEffect.PlayCrescendo -> haptics?.crescendo()
                SmartCleanEffect.PlaySoftThud -> haptics?.softThud()
                is SmartCleanEffect.ShowMessage -> AppFeedback.showToast(context, effect.text)
            }
        }
    }

    val visualPhase = if (state.phase == SmartCleanPhase.CLEANING) SmartCleanPhase.RESULTS else state.phase
    val isCleaning = state.phase == SmartCleanPhase.CLEANING

    Box(modifier = Modifier.fillMaxSize()) {
        AnimatedContent(
            targetState = visualPhase,
            transitionSpec = { fadeIn(tween(260)) togetherWith fadeOut(tween(200)) },
            label = "smartCleanPhase",
            modifier = Modifier.fillMaxSize(),
        ) { phase ->
            when (phase) {
                SmartCleanPhase.HERO ->
                    SmartCleanHeroSection(
                        state = state,
                        accentA = accentA,
                        accentB = accentB,
                        contentPadding = contentPadding,
                        onScan = viewModel::requestScan,
                        onOpenVault = { viewModel.toggleVaultSheet(true) },
                        onToggleNearDuplicates = viewModel::toggleNearDuplicates,
                    )
                SmartCleanPhase.SCANNING -> {
                    Box(
                        modifier = Modifier.fillMaxSize().padding(contentPadding),
                        contentAlignment = Alignment.Center,
                    ) {
                        OrbitalDualRingScanner(
                            accentA = accentA,
                            accentB = accentB,
                            discoveredBytes = state.discoveredBytes,
                            currentPath = state.currentScanPath,
                            stages = state.stages,
                            stageTitleResolver = { stage ->
                                when (stage.id) {
                                    "caches" -> context.getString(R.string.sc_stage_caches)
                                    "corpses" -> context.getString(R.string.sc_stage_corpses)
                                    "messenger" -> context.getString(R.string.sc_stage_messenger)
                                    "apks" -> context.getString(R.string.sc_stage_apks)
                                    else -> context.getString(R.string.sc_stage_duplicates)
                                }
                            },
                            onCancel = viewModel::cancelScan,
                        )
                    }
                }
                SmartCleanPhase.RESULTS,
                SmartCleanPhase.CLEANING,
                ->
                    SmartCleanResultsSection(
                        state = state,
                        accentA = accentA,
                        accentB = accentB,
                        contentPadding = contentPadding,
                        isCleaning = isCleaning,
                        onToggleCategory = viewModel::toggleCategoryExpanded,
                        onToggleCandidate = viewModel::toggleCandidate,
                        onPreviewCandidate = { previewCandidate = it },
                        onRequestClean = viewModel::requestCleanConfirmation,
                        onRescan = viewModel::startScan,
                    )
                SmartCleanPhase.COMPLETED ->
                    SmartCleanCompletedSummary(
                        state = state,
                        accentA = accentA,
                        contentPadding = contentPadding,
                        onInspectFailures = { viewModel.toggleFailureInspector(true) },
                        onDone = viewModel::returnToHero,
                    )
                SmartCleanPhase.ERROR -> {
                    Box(
                        modifier = Modifier.fillMaxSize().padding(contentPadding).padding(24.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        LiquidGlassSurface(elevation = GlassElevation.Card, isDarkTheme = colors.isDark) {
                            Column(
                                modifier = Modifier.padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Text(
                                    state.errorMessage ?: stringResource(R.string.sc_scan_error_fallback),
                                    style = SuperTextStyles.Body,
                                    color = colors.dangerCoral,
                                )
                                TextButton(onClick = viewModel::startScan) {
                                    Text(stringResource(R.string.action_retry))
                                }
                            }
                        }
                    }
                }
            }
        }

        state.pendingConfirmationPlan?.let { plan ->
            Box(
                modifier =
                    Modifier
                        .align(Alignment.BottomCenter)
                        .padding(contentPadding)
                        .padding(horizontal = 16.dp, vertical = 12.dp),
            ) {
                InlineCoralConfirmationBar(
                    title = stringResource(R.string.sc_confirm_title),
                    subtitle = stringResource(R.string.sc_confirm_subtitle, plan.itemCount, ByteFormatter.format(plan.totalBytes)),
                    confirmLabel = stringResource(R.string.action_confirm),
                    isPermanentDelete = plan.deleteMode == DeleteMode.DIRECT_PERMANENT,
                    onConfirm = viewModel::executeConfirmedClean,
                    onCancel = viewModel::cancelConfirmation,
                )
            }
        }

        if (isCleaning) {
            val prog = state.cleaningProgress
            val statusTitle =
                if (prog.totalCount > 0) {
                    stringResource(
                        R.string.sc_cleaning_progress,
                        prog.processedCount,
                        prog.totalCount,
                        ByteFormatter.format(prog.freedBytes),
                    )
                } else {
                    stringResource(R.string.sc_cleaning_items)
                }
            Box(
                modifier =
                    Modifier
                        .align(Alignment.BottomCenter)
                        .padding(contentPadding)
                        .padding(horizontal = 16.dp, vertical = 12.dp),
            ) {
                LiquidGlassBusyDock(
                    statusTitle = statusTitle,
                    accentA = accentA,
                    accentB = accentB,
                    currentItem = prog.currentItem,
                    progress = if (prog.totalCount > 0) prog.processedCount.toFloat() / prog.totalCount.toFloat() else null,
                )
            }
        }

        PurgeWaveOverlay(progress = waveProgress, accentColor = colors.successEmerald)
    }

    SmartCleanDialogs(
        state = state,
        previewCandidate = previewCandidate,
        previewVaultItem = previewVaultItem,
        onDismissPermission = viewModel::dismissPermissionRationale,
        onDismissVault = { viewModel.toggleVaultSheet(false) },
        onPreviewVaultItem = { previewVaultItem = it },
        onRestoreVaultItem = viewModel::restoreVaultItem,
        onDeleteVaultItemNow = viewModel::deleteVaultItemNow,
        onEmptyVault = viewModel::emptyVault,
        onToggleCandidate = viewModel::toggleCandidate,
        onDismissPreviewCandidate = { previewCandidate = null },
        onDismissRestoreConflict = viewModel::dismissRestoreConflict,
        onDismissFailureInspector = { viewModel.toggleFailureInspector(false) },
    )
}
