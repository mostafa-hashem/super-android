package com.superandroid.feature.smartclean.data

import com.superandroid.core.data.db.QuarantineItemEntity
import com.superandroid.core.data.vault.QuarantineVaultEngine
import com.superandroid.core.data.vault.VaultMoveResult
import com.superandroid.core.domain.model.CleanCandidate
import com.superandroid.core.domain.model.CleanCategory
import com.superandroid.core.domain.model.DeleteMode
import com.superandroid.core.domain.model.ExecutionOutcome
import com.superandroid.core.domain.model.FailureEntry
import com.superandroid.core.domain.safety.PathSafetyPolicy
import com.superandroid.feature.smartclean.CleaningProgress
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.io.File
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

internal data class CleanBatchResult(
    val outcome: ExecutionOutcome,
    val quarantinedEntities: List<QuarantineItemEntity>,
)

/**
 * Executes Smart Clean candidates off the main thread with bounded parallelism for regular files,
 * deepest-first sequential ordering for directories, and ~16 Hz throttled live progress callbacks.
 */
internal class SmartCleanExecutor(
    private val pathPolicy: PathSafetyPolicy,
    private val vaultEngine: QuarantineVaultEngine,
    private val trimAllAppCaches: suspend () -> Boolean,
) {
    suspend fun execute(
        selected: List<CleanCandidate>,
        deleteMode: DeleteMode,
        onProgress: (CleaningProgress) -> Unit,
    ): CleanBatchResult {
        val counters = BatchCounters(totalCount = selected.size)
        val failures = ConcurrentLinkedQueue<FailureEntry>()
        val quarantined = ConcurrentLinkedQueue<QuarantineItemEntity>()

        val cacheCandidates = mutableListOf<CleanCandidate>()
        val dirCandidates = mutableListOf<CleanCandidate>()
        val fileCandidates = mutableListOf<CleanCandidate>()

        for (candidate in selected) {
            when {
                candidate.category == CleanCategory.APP_CACHES -> cacheCandidates += candidate
                candidate.category == CleanCategory.EMPTY_FOLDERS ||
                    candidate.category == CleanCategory.ORPHAN_CORPSES ||
                    File(candidate.path).isDirectory -> dirCandidates += candidate
                else -> fileCandidates += candidate
            }
        }

        // 1. Instant system cache trim first.
        for (candidate in cacheCandidates) {
            processCacheCandidate(candidate, counters, failures)
            counters.emit(candidate.displayName, onProgress)
        }

        // 2. Bounded parallel execution for regular files.
        if (fileCandidates.isNotEmpty()) {
            val semaphore = Semaphore(PARALLEL_FILE_WORKERS)
            coroutineScope {
                fileCandidates
                    .map { candidate ->
                        async(Dispatchers.IO) {
                            semaphore.withPermit {
                                processFileOrDirCandidate(candidate, deleteMode, counters, failures, quarantined)
                                counters.emit(candidate.displayName, onProgress)
                            }
                        }
                    }.awaitAll()
            }
        }

        // 3. Sequential deepest-first execution for directories to avoid parent/child races.
        val sortedDirs = dirCandidates.sortedByDescending { it.path.count { ch -> ch == '/' || ch == '\\' } }
        for (candidate in sortedDirs) {
            processFileOrDirCandidate(candidate, deleteMode, counters, failures, quarantined)
            counters.emit(candidate.displayName, onProgress)
        }

        counters.emit("", onProgress, force = true)
        return CleanBatchResult(
            outcome =
                ExecutionOutcome(
                    succeededCount = counters.succeeded.get(),
                    skippedCount = counters.skipped.get(),
                    failedCount = counters.failed.get(),
                    freedBytes = counters.freed.get(),
                    failures = failures.toImmutableList(),
                ),
            quarantinedEntities = quarantined.toList(),
        )
    }

    private suspend fun processCacheCandidate(
        candidate: CleanCandidate,
        counters: BatchCounters,
        failures: ConcurrentLinkedQueue<FailureEntry>,
    ) {
        try {
            if (trimAllAppCaches()) {
                counters.succeeded.incrementAndGet()
                counters.freed.addAndGet(candidate.sizeBytes)
            } else {
                counters.skipped.incrementAndGet()
            }
        } catch (e: Exception) {
            counters.failed.incrementAndGet()
            failures += FailureEntry(candidate.path, e.message ?: "Cache trim failed")
        } finally {
            counters.processed.incrementAndGet()
        }
    }

    private fun processFileOrDirCandidate(
        candidate: CleanCandidate,
        deleteMode: DeleteMode,
        counters: BatchCounters,
        failures: ConcurrentLinkedQueue<FailureEntry>,
        quarantined: ConcurrentLinkedQueue<QuarantineItemEntity>,
    ) {
        try {
            if (!pathPolicy.evaluateDeletion(candidate.path).isAllowed) {
                counters.skipped.incrementAndGet()
                return
            }

            val file = File(candidate.path)
            if (!file.exists()) {
                counters.skipped.incrementAndGet()
                return
            }

            if (deleteMode == DeleteMode.DIRECT_PERMANENT) {
                deletePermanently(file, candidate, counters, failures)
            } else {
                moveToVault(file, candidate, counters, failures, quarantined)
            }
        } catch (e: Exception) {
            counters.failed.incrementAndGet()
            failures += FailureEntry(candidate.path, e.message ?: "Cleanup failed")
        } finally {
            counters.processed.incrementAndGet()
        }
    }

    private fun deletePermanently(
        file: File,
        candidate: CleanCandidate,
        counters: BatchCounters,
        failures: ConcurrentLinkedQueue<FailureEntry>,
    ) {
        val deleted = if (file.isDirectory) file.deleteRecursively() else file.delete()
        if (deleted && !file.exists()) {
            counters.succeeded.incrementAndGet()
            counters.freed.addAndGet(candidate.sizeBytes)
        } else {
            counters.failed.incrementAndGet()
            failures += FailureEntry(candidate.path, "Locked or permission denied")
        }
    }

    private fun moveToVault(
        file: File,
        candidate: CleanCandidate,
        counters: BatchCounters,
        failures: ConcurrentLinkedQueue<FailureEntry>,
        quarantined: ConcurrentLinkedQueue<QuarantineItemEntity>,
    ) {
        when (val res = vaultEngine.moveToVault(file, candidate.category)) {
            is VaultMoveResult.Success -> {
                quarantined +=
                    QuarantineItemEntity(
                        id = res.item.id,
                        originalPath = res.item.originalPath,
                        vaultPath = res.item.vaultPath,
                        displayName = res.item.displayName,
                        sizeBytes = res.item.sizeBytes,
                        sha256 = res.item.sha256,
                        category = res.item.category.name,
                        deletedAtMs = res.item.deletedAtMs,
                        expiresAtMs = res.item.expiresAtMs,
                    )
                counters.succeeded.incrementAndGet()
                counters.freed.addAndGet(res.item.sizeBytes)
            }
            is VaultMoveResult.InsufficientSpace -> {
                counters.failed.incrementAndGet()
                failures += FailureEntry(candidate.path, "Insufficient space for Quarantine Vault")
            }
            is VaultMoveResult.Failed -> {
                counters.failed.incrementAndGet()
                failures += FailureEntry(candidate.path, res.reason)
            }
        }
    }

    private class BatchCounters(
        val totalCount: Int,
    ) {
        val processed = AtomicInteger(0)
        val succeeded = AtomicInteger(0)
        val skipped = AtomicInteger(0)
        val failed = AtomicInteger(0)
        val freed = AtomicLong(0L)
        private val lastEmitNanos = AtomicLong(0L)

        fun emit(
            currentName: String,
            onProgress: (CleaningProgress) -> Unit,
            force: Boolean = false,
        ) {
            val now = System.nanoTime()
            val prev = lastEmitNanos.get()
            if (!force && now - prev < PROGRESS_THROTTLE_NANOS) return
            if (force || lastEmitNanos.compareAndSet(prev, now)) {
                onProgress(
                    CleaningProgress(
                        processedCount = processed.get(),
                        totalCount = totalCount,
                        freedBytes = freed.get(),
                        currentItem = currentName,
                    ),
                )
            }
        }
    }

    private companion object {
        const val PARALLEL_FILE_WORKERS = 4
        const val PROGRESS_THROTTLE_NANOS = 60_000_000L
    }
}
