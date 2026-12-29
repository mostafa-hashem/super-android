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
        if (!vaultRootDir.exists()) vaultRootDir.mkdirs()
    }

    fun moveToVault(
        sourceFile: File,
        category: CleanCategory,
        nowMs: Long = System.currentTimeMillis(),
        availableBytesOverride: Long? = null,
    ): VaultMoveResult {
        var destFile: File? = null
        return try {
            if (!vaultRootDir.exists()) vaultRootDir.mkdirs()
            if (!sourceFile.exists()) return VaultMoveResult.Failed("Source file does not exist")
            val size = if (sourceFile.isDirectory) directorySize(sourceFile) else sourceFile.length()
            val requiredBytes = (size * 1.15).toLong().coerceAtLeast(size)
            val availableBytes = availableBytesOverride ?: vaultRootDir.usableSpace

            if (availableBytes < requiredBytes) {
                return VaultMoveResult.InsufficientSpace(requiredBytes, availableBytes)
            }

            val id = UUID.randomUUID().toString()
            val target = File(vaultRootDir, "${id}_${sourceFile.name}")
            destFile = target
            val sha256 = if (sourceFile.isFile) sha256Hex(sourceFile) else "dir"

            // Try atomic same-volume rename first; fall back to verified copy + delete.
            val moved = sourceFile.renameTo(target)
            if (!moved) {
                if (sourceFile.isDirectory) {
                    sourceFile.copyRecursively(target, overwrite = false)
                } else {
                    sourceFile.copyTo(target, overwrite = false)
                    val destHash = sha256Hex(target)
                    if (destHash != sha256) {
                        target.delete()
                        return VaultMoveResult.Failed("SHA-256 verification mismatch after copy")
                    }
                }
                val deleted = if (sourceFile.isDirectory) sourceFile.deleteRecursively() else sourceFile.delete()
                if (!deleted) {
                    target.deleteRecursively()
                    return VaultMoveResult.Failed("Could not remove original file after copy")
                }
            }

            val expiresAt = nowMs + retentionDays * 86_400_000L
            VaultMoveResult.Success(
                QuarantineItem(
                    id = id,
                    originalPath = sourceFile.absolutePath,
                    vaultPath = target.absolutePath,
                    displayName = sourceFile.name,
                    sizeBytes = size,
                    sha256 = sha256,
                    category = category,
                    deletedAtMs = nowMs,
                    expiresAtMs = expiresAt,
                ),
            )
        } catch (e: Exception) {
            runCatching { destFile?.deleteRecursively() }
            VaultMoveResult.Failed(e.message ?: "Failed to move file into Quarantine Vault")
        }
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
                        vaultFile.copyRecursively(finalTarget, overwrite = false)
                        vaultFile.deleteRecursively()
                    } else {
                        vaultFile.copyTo(finalTarget, overwrite = false)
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

    private fun sha256Hex(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val buf = ByteArray(64 * 1024)
        file.inputStream().use { input ->
            while (true) {
                val read = input.read(buf)
                if (read <= 0) break
                digest.update(buf, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }
}
