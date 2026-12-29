package com.superandroid.core.designsystem.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.InsertDriveFile
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.superandroid.core.designsystem.R
import com.superandroid.core.designsystem.feedback.AppFeedback
import com.superandroid.core.designsystem.theme.LocalSuperColors
import com.superandroid.core.designsystem.theme.SuperTextStyles
import com.superandroid.core.domain.model.ByteFormatter
import com.superandroid.core.liquidglass.GlassElevation
import com.superandroid.core.liquidglass.LiquidGlassSurface
import java.io.File

/**
 * Rich in-app media & file preview dialog with 1-tap Gallery/Viewer and File Manager launchers
 * so users can inspect every image, video, audio file, or document BEFORE selecting/deleting it.
 */
@Composable
fun MediaPreviewDialog(
    path: String,
    displayName: String,
    sizeBytes: Long,
    isDirectory: Boolean = false,
    primaryActionLabel: String? = null,
    primaryActionIsDanger: Boolean = false,
    onPrimaryAction: (() -> Unit)? = null,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val colors = LocalSuperColors.current
    val kind = detectMediaKind(path, isDirectory)
    val openExternalLabel =
        stringResource(
            if (kind == PreviewMediaKind.IMAGE || kind == PreviewMediaKind.VIDEO) {
                R.string.action_open_gallery
            } else {
                R.string.action_open_viewer
            },
        )
    val unavailableMsg = stringResource(R.string.preview_unavailable)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = displayName,
                    style = SuperTextStyles.Heading,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                LtrIsolatedText(
                    text = ByteFormatter.format(sizeBytes),
                    style = SuperTextStyles.Micro.copy(fontWeight = FontWeight.Bold, fontFeatureSettings = SuperTextStyles.TabularFeature),
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                PreviewSurface(
                    kind = kind,
                    path = path,
                    displayName = displayName,
                    openExternalLabel = openExternalLabel,
                    isDirectory = isDirectory,
                    onOpenExternal = {
                        if (!openPathInExternalApp(context, path)) {
                            AppFeedback.showToast(context, unavailableMsg)
                        }
                    },
                )
                LtrIsolatedText(text = path, maxLines = 3)
                PreviewActionsRow(
                    isDirectory = isDirectory,
                    openExternalLabel = openExternalLabel,
                    onOpenExternal = {
                        if (!openPathInExternalApp(context, path)) {
                            AppFeedback.showToast(context, unavailableMsg)
                        }
                    },
                    onOpenFileManager = {
                        if (!openPathInFileManager(context, path)) {
                            AppFeedback.showToast(context, unavailableMsg)
                        }
                    },
                )
            }
        },
        confirmButton = {
            if (primaryActionLabel != null && onPrimaryAction != null) {
                TextButton(onClick = onPrimaryAction) {
                    Text(
                        text = primaryActionLabel,
                        color = if (primaryActionIsDanger) colors.dangerCoral else colors.inkPrimary,
                        fontWeight = FontWeight.Bold,
                    )
                }
            } else {
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.action_done))
                }
            }
        },
        dismissButton = {
            if (primaryActionLabel != null && onPrimaryAction != null) {
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        },
    )
}

@Composable
private fun PreviewSurface(
    kind: PreviewMediaKind,
    path: String,
    displayName: String,
    openExternalLabel: String,
    isDirectory: Boolean,
    onOpenExternal: () -> Unit,
) {
    val colors = LocalSuperColors.current
    Box(
        modifier =
            Modifier
                .fillMaxWidth()
                .heightIn(min = 140.dp, max = 280.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(colors.glassRaised)
                .clickable(enabled = !isDirectory, onClick = onOpenExternal),
        contentAlignment = Alignment.Center,
    ) {
        when (kind) {
            PreviewMediaKind.IMAGE -> {
                AsyncImage(
                    model = File(path),
                    contentDescription = displayName,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 160.dp, max = 280.dp),
                )
            }
            PreviewMediaKind.VIDEO -> {
                val frame = rememberVideoThumbnail(path, pixelSize = 512)
                if (frame != null) {
                    Image(
                        bitmap = frame,
                        contentDescription = displayName,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 160.dp, max = 280.dp),
                    )
                }
                Box(
                    modifier =
                        Modifier
                            .size(54.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.62f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = openExternalLabel,
                        tint = Color.White,
                        modifier = Modifier.size(34.dp),
                    )
                }
            }
            PreviewMediaKind.AUDIO -> {
                Icon(Icons.Rounded.AudioFile, contentDescription = null, tint = colors.infoSky, modifier = Modifier.size(56.dp))
            }
            PreviewMediaKind.FOLDER -> {
                Icon(Icons.Rounded.Folder, contentDescription = null, tint = colors.warningAmber, modifier = Modifier.size(56.dp))
            }
            PreviewMediaKind.OTHER -> {
                Icon(
                    Icons.AutoMirrored.Rounded.InsertDriveFile,
                    contentDescription = null,
                    tint = colors.inkMuted,
                    modifier = Modifier.size(56.dp),
                )
            }
        }
    }
}

@Composable
private fun PreviewActionsRow(
    isDirectory: Boolean,
    openExternalLabel: String,
    onOpenExternal: () -> Unit,
    onOpenFileManager: () -> Unit,
) {
    val colors = LocalSuperColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (!isDirectory) {
            LiquidGlassSurface(
                modifier = Modifier.weight(1f),
                elevation = GlassElevation.Pill,
                isDarkTheme = colors.isDark,
                onClick = onOpenExternal,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    Icon(
                        Icons.Rounded.OpenInNew,
                        contentDescription = null,
                        tint = colors.inkPrimary,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = " $openExternalLabel",
                        style = SuperTextStyles.Micro.copy(fontWeight = FontWeight.SemiBold),
                        color = colors.inkPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        LiquidGlassSurface(
            modifier = Modifier.weight(1f),
            elevation = GlassElevation.Pill,
            isDarkTheme = colors.isDark,
            onClick = onOpenFileManager,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                Icon(
                    Icons.Rounded.FolderOpen,
                    contentDescription = null,
                    tint = colors.inkPrimary,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = " ${stringResource(R.string.action_open_file_manager)}",
                    style = SuperTextStyles.Micro.copy(fontWeight = FontWeight.SemiBold),
                    color = colors.inkPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
