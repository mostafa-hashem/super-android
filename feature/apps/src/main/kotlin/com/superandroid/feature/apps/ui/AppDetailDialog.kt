package com.superandroid.feature.apps.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.os.Environment
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.superandroid.core.designsystem.R
import com.superandroid.core.designsystem.components.LtrIsolatedText
import com.superandroid.core.designsystem.feedback.AppFeedback
import com.superandroid.core.designsystem.theme.LocalSuperColors
import com.superandroid.core.designsystem.theme.SuperTextStyles
import com.superandroid.core.domain.model.AppInventoryItem
import com.superandroid.core.domain.model.ByteFormatter
import com.superandroid.feature.apps.AppIconImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

@Composable
internal fun AppDetailDialog(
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
                                AppFeedback.showToast(context, R.string.apps_copied_pkg)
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
                Row(
                    modifier = Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(999.dp)).background(colors.glassRaised),
                ) {
                    if (app.storage.apkBytes > 0) {
                        Box(
                            Modifier.weight(
                                (app.storage.apkBytes / total).coerceAtLeast(0.02f),
                            ).fillMaxSize().background(colors.appsA),
                        )
                    }
                    if (app.storage.dataBytes > 0) {
                        Box(
                            Modifier.weight(
                                (app.storage.dataBytes / total).coerceAtLeast(0.02f),
                            ).fillMaxSize().background(colors.appsB),
                        )
                    }
                    if (app.storage.cacheBytes > 0) {
                        Box(
                            Modifier.weight(
                                (app.storage.cacheBytes / total).coerceAtLeast(0.02f),
                            ).fillMaxSize().background(colors.warningAmber),
                        )
                    }
                    if (app.storage.externalBytes > 0) {
                        Box(
                            Modifier.weight(
                                (app.storage.externalBytes / total).coerceAtLeast(0.02f),
                            ).fillMaxSize().background(colors.storageA),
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
        val detectedPaths by produceState(initialValue = emptyList<String>(), key1 = app.packageName) {
            value =
                withContext(Dispatchers.IO) {
                    val root = Environment.getExternalStorageDirectory().absolutePath
                    listOf(
                        app.baseApkPath,
                        "$root/Android/data/${app.packageName}",
                        "$root/Android/obb/${app.packageName}",
                        "$root/Android/media/${app.packageName}",
                    ).filter { it.isNotEmpty() && File(it).exists() }
                }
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
