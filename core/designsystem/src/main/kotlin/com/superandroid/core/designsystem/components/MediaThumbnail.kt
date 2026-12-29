package com.superandroid.core.designsystem.components

import android.media.MediaMetadataRetriever
import android.media.ThumbnailUtils
import android.os.Build
import android.provider.MediaStore
import android.util.Size
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.InsertDriveFile
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.superandroid.core.designsystem.theme.LocalSuperColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Loads a real video thumbnail frame asynchronously on [Dispatchers.IO].
 */
@Composable
internal fun rememberVideoThumbnail(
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
