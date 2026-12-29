package com.superandroid.feature.smartclean.ui

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.RestoreFromTrash
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.superandroid.core.designsystem.R
import com.superandroid.core.designsystem.components.LtrIsolatedText
import com.superandroid.core.designsystem.components.MediaPreviewDialog
import com.superandroid.core.designsystem.components.MediaThumbnail
import com.superandroid.core.designsystem.theme.LocalSuperColors
import com.superandroid.core.designsystem.theme.SuperTextStyles
import com.superandroid.core.domain.model.ByteFormatter
import com.superandroid.core.domain.model.CleanCandidate
import com.superandroid.core.domain.model.CleanCategory
import com.superandroid.core.domain.model.QuarantineItem
import com.superandroid.core.domain.model.RestoreConflictPolicy
import com.superandroid.core.liquidglass.GlassElevation
import com.superandroid.core.liquidglass.LiquidGlassSurface
import com.superandroid.feature.smartclean.SmartCleanUiState
import java.io.File

@Composable
internal fun SmartCleanCompletedSummary(
    state: SmartCleanUiState,
    accentA: Color,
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
                        color = Color.White,
                        style = SuperTextStyles.BodyMedium,
                    )
                }
            }
        }
    }
}

@Composable
internal fun SmartCleanDialogs(
    state: SmartCleanUiState,
    previewCandidate: CleanCandidate?,
    previewVaultItem: QuarantineItem?,
    onDismissPermission: () -> Unit,
    onDismissVault: () -> Unit,
    onPreviewVaultItem: (QuarantineItem?) -> Unit,
    onRestoreVaultItem: (QuarantineItem, RestoreConflictPolicy) -> Unit,
    onDeleteVaultItemNow: (QuarantineItem) -> Unit,
    onEmptyVault: () -> Unit,
    onToggleCandidate: (String) -> Unit,
    onDismissPreviewCandidate: () -> Unit,
    onDismissRestoreConflict: () -> Unit,
    onDismissFailureInspector: () -> Unit,
) {
    val context = LocalContext.current

    if (state.showPermissionRationale) {
        AlertDialog(
            onDismissRequest = onDismissPermission,
            title = { Text(stringResource(R.string.sc_permission_title)) },
            text = { Text(stringResource(R.string.sc_permission_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDismissPermission()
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
                TextButton(onClick = onDismissPermission) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }

    if (state.showVaultSheet) {
        QuarantineVaultDialog(
            items = state.vaultItems,
            onPreview = { onPreviewVaultItem(it) },
            onRestore = { onRestoreVaultItem(it, RestoreConflictPolicy.ASK) },
            onDeleteNow = onDeleteVaultItemNow,
            onEmptyVault = onEmptyVault,
            onDismiss = onDismissVault,
        )
    }

    previewCandidate?.let { cand ->
        val isDir = cand.category == CleanCategory.EMPTY_FOLDERS || cand.category == CleanCategory.ORPHAN_CORPSES
        val actionLabel = stringResource(if (cand.isSelected) R.string.action_keep_file else R.string.action_select_clean)
        MediaPreviewDialog(
            path = cand.path,
            displayName = cand.displayName,
            sizeBytes = cand.sizeBytes,
            isDirectory = isDir,
            primaryActionLabel = actionLabel,
            primaryActionIsDanger = !cand.isSelected,
            onPrimaryAction = {
                onToggleCandidate(cand.id)
                onDismissPreviewCandidate()
            },
            onDismiss = onDismissPreviewCandidate,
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
                onRestoreVaultItem(vaultItem, RestoreConflictPolicy.ASK)
                onPreviewVaultItem(null)
            },
            onDismiss = { onPreviewVaultItem(null) },
        )
    }

    state.restoreConflictItem?.let { item ->
        AlertDialog(
            onDismissRequest = onDismissRestoreConflict,
            title = { Text(stringResource(R.string.sc_restore_conflict_title)) },
            text = { LtrIsolatedText(item.originalPath, maxLines = 3) },
            confirmButton = {
                TextButton(onClick = { onRestoreVaultItem(item, RestoreConflictPolicy.KEEP_BOTH_RENAME) }) {
                    Text(stringResource(R.string.sc_restore_keep_both))
                }
            },
            dismissButton = {
                TextButton(onClick = { onRestoreVaultItem(item, RestoreConflictPolicy.SKIP) }) {
                    Text(stringResource(R.string.sc_restore_skip))
                }
            },
        )
    }

    if (state.showFailureInspector) {
        val outcome = state.lastOutcome
        AlertDialog(
            onDismissRequest = onDismissFailureInspector,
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
                TextButton(onClick = onDismissFailureInspector) {
                    Text(stringResource(R.string.action_done))
                }
            },
        )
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
