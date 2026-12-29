package com.superandroid.feature.smartclean

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.RestoreFromTrash
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Switch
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.superandroid.core.designsystem.R
import com.superandroid.core.designsystem.components.GlowingCircularCta
import com.superandroid.core.designsystem.components.InlineCoralConfirmationBar
import com.superandroid.core.designsystem.components.LtrIsolatedText
import com.superandroid.core.designsystem.components.MediaPreviewDialog
import com.superandroid.core.designsystem.components.MediaThumbnail
import com.superandroid.core.designsystem.components.OrbitalDualRingScanner
import com.superandroid.core.designsystem.components.SafetyBadge
import com.superandroid.core.designsystem.components.TelemetryGlassRing
import com.superandroid.core.designsystem.haptics.LocalHapticEngine
import com.superandroid.core.designsystem.theme.LocalSuperColors
import com.superandroid.core.designsystem.theme.SuperTextStyles
import com.superandroid.core.domain.model.ByteFormatter
import com.superandroid.core.domain.model.CleanCandidate
import com.superandroid.core.domain.model.CleanCategory
import com.superandroid.core.domain.model.DeleteMode
import com.superandroid.core.domain.model.QuarantineItem
import com.superandroid.core.domain.model.RestoreConflictPolicy
import com.superandroid.core.domain.model.SafetyTag
import com.superandroid.core.domain.model.SuperMode
import com.superandroid.core.liquidglass.GlassElevation
import com.superandroid.core.liquidglass.LiquidGlassOrbSurface
import com.superandroid.core.liquidglass.LiquidGlassSurface
import com.superandroid.core.liquidglass.PurgeWaveOverlay
import kotlinx.coroutines.delay
import java.io.File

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
                is SmartCleanEffect.ShowMessage -> Toast.makeText(context, effect.text, Toast.LENGTH_SHORT).show()
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        AnimatedContent(
            targetState = state.phase,
            transitionSpec = { fadeIn(tween(260)) togetherWith fadeOut(tween(200)) },
            label = "smartCleanPhase",
            modifier = Modifier.fillMaxSize(),
        ) { phase ->
            when (phase) {
                SmartCleanPhase.HERO ->
                    HeroLanding(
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
                        modifier =
                            Modifier
                                .fillMaxSize()
                                .padding(contentPadding),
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
                SmartCleanPhase.RESULTS ->
                    ResultsWorkspace(
                        state = state,
                        accentA = accentA,
                        accentB = accentB,
                        contentPadding = contentPadding,
                        onToggleCategory = viewModel::toggleCategoryExpanded,
                        onToggleCandidate = viewModel::toggleCandidate,
                        onPreviewCandidate = { previewCandidate = it },
                        onRequestClean = viewModel::requestCleanConfirmation,
                        onRescan = viewModel::startScan,
                    )
                SmartCleanPhase.CLEANING -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            CircularProgressIndicator(color = accentA)
                            Text(stringResource(R.string.action_clean), style = SuperTextStyles.Heading, color = colors.inkPrimary)
                        }
                    }
                }
                SmartCleanPhase.COMPLETED ->
                    CompletedSummary(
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

        // Inline coral confirmation overlay.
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

        PurgeWaveOverlay(progress = waveProgress, accentColor = colors.successEmerald)
    }

    if (state.showPermissionRationale) {
        AlertDialog(
            onDismissRequest = viewModel::dismissPermissionRationale,
            title = { Text(stringResource(R.string.sc_permission_title)) },
            text = { Text(stringResource(R.string.sc_permission_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.dismissPermissionRationale()
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                            val intent =
                                Intent(
                                    Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                                    Uri.parse("package:${context.packageName}"),
                                )
                            runCatching { context.startActivity(intent) }
                        }
                    },
                ) { Text(stringResource(R.string.action_grant)) }
            },
            dismissButton = {
                TextButton(onClick = viewModel::dismissPermissionRationale) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }

    if (state.showVaultSheet) {
        QuarantineVaultDialog(
            items = state.vaultItems,
            onPreview = { previewVaultItem = it },
            onRestore = { viewModel.restoreVaultItem(it) },
            onDeleteNow = viewModel::deleteVaultItemNow,
            onEmptyVault = viewModel::emptyVault,
            onDismiss = { viewModel.toggleVaultSheet(false) },
        )
    }

    previewCandidate?.let { cand ->
        val isDir = cand.category == CleanCategory.EMPTY_FOLDERS || cand.category == CleanCategory.ORPHAN_CORPSES
        val actionLabel =
            stringResource(if (cand.isSelected) R.string.action_keep_file else R.string.action_select_clean)
        MediaPreviewDialog(
            path = cand.path,
            displayName = cand.displayName,
            sizeBytes = cand.sizeBytes,
            isDirectory = isDir,
            primaryActionLabel = actionLabel,
            primaryActionIsDanger = !cand.isSelected,
            onPrimaryAction = {
                viewModel.toggleCandidate(cand.id)
                previewCandidate = null
            },
            onDismiss = { previewCandidate = null },
        )
    }

    previewVaultItem?.let { vaultItem ->
        MediaPreviewDialog(
            path = vaultItem.vaultPath,
            displayName = vaultItem.displayName,
            sizeBytes = vaultItem.sizeBytes,
            isDirectory = File(vaultItem.vaultPath).isDirectory,
            primaryActionLabel = stringResource(R.string.action_restore),
            primaryActionIsDanger = false,
            onPrimaryAction = {
                viewModel.restoreVaultItem(vaultItem)
                previewVaultItem = null
            },
            onDismiss = { previewVaultItem = null },
        )
    }

    state.restoreConflictItem?.let { item ->
        AlertDialog(
            onDismissRequest = viewModel::dismissRestoreConflict,
            title = { Text(stringResource(R.string.sc_restore_conflict_title)) },
            text = { LtrIsolatedText(item.originalPath, maxLines = 3) },
            confirmButton = {
                TextButton(onClick = { viewModel.restoreVaultItem(item, RestoreConflictPolicy.KEEP_BOTH_RENAME) }) {
                    Text(stringResource(R.string.sc_restore_keep_both))
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.restoreVaultItem(item, RestoreConflictPolicy.SKIP) }) {
                    Text(stringResource(R.string.sc_restore_skip))
                }
            },
        )
    }

    if (state.showFailureInspector) {
        val outcome = state.lastOutcome
        AlertDialog(
            onDismissRequest = { viewModel.toggleFailureInspector(false) },
            title = { Text(stringResource(R.string.sc_failure_inspector_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (outcome != null) {
                        Text(
                            stringResource(
                                R.string.sc_outcome_counts,
                                outcome.succeededCount,
                                outcome.skippedCount,
                                outcome.failedCount,
                            ),
                        )
                        outcome.failures.take(15).forEach { fail ->
                            LtrIsolatedText("${fail.target} — ${fail.reason}", maxLines = 2)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { viewModel.toggleFailureInspector(false) }) {
                    Text(stringResource(R.string.action_done))
                }
            },
        )
    }
}

@Composable
private fun HeroLanding(
    state: SmartCleanUiState,
    accentA: androidx.compose.ui.graphics.Color,
    accentB: androidx.compose.ui.graphics.Color,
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

@Composable
private fun ResultsWorkspace(
    state: SmartCleanUiState,
    accentA: androidx.compose.ui.graphics.Color,
    accentB: androidx.compose.ui.graphics.Color,
    contentPadding: PaddingValues,
    onToggleCategory: (CleanCategory) -> Unit,
    onToggleCandidate: (String) -> Unit,
    onPreviewCandidate: (CleanCandidate) -> Unit,
    onRequestClean: () -> Unit,
    onRescan: () -> Unit,
) {
    val colors = LocalSuperColors.current
    if (state.candidates.isEmpty()) {
        Box(
            modifier = Modifier.fillMaxSize().padding(contentPadding).padding(24.dp),
            contentAlignment = Alignment.Center,
        ) {
            LiquidGlassSurface(elevation = GlassElevation.Card, isDarkTheme = colors.isDark) {
                Column(
                    modifier = Modifier.padding(28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        tint = colors.successEmerald,
                        modifier = Modifier.size(48.dp),
                    )
                    Text(stringResource(R.string.sc_all_clean_title), style = SuperTextStyles.Title, color = colors.inkPrimary)
                    Text(
                        stringResource(R.string.sc_all_clean_body),
                        style = SuperTextStyles.Body,
                        color = colors.inkMuted,
                        textAlign = TextAlign.Center,
                    )
                    TextButton(onClick = onRescan) { Text(stringResource(R.string.action_scan)) }
                }
            }
        }
        return
    }

    val grouped = state.candidates.groupBy { it.category }

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding =
                PaddingValues(
                    top = contentPadding.calculateTopPadding() + 8.dp,
                    bottom = contentPadding.calculateBottomPadding() + 92.dp,
                    start = 16.dp,
                    end = 16.dp,
                ),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (state.restrictedPathsCount > 0) {
                item {
                    LiquidGlassSurface(elevation = GlassElevation.Card, isDarkTheme = colors.isDark, accentColor = colors.warningAmber) {
                        Text(
                            text = stringResource(R.string.sc_partial_warning, state.restrictedPathsCount),
                            style = SuperTextStyles.Micro,
                            color = colors.warningAmber,
                            modifier = Modifier.padding(14.dp),
                        )
                    }
                }
            }
            items(grouped.entries.toList(), key = { it.key.name }) { (category, list) ->
                val isExpanded = category in state.expandedCategories
                val totalBytes = list.sumOf { it.sizeBytes }
                val safetyTag = if (list.all { it.safetyTag == SafetyTag.SAFE }) SafetyTag.SAFE else SafetyTag.REVIEW

                LiquidGlassSurface(
                    modifier = Modifier.fillMaxWidth().animateItem(),
                    elevation = GlassElevation.Card,
                    isDarkTheme = colors.isDark,
                    cornerRadius = 18.dp,
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .clickable { onToggleCategory(category) }
                                    .padding(horizontal = 14.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = accentA, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(categoryTitle(category), style = SuperTextStyles.Heading, color = colors.inkPrimary)
                                Text(
                                    text = "${list.count { it.isSelected }} / ${list.size}",
                                    style = SuperTextStyles.Micro,
                                    color = colors.inkMuted,
                                )
                            }
                            SafetyBadge(tag = safetyTag)
                            Spacer(modifier = Modifier.width(8.dp))
                            LtrIsolatedText(
                                text = ByteFormatter.format(totalBytes),
                                style = SuperTextStyles.BodyMedium.copy(fontFeatureSettings = SuperTextStyles.TabularFeature),
                                color = colors.inkPrimary,
                            )
                            Icon(
                                imageVector = if (isExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                contentDescription = null,
                                tint = colors.inkMuted,
                            )
                        }
                        if (isExpanded) {
                            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)) {
                                list.take(50).forEach { candidate ->
                                    CandidateRow(
                                        candidate = candidate,
                                        onToggle = { onToggleCandidate(candidate.id) },
                                        onPreview = { onPreviewCandidate(candidate) },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Floating selection summary + Clean trigger bar.
        if (state.pendingConfirmationPlan == null) {
            LiquidGlassSurface(
                modifier =
                    Modifier
                        .align(Alignment.BottomCenter)
                        .padding(contentPadding)
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                        .fillMaxWidth(),
                elevation = GlassElevation.Bar,
                isDarkTheme = colors.isDark,
                accentColor = accentA,
                cornerRadius = 24.dp,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text =
                                stringResource(
                                    R.string.sc_selected_summary,
                                    state.selectedCandidates.size,
                                    ByteFormatter.format(state.selectedTotalBytes),
                                ),
                            style = SuperTextStyles.BodyMedium.copy(fontFeatureSettings = SuperTextStyles.TabularFeature),
                            color = colors.inkPrimary,
                        )
                    }
                    Box(
                        modifier =
                            Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(if (state.selectedCandidates.isNotEmpty()) accentB else colors.inkSubtle)
                                .clickable(enabled = state.selectedCandidates.isNotEmpty(), onClick = onRequestClean)
                                .padding(horizontal = 22.dp, vertical = 10.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.action_clean),
                            style = SuperTextStyles.BodyMedium.copy(fontWeight = FontWeight.Bold),
                            color = androidx.compose.ui.graphics.Color.White,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CandidateRow(
    candidate: CleanCandidate,
    onToggle: () -> Unit,
    onPreview: () -> Unit,
) {
    val colors = LocalSuperColors.current
    val canPreview = candidate.category != CleanCategory.APP_CACHES
    val isDir = candidate.category == CleanCategory.EMPTY_FOLDERS || candidate.category == CleanCategory.ORPHAN_CORPSES
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .clickable(onClick = onToggle)
                .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked = candidate.isSelected, onCheckedChange = { onToggle() })
        if (canPreview) {
            MediaThumbnail(
                path = candidate.path,
                isDirectory = isDir,
                size = 40.dp,
                modifier = Modifier.clickable(onClick = onPreview),
            )
            Spacer(modifier = Modifier.width(10.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = candidate.displayName,
                style = SuperTextStyles.Body,
                color = colors.inkPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            LtrIsolatedText(
                text = candidate.detailHint.ifEmpty { candidate.path },
                style = SuperTextStyles.Micro,
                color = colors.inkSubtle,
                maxLines = 1,
            )
        }
        Spacer(modifier = Modifier.width(6.dp))
        LtrIsolatedText(
            text = ByteFormatter.format(candidate.sizeBytes),
            style = SuperTextStyles.Micro.copy(fontWeight = FontWeight.Bold, fontFeatureSettings = SuperTextStyles.TabularFeature),
            color = colors.inkMuted,
        )
        if (canPreview) {
            IconButton(
                onClick = onPreview,
                modifier = Modifier.size(34.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Visibility,
                    contentDescription = stringResource(R.string.action_preview),
                    tint = colors.inkMuted,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

@Composable
private fun CompletedSummary(
    state: SmartCleanUiState,
    accentA: androidx.compose.ui.graphics.Color,
    contentPadding: PaddingValues,
    onInspectFailures: () -> Unit,
    onDone: () -> Unit,
) {
    val colors = LocalSuperColors.current
    val outcome = state.lastOutcome
    val freedDisplay by animateFloatAsState(
        targetValue = (outcome?.freedBytes ?: 0L).toFloat(),
        animationSpec = tween(700),
        label = "freedBytes",
    )

    Box(
        modifier = Modifier.fillMaxSize().padding(contentPadding).padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        LiquidGlassSurface(elevation = GlassElevation.Card, isDarkTheme = colors.isDark, accentColor = colors.successEmerald) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = colors.successEmerald, modifier = Modifier.size(54.dp))
                Text(
                    text = stringResource(R.string.sc_freed_summary, ByteFormatter.format(freedDisplay.toLong())),
                    style = SuperTextStyles.Hero.copy(fontFeatureSettings = SuperTextStyles.TabularFeature),
                    color = colors.inkPrimary,
                    textAlign = TextAlign.Center,
                )
                if (outcome != null) {
                    Text(
                        text =
                            stringResource(
                                R.string.sc_outcome_counts,
                                outcome.succeededCount,
                                outcome.skippedCount,
                                outcome.failedCount,
                            ),
                        style = SuperTextStyles.Body,
                        color = colors.inkMuted,
                    )
                    if (outcome.failures.isNotEmpty()) {
                        TextButton(onClick = onInspectFailures) {
                            Text(stringResource(R.string.sc_failure_inspector_title))
                        }
                    }
                }
                Box(
                    modifier =
                        Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(accentA)
                            .clickable(onClick = onDone)
                            .padding(horizontal = 28.dp, vertical = 12.dp),
                ) {
                    Text(
                        stringResource(R.string.action_done),
                        color = androidx.compose.ui.graphics.Color.White,
                        style = SuperTextStyles.BodyMedium,
                    )
                }
            }
        }
    }
}

@Composable
private fun QuarantineVaultDialog(
    items: List<QuarantineItem>,
    onPreview: (QuarantineItem) -> Unit,
    onRestore: (QuarantineItem) -> Unit,
    onDeleteNow: (QuarantineItem) -> Unit,
    onEmptyVault: () -> Unit,
    onDismiss: () -> Unit,
) {
    val now = System.currentTimeMillis()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.sc_quarantine_vault)) },
        text = {
            if (items.isEmpty()) {
                Text(stringResource(R.string.sc_vault_empty))
            } else {
                LazyColumn(modifier = Modifier.height(280.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(items, key = { it.id }) { item ->
                        Row(
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { onPreview(item) }
                                    .padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            MediaThumbnail(
                                path = item.vaultPath,
                                isDirectory = File(item.vaultPath).isDirectory,
                                size = 38.dp,
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(item.displayName, style = SuperTextStyles.BodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    "${ByteFormatter.format(
                                        item.sizeBytes,
                                    )} · ${stringResource(R.string.sc_vault_days_left, item.daysRemaining(now))}",
                                    style = SuperTextStyles.Micro,
                                )
                            }
                            TextButton(onClick = { onRestore(item) }) {
                                Icon(Icons.Rounded.RestoreFromTrash, contentDescription = stringResource(R.string.action_restore))
                            }
                            TextButton(onClick = { onDeleteNow(item) }) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = stringResource(R.string.action_delete_now))
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_done)) }
        },
        dismissButton = {
            if (items.isNotEmpty()) {
                TextButton(onClick = onEmptyVault) { Text(stringResource(R.string.action_empty_vault)) }
            }
        },
    )
}

@Composable
private fun categoryTitle(category: CleanCategory): String =
    stringResource(
        when (category) {
            CleanCategory.APP_CACHES -> R.string.sc_cat_app_caches
            CleanCategory.LOGS_AND_TEMP -> R.string.sc_cat_logs_temp
            CleanCategory.THUMBNAILS -> R.string.sc_cat_thumbnails
            CleanCategory.EMPTY_FOLDERS -> R.string.sc_cat_empty_dirs
            CleanCategory.ORPHAN_CORPSES -> R.string.sc_cat_corpses
            CleanCategory.MESSENGER_CACHE -> R.string.sc_cat_messenger_cache
            CleanCategory.MESSENGER_MEDIA -> R.string.sc_cat_messenger_media
            CleanCategory.OBSOLETE_APKS -> R.string.sc_cat_obsolete_apks
            CleanCategory.EXACT_DUPLICATES -> R.string.sc_cat_duplicates
            CleanCategory.NEAR_DUPLICATE_PHOTOS -> R.string.sc_cat_near_duplicates
            CleanCategory.DUPLICATE_ARCHIVES -> R.string.sc_cat_archives
            CleanCategory.LARGE_OLD_FILES -> R.string.sc_cat_large_old
        },
    )
