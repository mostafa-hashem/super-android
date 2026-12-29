package com.superandroid.feature.apps

import android.content.ClipData
import android.content.ClipboardManager
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.superandroid.core.designsystem.R
import com.superandroid.core.designsystem.components.InlineCoralConfirmationBar
import com.superandroid.core.designsystem.components.LtrIsolatedText
import com.superandroid.core.designsystem.components.SafetyBadge
import com.superandroid.core.designsystem.theme.LocalSuperColors
import com.superandroid.core.designsystem.theme.SuperTextStyles
import com.superandroid.core.domain.model.AppInventoryItem
import com.superandroid.core.domain.model.ByteFormatter
import com.superandroid.core.domain.model.DebloatTier
import com.superandroid.core.domain.model.SafetyTag
import com.superandroid.core.domain.model.SuperMode
import com.superandroid.core.liquidglass.GlassElevation
import com.superandroid.core.liquidglass.LiquidGlassSurface
import java.io.File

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
            // Search + actions bar.
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = state.searchQuery,
                    onValueChange = viewModel::updateSearch,
                    placeholder = { Text(stringResource(R.string.apps_search_hint), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    trailingIcon = {
                        if (state.searchQuery.isNotEmpty()) {
                            IconButton(onClick = { viewModel.updateSearch("") }) {
                                Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.action_clear))
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.weight(1f),
                )
                Box {
                    LiquidGlassSurface(
                        elevation = GlassElevation.Pill,
                        isDarkTheme = colors.isDark,
                        onClick = { sortMenuExpanded = true },
                    ) {
                        Text(
                            text = stringResource(R.string.apps_sort_label),
                            style = SuperTextStyles.Micro,
                            color = colors.inkPrimary,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        )
                    }
                    DropdownMenu(expanded = sortMenuExpanded, onDismissRequest = { sortMenuExpanded = false }) {
                        AppSort.entries.forEach { sort ->
                            DropdownMenuItem(
                                text = { Text(sort.name.replace('_', ' ')) },
                                onClick = {
                                    viewModel.selectSort(sort)
                                    sortMenuExpanded = false
                                },
                            )
                        }
                    }
                }
            }

            // Filter capsule pills.
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                AppFilter.entries.forEach { filter ->
                    val active = state.activeFilter == filter
                    LiquidGlassSurface(
                        elevation = GlassElevation.Pill,
                        isDarkTheme = colors.isDark,
                        tintColor = if (active) accentA.copy(alpha = 0.35f) else null,
                        accentColor = accentA,
                        onClick = { viewModel.selectFilter(filter) },
                    ) {
                        Text(
                            text = filterLabel(filter),
                            style = SuperTextStyles.Micro.copy(fontWeight = if (active) FontWeight.Bold else FontWeight.Medium),
                            color = colors.inkPrimary,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                        )
                    }
                }
                LiquidGlassSurface(
                    elevation = GlassElevation.Pill,
                    isDarkTheme = colors.isDark,
                    onClick = { viewModel.toggleRestoreCenter(true) },
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(Icons.Rounded.Restore, contentDescription = null, tint = accentB, modifier = Modifier.size(14.dp))
                        Text(
                            text = "${stringResource(R.string.apps_debloat_restore_center)} (${state.debloatRecords.size})",
                            style = SuperTextStyles.Micro,
                            color = colors.inkPrimary,
                        )
                    }
                }
                LiquidGlassSurface(
                    elevation = GlassElevation.Pill,
                    isDarkTheme = colors.isDark,
                    onClick = viewModel::toggleBatchMode,
                ) {
                    Text(
                        text = stringResource(R.string.apps_batch_mode),
                        style = SuperTextStyles.Micro,
                        color = if (state.batchMode) accentA else colors.inkPrimary,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                    )
                }
            }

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
                    CircularProgressIndicator(color = accentA)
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
            LiquidGlassSurface(
                modifier =
                    Modifier
                        .align(Alignment.BottomCenter)
                        .padding(contentPadding)
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                        .fillMaxWidth(),
                elevation = GlassElevation.Bar,
                isDarkTheme = colors.isDark,
                accentColor = colors.dangerCoral,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = state.batchProgressLabel ?: stringResource(R.string.apps_selected_count, state.batchSelectedPackages.size),
                        style = SuperTextStyles.BodyMedium,
                        color = colors.inkPrimary,
                    )
                    TextButton(onClick = viewModel::executeBatchUninstall) {
                        Text(stringResource(R.string.apps_action_uninstall), color = colors.dangerCoral)
                    }
                }
            }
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
            val selected = state.leftoverCandidates.filter { it.isSelected }
            Box(
                modifier =
                    Modifier
                        .align(Alignment.BottomCenter)
                        .padding(contentPadding)
                        .padding(16.dp),
            ) {
                LiquidGlassSurface(elevation = GlassElevation.Sheet, isDarkTheme = colors.isDark, accentColor = colors.dangerCoral) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            stringResource(R.string.apps_confirm_leftovers_title, appName),
                            style = SuperTextStyles.Heading,
                            color = colors.inkPrimary,
                        )
                        state.leftoverCandidates.forEach { cand ->
                            Row(
                                modifier = Modifier.fillMaxWidth().clickable { viewModel.toggleLeftoverSelection(cand.path) },
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Checkbox(checked = cand.isSelected, onCheckedChange = { viewModel.toggleLeftoverSelection(cand.path) })
                                LtrIsolatedText(cand.path, modifier = Modifier.weight(1f), maxLines = 1)
                                LtrIsolatedText(ByteFormatter.format(cand.sizeBytes))
                            }
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            TextButton(onClick = viewModel::dismissLeftovers) { Text(stringResource(R.string.action_cancel)) }
                            TextButton(
                                onClick = viewModel::confirmLeftoverCleanup,
                                enabled = selected.isNotEmpty(),
                            ) { Text(stringResource(R.string.action_confirm), color = colors.dangerCoral) }
                        }
                    }
                }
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
        AlertDialog(
            onDismissRequest = { viewModel.toggleRestoreCenter(false) },
            title = { Text(stringResource(R.string.apps_debloat_restore_center)) },
            text = {
                if (state.debloatRecords.isEmpty()) {
                    Text(stringResource(R.string.apps_empty))
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        state.debloatRecords.forEach { rec ->
                            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(rec.appName, style = SuperTextStyles.BodyMedium)
                                    LtrIsolatedText(rec.packageName)
                                }
                                TextButton(onClick = { viewModel.restoreDebloatedPackage(rec) }) {
                                    Text(stringResource(R.string.action_restore))
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { viewModel.toggleRestoreCenter(false) }) { Text(stringResource(R.string.action_done)) }
            },
        )
    }
}

