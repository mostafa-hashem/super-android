package com.superandroid.core.designsystem.components

import android.content.Context
import android.content.Intent
import android.media.MediaMetadataRetriever
import android.media.ThumbnailUtils
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.util.Size
import android.webkit.MimeTypeMap
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import coil3.compose.AsyncImage
import com.superandroid.core.designsystem.R
import com.superandroid.core.designsystem.theme.LocalSuperColors
import com.superandroid.core.designsystem.theme.SuperTextStyles
import com.superandroid.core.domain.model.ByteFormatter
import com.superandroid.core.liquidglass.GlassElevation
import com.superandroid.core.liquidglass.LiquidGlassSurface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

enum class PreviewMediaKind {
    IMAGE,
    VIDEO,
    AUDIO,
    FOLDER,
    OTHER,
}

private val imageExtensions = setOf("jpg", "jpeg", "png", "webp", "heic", "heif", "gif", "bmp", "dng")
private val videoExtensions = setOf("mp4", "mkv", "mov", "avi", "webm", "3gp", "m4v")
private val audioExtensions = setOf("mp3", "m4a", "aac", "wav", "flac", "ogg", "opus")

fun detectMediaKind(
    path: String,
    isDirectory: Boolean = false,
): PreviewMediaKind {
    if (isDirectory) return PreviewMediaKind.FOLDER
    val ext = path.substringAfterLast('.', "").lowercase()
    return when {
        ext in imageExtensions -> PreviewMediaKind.IMAGE
        ext in videoExtensions -> PreviewMediaKind.VIDEO
        ext in audioExtensions -> PreviewMediaKind.AUDIO
        else -> PreviewMediaKind.OTHER
    }
}

private fun resolveMimeType(file: File): String {
    val ext = file.extension.lowercase()
    return when {
        ext in imageExtensions -> MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "image/*"
        ext in videoExtensions -> MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "video/*"
        ext in audioExtensions -> MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "audio/*"
        else -> MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "*/*"
    }
}

private val browserPackageHints =
    listOf("browser", "chrome", "firefox", "opera", "edge", "brave", "duckduckgo", "webview")

private val knownFileManagerPackages =
    listOf(
        "com.mi.android.globalFileexplorer",
        "com.android.fileexplorer",
        "com.google.android.apps.nbu.files",
        "com.sec.android.app.myfiles",
        "com.google.android.documentsui",
        "com.android.documentsui",
    )

private fun isBrowserPackage(packageName: String?): Boolean {
    val pkg = packageName?.lowercase() ?: return false
    return browserPackageHints.any { pkg.contains(it) }
}

private fun tryLaunchNonBrowser(
    context: Context,
    intent: Intent,
): Boolean {
    val resolvedPkg = runCatching { intent.resolveActivity(context.packageManager)?.packageName }.getOrNull()
    if (resolvedPkg == null || isBrowserPackage(resolvedPkg)) return false
    return runCatching {
        context.startActivity(intent)
        true
    }.getOrDefault(false)
}

/**
 * Opens the target file in the user's Gallery, Video Player, Audio Player, or default viewer
 * via [FileProvider] with temporary read-only URI permission. Unknown MIME types always show
 * the system chooser instead of routing silently to a default browser.
 */
fun openPathInExternalApp(
    context: Context,
    path: String,
): Boolean {
    val file = File(path)
    if (!file.exists()) return false
    val uri =
        runCatching {
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        }.getOrNull() ?: return false
    val mime = resolveMimeType(file)
    val intent =
        Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mime)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    if (mime != "*/*" && tryLaunchNonBrowser(context, intent)) {
        return true
    }

    return runCatching {
        val chooser =
            Intent.createChooser(intent, context.getString(R.string.action_open_viewer)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        context.startActivity(chooser)
        true
    }.getOrDefault(false)
}

/**
 * Opens the parent folder (or the directory itself) in a real File Manager app,
 * explicitly rejecting browser packages so HyperOS/MIUI browsers never hijack folder intents.
 */
fun openPathInFileManager(
    context: Context,
    path: String,
): Boolean {
    val target = File(path)
    val folder = if (target.isDirectory) target else target.parentFile ?: target
    val folderPath = folder.absolutePath

    // 1. Prefer OEM folder intent (`resource/folder`) supported by Xiaomi File Manager and others.
    val folderUri =
        runCatching {
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", folder)
        }.getOrNull()
    if (folderUri != null) {
        val oemIntent =
            Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(folderUri, "resource/folder")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        if (tryLaunchNonBrowser(context, oemIntent)) return true
    }

    // 2. Fallback to standard SAF external-storage documents directory URI (Google Files / AOSP DocumentsUI).
    val primaryRoot =
        when {
            folderPath.startsWith("/storage/emulated/0") -> "/storage/emulated/0"
            folderPath.startsWith("/sdcard") -> "/sdcard"
            else -> null
        }
    if (primaryRoot != null) {
        val rel = folderPath.removePrefix(primaryRoot).trimStart('/')
        val docId = if (rel.isEmpty()) "primary:" else "primary:$rel"
        val docUri = Uri.parse("content://com.android.externalstorage.documents/document/${Uri.encode(docId)}")
        val safIntent =
            Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(docUri, DocumentsContract.Document.MIME_TYPE_DIR)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        if (tryLaunchNonBrowser(context, safIntent)) return true
    }

    // 3. Explicit launch of a known installed File Manager app.
    for (pkg in knownFileManagerPackages) {
        val launchIntent = runCatching { context.packageManager.getLaunchIntentForPackage(pkg) }.getOrNull() ?: continue
        launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (runCatching { context.startActivity(launchIntent) }.isSuccess) return true
    }

    return false
}

