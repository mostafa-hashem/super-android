package com.superandroid.core.domain.usecase

import com.superandroid.core.domain.model.ApkStatus
import com.superandroid.core.domain.model.CleanCandidate
import com.superandroid.core.domain.model.CleanCategory
import com.superandroid.core.domain.model.SafetyTag

/**
 * Classifies discovered APK files against installed apps. Only installed/older/corrupted APKs
 * remain opt-in (never auto-selected), and newer/backup APKs are clearly tagged.
 */
object ApkClassifier {
    data class DiscoveredApk(
        val path: String,
        val fileName: String,
        val sizeBytes: Long,
        val lastModifiedMs: Long,
        val packageName: String?,
        val versionCode: Long?,
        val signatureDigest: String?,
        val isCorrupted: Boolean,
    )

    data class InstalledVersion(
        val versionCode: Long,
        val signatureDigest: String?,
    )

    fun classify(
        apk: DiscoveredApk,
        installedApps: Map<String, InstalledVersion>,
    ): CleanCandidate {
        val status =
            when {
                apk.isCorrupted || apk.packageName == null || apk.versionCode == null -> ApkStatus.CORRUPTED
                else -> {
                    val installed = installedApps[apk.packageName]
                    when {
                        installed == null -> ApkStatus.UNINSTALLED
                        apk.versionCode == installed.versionCode -> ApkStatus.INSTALLED
                        apk.versionCode < installed.versionCode -> ApkStatus.OLDER_VERSION
                        else -> ApkStatus.NEWER_OR_BACKUP
                    }
                }
            }
        val hint =
            when (status) {
                ApkStatus.INSTALLED -> "Already installed (same version)"
                ApkStatus.OLDER_VERSION -> "Older version than installed"
                ApkStatus.NEWER_OR_BACKUP -> "Newer than installed — keep as backup"
                ApkStatus.UNINSTALLED -> "App not installed"
                ApkStatus.CORRUPTED -> "Unreadable / corrupted APK"
            }
        return CleanCandidate(
            id = "apk:${apk.path}",
            path = apk.path,
            displayName = apk.fileName,
            category = CleanCategory.OBSOLETE_APKS,
            sizeBytes = apk.sizeBytes,
            lastModifiedMs = apk.lastModifiedMs,
            safetyTag = SafetyTag.REVIEW,
            defaultSelected = false,
            isSelected = false,
            detailHint = hint,
            packageName = apk.packageName,
            apkStatus = status,
        )
    }
}

/**
 * Classifies messenger & social app files into Safe regenerable caches vs Opt-in user media,
 * while strictly ignoring active encrypted chat databases and key files.
 */
object MessengerRulesEngine {
    private val cacheMarkers =
        listOf(
            "/cache/",
            "/.statuses/",
            "/stickers/cache",
            "/thumbs/",
            "/telegram/telegram audio/cache",
        )

    private val mediaMarkers =
        listOf(
            "/sent/",
            "/voice notes/",
            "/forwarded",
            "/telegram video/",
            "/telegram documents/",
            "/databases/msgstore-",
        )

    private val knownMessengers =
        listOf(
            "whatsapp business" to "whatsapp business",
            "whatsapp" to "whatsapp",
            "telegram" to "telegram",
            "signal" to "signal",
            "instagram" to "instagram",
            "tiktok" to "tiktok",
            "discord" to "discord",
            "messenger" to "messenger",
            "snapchat" to "snapchat",
            "viber" to "viber",
        )

    fun classifyPath(
        path: String,
        sizeBytes: Long,
        lastModifiedMs: Long,
        displayName: String,
    ): CleanCandidate? {
        val lower = path.lowercase().replace('\\', '/')
        val matchedApp =
            knownMessengers.firstOrNull { lower.contains("/${it.second}") || lower.contains(".${it.second}") }
                ?: return null

        // Hard-block active encrypted databases & key files defensively.
        val fileName = lower.substringAfterLast('/')
        if (isBlockedMessengerDb(fileName)) return null

        val isCache = cacheMarkers.any { lower.contains(it) }
        val isOptInMedia = mediaMarkers.any { lower.contains(it) }

        return when {
            isCache ->
                CleanCandidate(
                    id = "msg_cache:$path",
                    path = path,
                    displayName = displayName,
                    category = CleanCategory.MESSENGER_CACHE,
                    sizeBytes = sizeBytes,
                    lastModifiedMs = lastModifiedMs,
                    safetyTag = SafetyTag.SAFE,
                    defaultSelected = true,
                    isSelected = true,
                    detailHint = "${matchedApp.first.replaceFirstChar { it.uppercase() }} cache",
                    isMediaStoreEligible = false,
                )
            isOptInMedia ->
                CleanCandidate(
                    id = "msg_media:$path",
                    path = path,
                    displayName = displayName,
                    category = CleanCategory.MESSENGER_MEDIA,
                    sizeBytes = sizeBytes,
                    lastModifiedMs = lastModifiedMs,
                    safetyTag = SafetyTag.REVIEW,
                    defaultSelected = false,
                    isSelected = false,
                    detailHint = "${matchedApp.first.replaceFirstChar { it.uppercase() }} sent/media — review first",
                    isMediaStoreEligible =
                        lower.endsWith(".jpg") || lower.endsWith(".jpeg") ||
                            lower.endsWith(".png") || lower.endsWith(".mp4") || lower.endsWith(".opus"),
                )
            else -> null
        }
    }

