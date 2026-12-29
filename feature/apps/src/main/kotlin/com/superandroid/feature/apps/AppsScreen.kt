package com.superandroid.feature.apps

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.superandroid.core.designsystem.R
import com.superandroid.core.designsystem.components.InlineCoralConfirmationBar
import com.superandroid.core.designsystem.components.LiquidGlassActivitySpinner
import com.superandroid.core.designsystem.theme.LocalSuperColors
import com.superandroid.core.designsystem.theme.SuperTextStyles
import com.superandroid.core.domain.model.SuperMode
import com.superandroid.core.liquidglass.GlassElevation
import com.superandroid.core.liquidglass.LiquidGlassSurface
import com.superandroid.feature.apps.ui.AppDetailDialog
import com.superandroid.feature.apps.ui.AppListCard
import com.superandroid.feature.apps.ui.AppsBatchActionBar
import com.superandroid.feature.apps.ui.AppsToolbar
import com.superandroid.feature.apps.ui.DebloatRestoreCenterDialog
import com.superandroid.feature.apps.ui.LeftoverReviewOverlay

@Composable
fun AppsScreen(
    contentPadding: PaddingValues,
    viewModel: AppsViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val colors = LocalSuperColors.current
    val (accentA, accentB) = colors.accentPair(SuperMode.APPS)
    var sortMenuExpanded by remember { mutableStateOf(false) }

    // Verify system uninstall dialog completion whenever returning to foreground.
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer =
            LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_RESUME) {
                    viewModel.verifyPendingSystemUninstall()
                }
            }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(top = contentPadding.calculateTopPadding()),
        ) {
            AppsToolbar(
                state = state,
                accentA = accentA,
                accentB = accentB,
                sortMenuExpanded = sortMenuExpanded,
                onSortMenuExpandedChange = { sortMenuExpanded = it },
                onSearchChange = viewModel::updateSearch,
                onSelectSort = viewModel::selectSort,
                onSelectFilter = viewModel::selectFilter,
                onOpenRestoreCenter = { viewModel.toggleRestoreCenter(true) },
                onToggleBatchMode = viewModel::toggleBatchMode,
            )

            state.statusBanner?.let { banner ->
                LiquidGlassSurface(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                    elevation = GlassElevation.Card,
                    isDarkTheme = colors.isDark,
                    accentColor = colors.infoSky,
                    onClick = viewModel::dismissBanner,
                ) {
                    Text(banner, style = SuperTextStyles.Micro, color = colors.inkPrimary, modifier = Modifier.padding(12.dp))
                }
            }

            if (state.isLoading) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    LiquidGlassSurface(
                        elevation = GlassElevation.Pill,
                        isDarkTheme = colors.isDark,
                        accentColor = accentA,
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            LiquidGlassActivitySpinner(accentA = accentA, accentB = accentB, size = 22.dp)
                            Text(
                                text = stringResource(R.string.apps_loading),
                                style = SuperTextStyles.BodyMedium,
                                color = colors.inkPrimary,
                            )
                        }
                    }
                }
            } else if (state.filteredApps.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(stringResource(R.string.apps_empty), style = SuperTextStyles.Body, color = colors.inkMuted)
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding =
                        PaddingValues(
                            start = 16.dp,
                            end = 16.dp,
                            top = 6.dp,
                            bottom = contentPadding.calculateBottomPadding() + 80.dp,
                        ),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(state.filteredApps, key = { it.packageName }) { app ->
                        AppListCard(
                            app = app,
                            batchMode = state.batchMode,
                            batchChecked = app.packageName in state.batchSelectedPackages,
                            onClick = {
                                if (state.batchMode) viewModel.toggleBatchSelection(app.packageName) else viewModel.openAppDetail(app)
                            },
                        )
                    }
                }
            }
        }

        if (state.batchMode && state.batchSelectedPackages.isNotEmpty()) {
            AppsBatchActionBar(
                selectedCount = state.batchSelectedPackages.size,
                progressLabel = state.batchProgressLabel,
                onUninstall = viewModel::executeBatchUninstall,
                modifier =
                    Modifier
                        .align(Alignment.BottomCenter)
                        .padding(contentPadding)
                        .padding(horizontal = 16.dp, vertical = 10.dp),
            )
        }

        // Step 1 confirmation: Uninstall app.
        state.pendingUninstallApp?.let { app ->
            Box(
                modifier =
                    Modifier
                        .align(Alignment.BottomCenter)
                        .padding(contentPadding)
                        .padding(16.dp),
            ) {
                InlineCoralConfirmationBar(
                    title = stringResource(R.string.apps_confirm_uninstall_title, app.appName),
                    subtitle = stringResource(R.string.apps_confirm_uninstall_subtitle),
                    confirmLabel = stringResource(R.string.apps_action_uninstall),
                    isPermanentDelete = false,
                    optionalCheckboxLabel = stringResource(R.string.apps_backup_first_checkbox),
                    optionalCheckboxChecked = state.backupApkBeforeUninstall,
                    onOptionalCheckboxToggle = viewModel::toggleBackupBeforeUninstall,
                    onConfirm = viewModel::confirmUninstall,
                    onCancel = viewModel::cancelUninstallConfirmation,
                )
            }
        }

        // Step 2 confirmation: Separate leftover cleanup.
        state.pendingLeftoverAppName?.let { appName ->
            Box(
                modifier =
                    Modifier
                        .align(Alignment.BottomCenter)
                        .padding(contentPadding)
                        .padding(16.dp),
            ) {
                LeftoverReviewOverlay(
                    appName = appName,
                    candidates = state.leftoverCandidates,
                    onToggleCandidate = viewModel::toggleLeftoverSelection,
                    onConfirm = viewModel::confirmLeftoverCleanup,
                    onDismiss = viewModel::dismissLeftovers,
                )
            }
        }
    }

    state.selectedApp?.let { app ->
        AppDetailDialog(
            app = app,
            onDismiss = { viewModel.openAppDetail(null) },
            onBackup = { viewModel.backupApk(app) },
            onClearCache = { viewModel.guidedClearCache(app.packageName) },
            onFreezeToggle = { viewModel.toggleFreeze(app) },
            onAppInfo = { viewModel.openAppInfo(app.packageName) },
            onUninstall = { viewModel.requestUninstall(app) },
        )
    }

    if (state.showRestoreCenter) {
        DebloatRestoreCenterDialog(
            records = state.debloatRecords,
            onRestore = viewModel::restoreDebloatedPackage,
            onDismiss = { viewModel.toggleRestoreCenter(false) },
        )
    }
}