/**
 * Loads a real video thumbnail frame asynchronously on [Dispatchers.IO].
 */
@Composable
private fun rememberVideoThumbnail(
    path: String,
    pixelSize: Int = 256,
): ImageBitmap? {
    val thumb by produceState<ImageBitmap?>(initialValue = null, key1 = path, key2 = pixelSize) {
        value =
            withContext(Dispatchers.IO) {
                runCatching {
                    val file = File(path)
                    if (!file.exists()) return@runCatching null
                    val bitmap =
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                            ThumbnailUtils.createVideoThumbnail(file, Size(pixelSize, pixelSize), null)
                        } else {
                            @Suppress("DEPRECATION")
                            ThumbnailUtils.createVideoThumbnail(file.absolutePath, MediaStore.Images.Thumbnails.MINI_KIND)
                                ?: MediaMetadataRetriever().run {
                                    try {
                                        setDataSource(file.absolutePath)
                                        getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                                    } finally {
                                        release()
                                    }
                                }
                        }
                    bitmap?.asImageBitmap()
                }.getOrNull()
            }
    }
    return thumb
}

/**
 * Compact media/file thumbnail rendered inside candidate rows, Quarantine Vault, and Storage Lens.
 */
@Composable
fun MediaThumbnail(
    path: String,
    isDirectory: Boolean = false,
    size: Dp = 42.dp,
    modifier: Modifier = Modifier,
) {
    val colors = LocalSuperColors.current
    val kind = detectMediaKind(path, isDirectory)

    Box(
        modifier =
            modifier
                .size(size)
                .clip(RoundedCornerShape(10.dp))
                .background(colors.glassRaised),
        contentAlignment = Alignment.Center,
    ) {
        when (kind) {
            PreviewMediaKind.IMAGE -> {
                AsyncImage(
                    model = File(path),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            PreviewMediaKind.VIDEO -> {
                val frame = rememberVideoThumbnail(path, pixelSize = 192)
                if (frame != null) {
                    Image(
                        bitmap = frame,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                Box(
                    modifier =
                        Modifier
                            .size(20.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.58f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(14.dp),
                    )
                }
            }
            PreviewMediaKind.AUDIO -> {
                Icon(
                    imageVector = Icons.Rounded.AudioFile,
                    contentDescription = null,
                    tint = colors.infoSky,
                    modifier = Modifier.size(size * 0.54f),
                )
            }
            PreviewMediaKind.FOLDER -> {
                Icon(
                    imageVector = Icons.Rounded.Folder,
                    contentDescription = null,
                    tint = colors.warningAmber,
                    modifier = Modifier.size(size * 0.56f),
                )
            }
            PreviewMediaKind.OTHER -> {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.InsertDriveFile,
                    contentDescription = null,
                    tint = colors.inkMuted,
                    modifier = Modifier.size(size * 0.52f),
                )
            }
        }
    }
}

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
                // In-app preview surface.
                Box(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = 140.dp, max = 280.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(colors.glassRaised)
                            .clickable(enabled = !isDirectory) {
                                if (!openPathInExternalApp(context, path)) {
                                    Toast.makeText(context, unavailableMsg, Toast.LENGTH_SHORT).show()
                                }
                            },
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
                            Icon(
                                Icons.Rounded.Folder,
                                contentDescription = null,
                                tint = colors.warningAmber,
                                modifier = Modifier.size(56.dp),
                            )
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

                LtrIsolatedText(text = path, maxLines = 3)

                // Quick external preview launchers: Gallery / Viewer + File Manager.
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (!isDirectory) {
                        LiquidGlassSurface(
                            modifier = Modifier.weight(1f),
                            elevation = GlassElevation.Pill,
                            isDarkTheme = colors.isDark,
                            onClick = {
                                if (!openPathInExternalApp(context, path)) {
                                    Toast.makeText(context, unavailableMsg, Toast.LENGTH_SHORT).show()
                                }
                            },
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
                        onClick = {
                            if (!openPathInFileManager(context, path)) {
                                Toast.makeText(context, unavailableMsg, Toast.LENGTH_SHORT).show()
                            }
                        },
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
