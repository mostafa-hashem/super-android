package com.superandroid.core.interop

import android.system.ErrnoException
import android.system.Os
import android.system.OsConstants
import com.superandroid.core.domain.model.FileTypeCategory
import com.superandroid.core.domain.model.StorageNode
import com.superandroid.core.domain.safety.PathSafetyPolicy
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import kotlin.coroutines.coroutineContext

/**
 * Parallel symlink-safe filesystem walker powered by [Os.lstat].
 * Guarantees:
 * - Never follows symbolic links or loops via visited `(st_dev, st_ino)` tracking.
 * - Reports physical allocated bytes (`st_blocks * 512`) alongside logical `st_size` to avoid
 *   misreporting sparse files or cloud stubs as wasting full logical GBs.
 * - Catches [SecurityException] / [ErrnoException] per entry without crashing the scan.
 * - Streams throttled (~12Hz) progress callbacks.
 */
class SymlinkSafeFileWalker(
    private val pathPolicy: PathSafetyPolicy,
    private val maxConcurrency: Int = 4,
) {
    data class WalkResult(
        val rootNode: StorageNode,
        val allFiles: List<WalkedFile>,
        val emptyDirs: List<String>,
        val skippedSymlinks: Int,
        val deniedPaths: Int,
        val restrictedPaths: Set<String>,
    )

    data class WalkedFile(
        val path: String,
        val parentPath: String,
        val name: String,
        val sizeBytes: Long,
        val logicalBytes: Long,
        val lastModifiedMs: Long,
        val typeCategory: FileTypeCategory,
    )

    suspend fun walkVolume(
        rootPath: String,
        maxDepth: Int = 12,
        onProgress: (currentPath: String, totalBytes: Long) -> Unit = { _, _ -> },
    ): WalkResult {
        val canonicalRoot = pathPolicy.canonicalize(rootPath)
        val visitedInodes = ConcurrentHashMap.newKeySet<Long>()
        val skippedSymlinks = AtomicInteger(0)
        val deniedPaths = AtomicInteger(0)
        val discoveredBytes = AtomicLong(0L)
        val lastEmitMs = AtomicLong(0L)
        val restrictedPaths = ConcurrentHashMap.newKeySet<String>()
        val allFiles = java.util.Collections.synchronizedList(mutableListOf<WalkedFile>())
        val emptyDirs = java.util.Collections.synchronizedList(mutableListOf<String>())
        val semaphore = Semaphore(maxConcurrency)

        val rootStat = safeLstat(canonicalRoot)
        val rootDev = rootStat?.st_dev

        fun maybeEmit(path: String) {
            val now = System.currentTimeMillis()
            val prev = lastEmitMs.get()
            if (now - prev >= 80L && lastEmitMs.compareAndSet(prev, now)) {
                onProgress(path, discoveredBytes.get())
            }
        }

        suspend fun traverse(
            dirPath: String,
            depth: Int,
        ): StorageNode {
            coroutineContext.ensureActive()
            val canonical = pathPolicy.canonicalize(dirPath)
            val name = canonical.substringAfterLast('/').ifEmpty { canonical }
            if (depth > maxDepth || !pathPolicy.canTraverseDirectory(canonical)) {
                return StorageNode(
                    path = canonical,
                    name = name,
                    sizeBytes = 0L,
                    isDirectory = true,
                    fileCount = 0,
                    isProtected = pathPolicy.isProtectedRootFolder(canonical),
                )
            }

            val stat = safeLstat(canonical)
            if (stat == null) {
                deniedPaths.incrementAndGet()
                return restrictedDirNode(canonical, name, restrictedPaths)
            }

            if (OsConstants.S_ISLNK(stat.st_mode)) {
                skippedSymlinks.incrementAndGet()
                return protectedDirNode(canonical, name)
            }

            // Avoid crossing mount boundaries when rootDev is known.
            if (rootDev != null && stat.st_dev != rootDev) {
                return protectedDirNode(canonical, name)
            }

            val inodeKey = (stat.st_dev shl 32) xor stat.st_ino
            if (!visitedInodes.add(inodeKey)) {
                skippedSymlinks.incrementAndGet()
                return StorageNode(path = canonical, name = name, sizeBytes = 0L, isDirectory = true, fileCount = 0)
            }

            val childrenFiles =
                try {
                    File(canonical).listFiles()
                } catch (_: SecurityException) {
                    deniedPaths.incrementAndGet()
                    restrictedPaths.add(canonical)
                    null
                } ?: return restrictedDirNode(canonical, name, restrictedPaths)

            if (childrenFiles.isEmpty()) {
                if (!pathPolicy.isProtectedRootFolder(canonical)) {
                    emptyDirs.add(canonical)
                }
                return StorageNode(
                    path = canonical,
                    name = name,
                    sizeBytes = 0L,
                    isDirectory = true,
                    fileCount = 0,
                    lastModifiedMs = stat.st_mtime * 1000L,
                )
            }

            val subNodes = mutableListOf<StorageNode>()
            if (depth == 0) {
                // Parallel fan-out across top-level directories for Storage Lens performance.
                val parallelResults =
                    coroutineScope {
                        childrenFiles.map { child ->
                            async(Dispatchers.IO) {
                                semaphore.withPermit {
                                    processEntry(
                                        child = child,
                                        parentCanonical = canonical,
                                        nextDepth = depth + 1,
                                        traverseDir = ::traverse,
                                        maybeEmit = ::maybeEmit,
                                        skippedSymlinks = skippedSymlinks,
                                        deniedPaths = deniedPaths,
                                        discoveredBytes = discoveredBytes,
                                        allFiles = allFiles,
                                    )
                                }
                            }
                        }.awaitAll()
                    }
                subNodes.addAll(parallelResults.filterNotNull())
            } else {
                for (child in childrenFiles) {
                    coroutineContext.ensureActive()
                    processEntry(
                        child = child,
                        parentCanonical = canonical,
                        nextDepth = depth + 1,
                        traverseDir = ::traverse,
                        maybeEmit = ::maybeEmit,
                        skippedSymlinks = skippedSymlinks,
                        deniedPaths = deniedPaths,
                        discoveredBytes = discoveredBytes,
                        allFiles = allFiles,
                    )?.let { subNodes.add(it) }
                }
            }

            val totalSize = subNodes.sumOf { it.sizeBytes }
            val totalLogical = subNodes.sumOf { it.logicalBytes }
            val totalCount = subNodes.sumOf { it.fileCount }
            val sortedChildren = subNodes.sortedByDescending { it.sizeBytes }.take(80).toImmutableList()

            return StorageNode(
                path = canonical,
                name = name,
                sizeBytes = totalSize,
                logicalBytes = totalLogical,
                isDirectory = true,
                fileCount = totalCount,
                lastModifiedMs = stat.st_mtime * 1000L,
                isProtected = pathPolicy.isProtectedRootFolder(canonical),
                children = sortedChildren,
            )
        }

        val root = traverse(canonicalRoot, 0)

        onProgress(canonicalRoot, discoveredBytes.get())
        return WalkResult(
            rootNode = root,
            allFiles = allFiles.toList(),
            emptyDirs = emptyDirs.toList(),
            skippedSymlinks = skippedSymlinks.get(),
            deniedPaths = deniedPaths.get(),
            restrictedPaths = restrictedPaths.toSet(),
        )
    }

    private suspend fun processEntry(
        child: File,
        parentCanonical: String,
        nextDepth: Int,
        traverseDir: suspend (String, Int) -> StorageNode,
        maybeEmit: (String) -> Unit,
        skippedSymlinks: AtomicInteger,
        deniedPaths: AtomicInteger,
        discoveredBytes: AtomicLong,
        allFiles: MutableList<WalkedFile>,
    ): StorageNode? {
        val childPath = child.absolutePath
        val stat = safeLstat(childPath)
        if (stat == null) {
            deniedPaths.incrementAndGet()
            return null
        }
        if (OsConstants.S_ISLNK(stat.st_mode)) {
            skippedSymlinks.incrementAndGet()
            return null
        }
        maybeEmit(childPath)
        return if (OsConstants.S_ISDIR(stat.st_mode)) {
            traverseDir(childPath, nextDepth)
        } else {
            val logical = stat.st_size.coerceAtLeast(0L)
            val allocated = (stat.st_blocks * 512L).coerceAtLeast(0L)
            // Use physical disk usage when available to avoid sparse/cloud stub inflation.
            val effective = if (allocated in 1 until logical && logical > 4096L) allocated else logical
            val category = classifyFileType(child.name)
            val lastMod = stat.st_mtime * 1000L
            discoveredBytes.addAndGet(effective)
            if (allFiles.size < 40_000) {
                allFiles.add(
                    WalkedFile(
                        path = childPath,
                        parentPath = parentCanonical,
                        name = child.name,
                        sizeBytes = effective,
                        logicalBytes = logical,
                        lastModifiedMs = lastMod,
                        typeCategory = category,
                    ),
                )
            }
            StorageNode(
                path = childPath,
                name = child.name,
                sizeBytes = effective,
                logicalBytes = logical,
                isDirectory = false,
                fileCount = 1,
                lastModifiedMs = lastMod,
                typeCategory = category,
            )
        }
    }

    private fun protectedDirNode(
        canonical: String,
        name: String,
    ): StorageNode =
        StorageNode(
            path = canonical,
            name = name,
            sizeBytes = 0L,
            isDirectory = true,
            fileCount = 0,
            isProtected = true,
        )

    private fun restrictedDirNode(
        canonical: String,
        name: String,
        restrictedPaths: MutableSet<String>,
    ): StorageNode {
        val isAndroidData = canonical.contains("/Android/data", ignoreCase = true)
        if (isAndroidData || canonical.contains("/Android/obb", ignoreCase = true)) {
            restrictedPaths.add(canonical)
        }
        return StorageNode(
            path = canonical,
            name = name,
            sizeBytes = 0L,
            isDirectory = true,
            fileCount = 0,
            isRestricted = true,
            requiresShizuku = isAndroidData,
        )
    }

    private fun safeLstat(path: String): android.system.StructStat? =
        try {
            Os.lstat(path)
        } catch (_: ErrnoException) {
            null
        } catch (_: SecurityException) {
            null
        }

    companion object {
        fun classifyFileType(name: String): FileTypeCategory =
            when (name.substringAfterLast('.', "").lowercase()) {
                "jpg", "jpeg", "png", "webp", "heic", "heif", "gif", "bmp", "dng", "raw" -> FileTypeCategory.IMAGES
                "mp4", "mkv", "mov", "avi", "webm", "3gp", "m4v" -> FileTypeCategory.VIDEOS
                "mp3", "m4a", "aac", "wav", "flac", "ogg", "opus" -> FileTypeCategory.AUDIO
                "apk", "apks", "apkm", "xapk" -> FileTypeCategory.APKS
                "zip", "rar", "7z", "tar", "gz", "bz2", "xz" -> FileTypeCategory.ARCHIVES
                "pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "txt", "md", "csv", "json" -> FileTypeCategory.DOCUMENTS
                else -> FileTypeCategory.OTHER
            }
    }
}