    private fun isBlockedMessengerDb(fileName: String): Boolean {
        val blockedNames = setOf("wa.db", "signal.db", "key")
        val blockedSuffixes = listOf(".crypt12", ".crypt14", ".crypt15")
        return fileName in blockedNames ||
            fileName.contains("msgstore") ||
            blockedSuffixes.any { fileName.endsWith(it) }
    }
}

/**
 * Matches archives (.zip, .rar, .7z, .tar.gz) located beside an extracted sibling folder.
 */
object DuplicateArchiveMatcher {
    private val extensions = listOf(".tar.gz", ".zip", ".rar", ".7z")

    fun findExtractedArchives(
        archives: List<ArchiveEntry>,
        siblingFolders: Map<String, Long>,
    ): List<CleanCandidate> =
        archives.mapNotNull { archive ->
            val lowerName = archive.name.lowercase()
            val ext = extensions.firstOrNull { lowerName.endsWith(it) } ?: return@mapNotNull null
            val stem = archive.name.dropLast(ext.length)
            val expectedDir = "${archive.parentPath.trimEnd('/')}/$stem"
            val extractedSize = siblingFolders[expectedDir] ?: return@mapNotNull null
            if (extractedSize < (archive.sizeBytes * 0.5).toLong()) return@mapNotNull null

            CleanCandidate(
                id = "archive:${archive.path}",
                path = archive.path,
                displayName = archive.name,
                category = CleanCategory.DUPLICATE_ARCHIVES,
                sizeBytes = archive.sizeBytes,
                lastModifiedMs = archive.lastModifiedMs,
                safetyTag = SafetyTag.REVIEW,
                defaultSelected = false,
                isSelected = false,
                detailHint = "Extracted sibling folder found ($stem)",
            )
        }

    data class ArchiveEntry(
        val path: String,
        val parentPath: String,
        val name: String,
        val sizeBytes: Long,
        val lastModifiedMs: Long,
    )
}

/**
 * Pure Kotlin perceptual difference-hash (dHash) and Laplacian blur variance comparator.
 */
object PerceptualPhotoComparator {
    fun computeDHash(grayscale9x8: IntArray): Long {
        require(grayscale9x8.size == 72) { "Expected 9x8 (72 pixel) grayscale matrix" }
        var hash = 0L
        var bit = 0
        for (y in 0 until 8) {
            for (x in 0 until 8) {
                val left = grayscale9x8[y * 9 + x]
                val right = grayscale9x8[y * 9 + x + 1]
                if (left > right) {
                    hash = hash or (1L shl bit)
                }
                bit++
            }
        }
        return hash
    }

    fun hammingDistance(
        a: Long,
        b: Long,
    ): Int = java.lang.Long.bitCount(a xor b)

    fun isNearDuplicate(
        a: Long,
        b: Long,
        maxDistance: Int = 8,
    ): Boolean = hammingDistance(a, b) <= maxDistance

    fun laplacianVariance(
        pixels: IntArray,
        width: Int,
        height: Int,
    ): Double {
        if (width < 3 || height < 3 || pixels.size < width * height) return 0.0
        var sum = 0.0
        var sumSq = 0.0
        var count = 0
        for (y in 1 until height - 1) {
            for (x in 1 until width - 1) {
                val center = pixels[y * width + x]
                val lap =
                    (
                        pixels[(y - 1) * width + x] +
                            pixels[(y + 1) * width + x] +
                            pixels[y * width + (x - 1)] +
                            pixels[y * width + (x + 1)] -
                            4 * center
                    ).toDouble()
                sum += lap
                sumSq += lap * lap
                count++
            }
        }
        if (count == 0) return 0.0
        val mean = sum / count
        return (sumSq / count) - (mean * mean)
    }
}
