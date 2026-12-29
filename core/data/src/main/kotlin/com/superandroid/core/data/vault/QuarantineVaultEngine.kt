package com.superandroid.core.data.vault

import com.superandroid.core.domain.model.CleanCategory
import com.superandroid.core.domain.model.QuarantineItem
import com.superandroid.core.domain.model.RestoreConflictPolicy
import java.io.File
import java.security.MessageDigest
import java.util.UUID

sealed interface VaultMoveResult {
    data class Success(val item: QuarantineItem) : VaultMoveResult

    data class InsufficientSpace(val requiredBytes: Long, val availableBytes: Long) : VaultMoveResult

    data class Failed(val reason: String) : VaultMoveResult
}

sealed interface VaultRestoreResult {
    data class Restored(val restoredPath: String) : VaultRestoreResult

    data class ConflictDetected(val existingPath: String) : VaultRestoreResult

    data object Skipped : VaultRestoreResult

    data class Failed(val reason: String) : VaultRestoreResult
}

/**
 * Pure filesystem Quarantine Vault engine enforcing:
 * - Pre-flight free space check (`required * 1.15`) before cross-filesystem copy.
 * - Full rollback on ENOSPC or copy mismatch (never deletes the original file on failure).
 * - Safe restore conflict handling (ASK / KEEP_BOTH_RENAME / SKIP — never silently overwrites).
 */
