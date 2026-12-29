package com.superandroid.core.designsystem.components

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import com.superandroid.core.designsystem.R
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
 * Shares a local file via [FileProvider] with temporary read-only URI permission.
 */
fun sharePathWithFileProvider(
    context: Context,
    path: String,
): Boolean =
    runCatching {
        val file = File(path)
        if (!file.exists()) return@runCatching false
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val mime = resolveMimeType(file)
        val intent =
            Intent(Intent.ACTION_SEND).apply {
                type = mime
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        context.startActivity(
            Intent.createChooser(intent, context.getString(R.string.action_share)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            },
        )
        true
    }.getOrDefault(false)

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

    for (pkg in knownFileManagerPackages) {
        val launchIntent = runCatching { context.packageManager.getLaunchIntentForPackage(pkg) }.getOrNull() ?: continue
        launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (runCatching { context.startActivity(launchIntent) }.isSuccess) return true
    }

    return false
}
