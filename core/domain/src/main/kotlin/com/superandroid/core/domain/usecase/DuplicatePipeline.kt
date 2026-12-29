package com.superandroid.core.domain.usecase

import com.superandroid.core.domain.model.CleanCandidate
import com.superandroid.core.domain.model.CleanCategory
import com.superandroid.core.domain.model.DuplicateGroup
import com.superandroid.core.domain.model.SafetyTag
import kotlinx.collections.immutable.toImmutableList
import java.io.File
import java.io.RandomAccessFile
import java.security.MessageDigest

/**
 * 3-stage exact duplicate file detection pipeline:
 * 1. Group by exact file size (eliminates unique files with zero I/O).
 * 2. Compute SHA-256 of first 64KB + last 64KB (fast fingerprint).
 * 3. Compute full streaming SHA-256 for final cryptographic verification.
 */
object DuplicatePipeline {
    private const val SAMPLE_BYTES = 64 * 1024
    private const val STREAM_BUFFER_BYTES = 64 * 1024

    data class FileDescriptor(
        val path: String,
        val name: String,
        val sizeBytes: Long,
        val lastModifiedMs: Long,
    )

    fun detectExactDuplicates(
        files: List<FileDescriptor>,
        partialHasher: (String) -> String? = ::defaultPartialSha256,
        fullHasher: (String) -> String? = ::defaultFullSha256,
        onProgress: (String) -> Unit = {},
    ): List<DuplicateGroup> {
        val sizeBuckets =
            files
                .filter { it.sizeBytes > 0L }
                .groupBy { it.sizeBytes }
                .filter { it.value.size > 1 }

        val groups = mutableListOf<DuplicateGroup>()
        var groupIndex = 0

        for ((size, bucket) in sizeBuckets) {
            val partialBuckets =
                bucket
                    .mapNotNull { fd ->
                        onProgress(fd.path)
                        partialHasher(fd.path)?.let { hash -> hash to fd }
                    }
                    .groupBy({ it.first }, { it.second })
                    .filter { it.value.size > 1 }

            for (partialGroup in partialBuckets.values) {
                val fullBuckets =
                    partialGroup
                        .mapNotNull { fd ->
                            onProgress(fd.path)
                            fullHasher(fd.path)?.let { hash -> hash to fd }
                        }
                        .groupBy({ it.first }, { it.second })
                        .filter { it.value.size > 1 }

                for ((fullHash, exactMatches) in fullBuckets) {
                    val sorted =
                        exactMatches.sortedWith(
                            compareByDescending<FileDescriptor> { isPreferredOriginalPath(it.path) }
                                .thenBy { it.lastModifiedMs }
                                .thenBy { it.path },
                        )
                    val groupId = "dup_${groupIndex++}_${fullHash.take(8)}"
                    val candidates =
                        sorted.mapIndexed { index, fd ->
                            CleanCandidate(
                                id = "dup:$groupId:${fd.path}",
                                path = fd.path,
                                displayName = fd.name,
                                category = CleanCategory.EXACT_DUPLICATES,
                                sizeBytes = fd.sizeBytes,
                                lastModifiedMs = fd.lastModifiedMs,
                                safetyTag = SafetyTag.REVIEW,
                                defaultSelected = false,
                                isSelected = false,
                                detailHint = if (index == 0) "Suggested keep (original)" else "Duplicate copy",
                                duplicateGroupId = groupId,
                                keepByDefault = index == 0,
                            )
                        }
                    groups +=
                        DuplicateGroup(
                            groupId = groupId,
                            sha256 = fullHash,
                            fileSizeBytes = size,
                            files = candidates.toImmutableList(),
                        )
                }
            }
        }
        return groups.sortedByDescending { it.fileSizeBytes * (it.files.size - 1) }
    }

    /**
     * Enforces the strict invariant: users may NEVER select all copies in a duplicate group.
     * At least 1 copy must always remain unselected.
     */
    fun canToggleSelection(
        groupFiles: List<CleanCandidate>,
        targetId: String,
        newSelected: Boolean,
    ): Boolean {
        if (!newSelected) return true
        val selectedAfter = groupFiles.count { if (it.id == targetId) true else it.isSelected }
        return selectedAfter < groupFiles.size
    }

    private fun isPreferredOriginalPath(path: String): Boolean {
        val lower = path.lowercase()
        return lower.contains("/dcim/") || lower.contains("/documents/") || lower.contains("/pictures/")
    }

    fun defaultPartialSha256(path: String): String? =
        runCatching {
            val file = File(path)
            if (!file.isFile || !file.canRead()) return null
            val digest = MessageDigest.getInstance("SHA-256")
            RandomAccessFile(file, "r").use { raf ->
                val len = raf.length()
                val buf = ByteArray(SAMPLE_BYTES)
                val headRead = raf.read(buf, 0, minOf(SAMPLE_BYTES.toLong(), len).toInt())
                if (headRead > 0) digest.update(buf, 0, headRead)
                if (len > SAMPLE_BYTES) {
                    val tailOffset = maxOf(0L, len - SAMPLE_BYTES)
                    raf.seek(tailOffset)
                    val tailRead = raf.read(buf, 0, minOf(SAMPLE_BYTES.toLong(), len - tailOffset).toInt())
                    if (tailRead > 0) digest.update(buf, 0, tailRead)
                }
            }
            digest.digest().joinToString("") { "%02x".format(it) }
        }.getOrNull()

    fun defaultFullSha256(path: String): String? =
        runCatching {
            val file = File(path)
            if (!file.isFile || !file.canRead()) return null
            val digest = MessageDigest.getInstance("SHA-256")
            val buf = ByteArray(STREAM_BUFFER_BYTES)
            file.inputStream().use { input ->
                while (true) {
                    val read = input.read(buf)
                    if (read <= 0) break
                    digest.update(buf, 0, read)
                }
            }
            digest.digest().joinToString("") { "%02x".format(it) }
        }.getOrNull()
}