class QuarantineVaultEngine(
    private val vaultRootDir: File,
    private val retentionDays: Int = 30,
) {
    init {
        ensureVaultDir()
    }

    private fun ensureVaultDir() {
        if (!vaultRootDir.exists()) vaultRootDir.mkdirs()
        runCatching { File(vaultRootDir, ".nomedia").createNewFile() }
    }

    fun moveToVault(
        sourceFile: File,
        category: CleanCategory,
        nowMs: Long = System.currentTimeMillis(),
        availableBytesOverride: Long? = null,
    ): VaultMoveResult {
        var destFile: File? = null
        return try {
            ensureVaultDir()
            if (!sourceFile.exists()) return VaultMoveResult.Failed("Source file does not exist")

            val isDir = sourceFile.isDirectory
            val isEmptyDir = isDir && sourceFile.list().isNullOrEmpty()
            val size =
                when {
                    isEmptyDir -> 0L
                    isDir -> directorySize(sourceFile)
                    else -> sourceFile.length()
                }
            val requiredBytes = (size * 1.15).toLong().coerceAtLeast(size)

            if (availableBytesOverride != null && availableBytesOverride < requiredBytes) {
                return VaultMoveResult.InsufficientSpace(requiredBytes, availableBytesOverride)
            }

            val id = UUID.randomUUID().toString()
            val target = File(vaultRootDir, "${id}_${sourceFile.name}")
            destFile = target

            // Try atomic same-volume rename first with zero pre-hashing or statvfs overhead.
            if (sourceFile.renameTo(target)) {
                val sha256 = if (isDir) "dir" else ""
                return VaultMoveResult.Success(buildItem(id, sourceFile, target, size, sha256, category, nowMs))
            }

            // Cross-mount / FUSE fallback: check free space once before copying.
            if (availableBytesOverride == null && size > 0L) {
                val availableBytes = vaultRootDir.usableSpace
                if (availableBytes < requiredBytes) {
                    return VaultMoveResult.InsufficientSpace(requiredBytes, availableBytes)
                }
            }

            val fallbackResult =
                when {
                    isEmptyDir -> moveEmptyDirectoryFallback(sourceFile, target)
                    isDir -> moveDirectoryFallback(sourceFile, target)
                    else -> moveFileSinglePassFallback(sourceFile, target, size)
                }
            val sha256 = fallbackResult.getOrElse { err -> return VaultMoveResult.Failed(err.message ?: "Copy fallback failed") }
            VaultMoveResult.Success(buildItem(id, sourceFile, target, size, sha256, category, nowMs))
        } catch (e: Exception) {
            runCatching { destFile?.deleteRecursively() }
            VaultMoveResult.Failed(e.message ?: "Failed to move file into Quarantine Vault")
        }
    }

    private fun buildItem(
        id: String,
        sourceFile: File,
        target: File,
        size: Long,
        sha256: String,
        category: CleanCategory,
        nowMs: Long,
    ): QuarantineItem =
        QuarantineItem(
            id = id,
            originalPath = sourceFile.absolutePath,
            vaultPath = target.absolutePath,
            displayName = sourceFile.name,
            sizeBytes = size,
            sha256 = sha256,
            category = category,
            deletedAtMs = nowMs,
            expiresAtMs = nowMs + retentionDays * 86_400_000L,
        )

    private fun moveEmptyDirectoryFallback(
        sourceDir: File,
        targetDir: File,
    ): Result<String> {
        if (!targetDir.mkdirs()) {
            return Result.failure(IllegalStateException("Could not create vault directory"))
        }
        if (!sourceDir.delete()) {
            targetDir.delete()
            return Result.failure(IllegalStateException("Could not remove original empty directory"))
        }
        return Result.success("dir")
    }

    private fun moveDirectoryFallback(
        sourceDir: File,
        targetDir: File,
    ): Result<String> {
        copyDirectoryBuffered(sourceDir, targetDir)
        if (!sourceDir.deleteRecursively()) {
            targetDir.deleteRecursively()
            return Result.failure(IllegalStateException("Could not remove original directory after copy"))
        }
        return Result.success("dir")
    }

    private fun moveFileSinglePassFallback(
        sourceFile: File,
        targetFile: File,
        expectedSize: Long,
    ): Result<String> {
        val (bytesCopied, sha256) = copyFileSinglePassWithSha256(sourceFile, targetFile)
        if (bytesCopied != expectedSize || targetFile.length() != expectedSize) {
            targetFile.delete()
            return Result.failure(IllegalStateException("Copy size verification mismatch"))
        }
        if (!sourceFile.delete()) {
            targetFile.delete()
            return Result.failure(IllegalStateException("Could not remove original file after copy"))
        }
        return Result.success(sha256)
    }

    fun restoreFromVault(
        item: QuarantineItem,
        conflictPolicy: RestoreConflictPolicy,
    ): VaultRestoreResult {
        val vaultFile = File(item.vaultPath)
        if (!vaultFile.exists()) return VaultRestoreResult.Failed("Vault payload missing")

        val targetFile = File(item.originalPath)
        targetFile.parentFile?.mkdirs()

        val finalTarget =
            if (targetFile.exists()) {
                when (conflictPolicy) {
                    RestoreConflictPolicy.ASK -> return VaultRestoreResult.ConflictDetected(targetFile.absolutePath)
                    RestoreConflictPolicy.SKIP -> return VaultRestoreResult.Skipped
                    RestoreConflictPolicy.KEEP_BOTH_RENAME -> findRenamedTarget(targetFile)
                }
            } else {
                targetFile
            }

        val restored =
            vaultFile.renameTo(finalTarget) ||
                runCatching {
                    if (vaultFile.isDirectory) {
                        copyDirectoryBuffered(vaultFile, finalTarget)
                        vaultFile.deleteRecursively()
                    } else {
                        copyFileBuffered(vaultFile, finalTarget)
                        vaultFile.delete()
                    }
                    true
                }.getOrDefault(false)

        return if (restored) {
            VaultRestoreResult.Restored(finalTarget.absolutePath)
        } else {
            VaultRestoreResult.Failed("Unable to restore file to ${finalTarget.absolutePath}")
        }
    }

    fun deletePermanently(item: QuarantineItem): Boolean {
        val f = File(item.vaultPath)
        if (!f.exists()) return true
        return if (f.isDirectory) f.deleteRecursively() else f.delete()
    }

    private fun findRenamedTarget(existing: File): File {
        val parent = existing.parentFile ?: vaultRootDir
        val dotIdx = existing.name.lastIndexOf('.')
        val stem = if (dotIdx > 0) existing.name.substring(0, dotIdx) else existing.name
        val ext = if (dotIdx > 0) existing.name.substring(dotIdx) else ""
        var counter = 1
        while (true) {
            val candidate = File(parent, "${stem}_restored_$counter$ext")
            if (!candidate.exists()) return candidate
            counter++
        }
    }

    private fun directorySize(dir: File): Long = dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }

    private fun copyDirectoryBuffered(
        sourceDir: File,
        targetDir: File,
    ) {
        if (!targetDir.exists()) targetDir.mkdirs()
        val children = sourceDir.listFiles() ?: return
        for (child in children) {
            val destChild = File(targetDir, child.name)
            if (child.isDirectory) {
                copyDirectoryBuffered(child, destChild)
            } else {
                copyFileBuffered(child, destChild)
            }
        }
    }

    private fun copyFileBuffered(
        sourceFile: File,
        targetFile: File,
    ) {
        val buf = ByteArray(COPY_BUFFER_BYTES)
        sourceFile.inputStream().use { input ->
            targetFile.outputStream().use { output ->
                while (true) {
                    val read = input.read(buf)
                    if (read <= 0) break
                    output.write(buf, 0, read)
                }
            }
        }
    }

    private fun copyFileSinglePassWithSha256(
        sourceFile: File,
        targetFile: File,
    ): Pair<Long, String> {
        val digest = MessageDigest.getInstance("SHA-256")
        val buf = ByteArray(COPY_BUFFER_BYTES)
        var totalCopied = 0L
        sourceFile.inputStream().use { input ->
            targetFile.outputStream().use { output ->
                while (true) {
                    val read = input.read(buf)
                    if (read <= 0) break
                    output.write(buf, 0, read)
                    digest.update(buf, 0, read)
                    totalCopied += read
                }
            }
        }
        val hex = digest.digest().joinToString("") { "%02x".format(it) }
        return totalCopied to hex
    }

    private companion object {
        const val COPY_BUFFER_BYTES = 256 * 1024
    }
}