@Composable
private fun AppListCard(
    app: AppInventoryItem,
    batchMode: Boolean,
    batchChecked: Boolean,
    onClick: () -> Unit,
) {
    val colors = LocalSuperColors.current
    val sizePrefix = if (app.storage.isEstimated) "~" else ""
    LiquidGlassSurface(
        modifier = Modifier.fillMaxWidth(),
        elevation = GlassElevation.Card,
        isDarkTheme = colors.isDark,
        cornerRadius = 18.dp,
        onClick = onClick,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (batchMode) {
                Checkbox(
                    checked = batchChecked,
                    onCheckedChange = { onClick() },
                    enabled = !app.isHardBlocked && !app.isSystemApp,
                )
            } else {
                AppIconImage(packageName = app.packageName, size = 40.dp)
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    app.appName,
                    style = SuperTextStyles.BodyMedium,
                    color = colors.inkPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                LtrIsolatedText(app.packageName, maxLines = 1)
                if (app.isHardBlocked) {
                    Spacer(modifier = Modifier.height(3.dp))
                    SafetyBadge(tag = SafetyTag.CRITICAL_LOCKED)
                } else if (app.debloatTier == DebloatTier.RECOMMENDED) {
                    Spacer(modifier = Modifier.height(3.dp))
                    SafetyBadge(tag = SafetyTag.REVIEW)
                }
            }
            Spacer(modifier = Modifier.width(8.dp))
            LtrIsolatedText(
                text = "$sizePrefix${ByteFormatter.format(app.storage.totalBytes)}",
                style = SuperTextStyles.Micro.copy(fontWeight = FontWeight.Bold, fontFeatureSettings = SuperTextStyles.TabularFeature),
                color = colors.inkPrimary,
            )
        }
    }
}

