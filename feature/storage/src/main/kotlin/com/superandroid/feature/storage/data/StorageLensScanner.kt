package com.superandroid.feature.storage.data

import com.superandroid.core.domain.model.FileTypeCategory
import com.superandroid.core.domain.model.ScanStageStatus
import com.superandroid.core.domain.model.StorageNode
import com.superandroid.core.domain.safety.PathSafetyPolicy
import com.superandroid.core.interop.SymlinkSafeFileWalker
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.ImmutableMap
import kotlinx.collections.immutable.toImmutableList
import kotlinx.collections.immutable.toImmutableMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject

internal data class StorageScanResult(
    val rootNode: StorageNode,
    val largestFiles: ImmutableList<StorageNode>,
    val untouchedFiles: ImmutableList<StorageNode>,
    val typeBreakdown: ImmutableMap<FileTypeCategory, Long>,
)

/**
 * Performs symlink-safe parallel volume traversal and ranks largest files, untouched files,
 * and file-type breakdowns off the main thread.
 */
internal class StorageLensScanner
    @Inject
    constructor(
        private val pathPolicy: PathSafetyPolicy,
    ) {
        suspend fun scanVolume(
            rootPath: String,
            onProgress: (path: String, bytes: Long) -> Unit,
            onStage: (index: Int, status: ScanStageStatus) -> Unit,
        ): StorageScanResult =
            withContext(Dispatchers.IO) {
                onStage(0, ScanStageStatus.COMPLETED)
                onStage(1, ScanStageStatus.ACTIVE)

                val walker = SymlinkSafeFileWalker(pathPolicy, maxConcurrency = MAX_CONCURRENCY)
                val walk = walker.walkVolume(rootPath, maxDepth = MAX_DEPTH, onProgress = onProgress)

                onStage(1, ScanStageStatus.COMPLETED)
                onStage(2, ScanStageStatus.COMPLETED)
                onStage(3, ScanStageStatus.ACTIVE)

                val now = System.currentTimeMillis()
                val untouchedCutoff = now - UNTOUCHED_DAYS * DAY_MS

                val large =
                    walk.allFiles
                        .sortedByDescending { it.sizeBytes }
                        .take(RANKED_LIMIT)
                        .map {
                            StorageNode(
                                path = it.path,
                                name = it.name,
                                sizeBytes = it.sizeBytes,
                                logicalBytes = it.logicalBytes,
                                isDirectory = false,
                                lastModifiedMs = it.lastModifiedMs,
                                typeCategory = it.typeCategory,
                            )
                        }.toImmutableList()

                val untouched =
                    walk.allFiles
                        .filter { it.lastModifiedMs in 1..untouchedCutoff }
                        .sortedByDescending { it.sizeBytes }
                        .take(RANKED_LIMIT)
                        .map {
                            StorageNode(
                                path = it.path,
                                name = it.name,
                                sizeBytes = it.sizeBytes,
                                logicalBytes = it.logicalBytes,
                                isDirectory = false,
                                lastModifiedMs = it.lastModifiedMs,
                                typeCategory = it.typeCategory,
                            )
                        }.toImmutableList()

                val types =
                    walk.allFiles
                        .groupBy { it.typeCategory }
                        .mapValues { (_, list) -> list.sumOf { it.sizeBytes } }
                        .toImmutableMap()

                onStage(3, ScanStageStatus.COMPLETED)

                StorageScanResult(
                    rootNode = walk.rootNode,
                    largestFiles = large,
                    untouchedFiles = untouched,
                    typeBreakdown = types,
                )
            }

        private companion object {
            const val MAX_CONCURRENCY = 4
            const val MAX_DEPTH = 10
            const val RANKED_LIMIT = 120
            const val UNTOUCHED_DAYS = 90L
            const val DAY_MS = 86_400_000L
        }
    }