@Composable
private fun AppDetailDialog(
    app: AppInventoryItem,
    onDismiss: () -> Unit,
    onBackup: () -> Unit,
    onClearCache: () -> Unit,
    onFreezeToggle: () -> Unit,
    onAppInfo: () -> Unit,
    onUninstall: () -> Unit,
) {
    val colors = LocalSuperColors.current
    val context = LocalContext.current
    val total = app.storage.totalBytes.coerceAtLeast(1L).toFloat()
    var showInspectFiles by remember(app.packageName) { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                AppIconImage(packageName = app.packageName, size = 42.dp)
                Column(modifier = Modifier.weight(1f)) {
                    Text(app.appName, style = SuperTextStyles.Title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        LtrIsolatedText(
                            "${app.packageName} · v${app.versionName} (${app.versionCode})",
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                        )
                        IconButton(
                            onClick = {
                                val cm = context.getSystemService(ClipboardManager::class.java)
                                cm?.setPrimaryClip(ClipData.newPlainText("package", app.packageName))
                            },
                            modifier = Modifier.size(28.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ContentCopy,
                                contentDescription = stringResource(R.string.apps_action_copy_pkg),
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                // 4-segment visual storage bar.
                Row(
                    modifier = Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(999.dp)).background(colors.glassRaised),
                ) {
                    if (app.storage.apkBytes > 0) {
                        Box(
                            Modifier.weight(
                                (app.storage.apkBytes / total).coerceAtLeast(0.02f),
                            ).fillMaxSize().background(Color(0xFF5C7CFA)),
                        )
                    }
                    if (app.storage.dataBytes > 0) {
                        Box(
                            Modifier.weight(
                                (app.storage.dataBytes / total).coerceAtLeast(0.02f),
                            ).fillMaxSize().background(Color(0xFF9262FF)),
                        )
                    }
                    if (app.storage.cacheBytes > 0) {
                        Box(
                            Modifier.weight(
                                (app.storage.cacheBytes / total).coerceAtLeast(0.02f),
                            ).fillMaxSize().background(Color(0xFFFBB040)),
                        )
                    }
                    if (app.storage.externalBytes > 0) {
                        Box(
                            Modifier.weight(
                                (app.storage.externalBytes / total).coerceAtLeast(0.02f),
                            ).fillMaxSize().background(Color(0xFF26D4EC)),
                        )
                    }
                }
                Text(
                    "${stringResource(R.string.apps_storage_apk)}: ${ByteFormatter.format(app.storage.apkBytes)} · " +
                        "${stringResource(R.string.apps_storage_data)}: ${ByteFormatter.format(app.storage.dataBytes)} · " +
                        "${stringResource(R.string.apps_storage_cache)}: ${ByteFormatter.format(app.storage.cacheBytes)}",
                    style = SuperTextStyles.Micro,
                )
                Text("targetSdk ${app.targetSdk} · minSdk ${app.minSdk} · ${app.installerSource.name}", style = SuperTextStyles.Micro)
                app.debloatDescription?.let { desc ->
                    Text(desc, style = SuperTextStyles.Micro, color = colors.warningAmber)
                }
                if (app.sensitivePermissions.isNotEmpty()) {
                    Text(app.sensitivePermissions.joinToString(" · "), style = SuperTextStyles.Micro, color = colors.inkMuted)
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TextButton(onClick = { showInspectFiles = true }) { Text(stringResource(R.string.apps_action_inspect_files)) }
                    TextButton(onClick = onBackup) { Text(stringResource(R.string.apps_action_backup_apk)) }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TextButton(onClick = onClearCache) { Text(stringResource(R.string.apps_action_clear_cache)) }
                    TextButton(onClick = onAppInfo) { Text(stringResource(R.string.apps_action_app_info)) }
                    TextButton(onClick = onFreezeToggle, enabled = !app.isHardBlocked) {
                        Text(stringResource(if (app.isEnabled) R.string.apps_action_freeze else R.string.apps_action_unfreeze))
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onUninstall, enabled = !app.isHardBlocked) {
                Text(
                    stringResource(R.string.apps_action_uninstall),
                    color = if (app.isHardBlocked) colors.inkSubtle else colors.dangerCoral,
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        },
    )

    if (showInspectFiles) {
        val detectedPaths =
            remember(app.packageName) {
                val root = android.os.Environment.getExternalStorageDirectory().absolutePath
                listOf(
                    app.baseApkPath,
                    "$root/Android/data/${app.packageName}",
                    "$root/Android/obb/${app.packageName}",
                    "$root/Android/media/${app.packageName}",
                ).filter { it.isNotEmpty() && File(it).exists() }
            }
        AlertDialog(
            onDismissRequest = { showInspectFiles = false },
            title = { Text(stringResource(R.string.apps_inspect_files_title)) },
            text = {
                if (detectedPaths.isEmpty()) {
                    Text(stringResource(R.string.apps_no_files_found))
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        detectedPaths.forEach { path -> LtrIsolatedText(path, maxLines = 2) }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showInspectFiles = false }) { Text(stringResource(R.string.action_done)) }
            },
        )
    }
}

@Composable
private fun filterLabel(filter: AppFilter): String =
    stringResource(
        when (filter) {
            AppFilter.ALL -> R.string.apps_filter_all
            AppFilter.USER -> R.string.apps_filter_user
            AppFilter.SYSTEM -> R.string.apps_filter_system
            AppFilter.BLOATWARE -> R.string.apps_filter_bloat
            AppFilter.DISABLED -> R.string.apps_filter_disabled
            AppFilter.SIDELOADED -> R.string.apps_filter_sideloaded
            AppFilter.UNUSED_30D -> R.string.apps_filter_unused_30
            AppFilter.UNUSED_90D -> R.string.apps_filter_unused_90
        },
    )
