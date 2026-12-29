package com.superandroid.core.data.vault

import com.superandroid.core.domain.model.CleanCategory
import com.superandroid.core.domain.model.RestoreConflictPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.io.path.createTempDirectory

class QuarantineVaultEngineTest {
    @Test
    fun moveRestoreAndConflictHandlingWorkSafely() {
        val sandbox = createTempDirectory("super_vault_test").toFile()
        try {
            val vaultDir = File(sandbox, "vault")
            val sourceDir = File(sandbox, "src").apply { mkdirs() }
            val original = File(sourceDir, "sample.log").apply { writeText("hello super android") }

            val engine = QuarantineVaultEngine(vaultDir)

            // Reject when insufficient free space.
            val lowSpace =
                engine.moveToVault(
                    sourceFile = original,
                    category = CleanCategory.LOGS_AND_TEMP,
                    availableBytesOverride = 2L,
                )
            assertTrue(lowSpace is VaultMoveResult.InsufficientSpace)
            assertTrue(original.exists())

            // Move cleanly.
            val moved =
                engine.moveToVault(
                    sourceFile = original,
                    category = CleanCategory.LOGS_AND_TEMP,
                    availableBytesOverride = 10_000_000L,
                ) as VaultMoveResult.Success
            assertFalse(original.exists())
            assertTrue(File(moved.item.vaultPath).exists())

            // Simulate a new file appearing at the original path.
            original.writeText("new user file")
            val conflict = engine.restoreFromVault(moved.item, RestoreConflictPolicy.ASK)
            assertTrue(conflict is VaultRestoreResult.ConflictDetected)

            val skip = engine.restoreFromVault(moved.item, RestoreConflictPolicy.SKIP)
            assertTrue(skip is VaultRestoreResult.Skipped)
            assertEquals("new user file", original.readText())

            val keptBoth = engine.restoreFromVault(moved.item, RestoreConflictPolicy.KEEP_BOTH_RENAME) as VaultRestoreResult.Restored
            assertTrue(File(keptBoth.restoredPath).exists())
            assertEquals("hello super android", File(keptBoth.restoredPath).readText())
            assertEquals("new user file", original.readText())
        } finally {
            sandbox.deleteRecursively()
        }
    }

    @Test
    fun moveAndRestoreEmptyDirectoryWorkCleanly() {
        val sandbox = createTempDirectory("super_vault_empty_dir").toFile()
        try {
            val vaultDir = File(sandbox, "vault")
            val emptyDir = File(sandbox, "empty_folder").apply { mkdirs() }
            val engine = QuarantineVaultEngine(vaultDir)

            val moved = engine.moveToVault(emptyDir, CleanCategory.EMPTY_FOLDERS) as VaultMoveResult.Success
            assertFalse(emptyDir.exists())
            assertTrue(File(moved.item.vaultPath).isDirectory)
            assertEquals(0L, moved.item.sizeBytes)

            val restored = engine.restoreFromVault(moved.item, RestoreConflictPolicy.ASK) as VaultRestoreResult.Restored
            assertEquals(emptyDir.absolutePath, restored.restoredPath)
            assertTrue(emptyDir.isDirectory)
        } finally {
            sandbox.deleteRecursively()
        }
    }

    @Test
    fun moveAndRestoreNonEmptyDirectoryPreserveNestedFiles() {
        val sandbox = createTempDirectory("super_vault_nested_dir").toFile()
        try {
            val vaultDir = File(sandbox, "vault")
            val rootDir = File(sandbox, "corpse_dir").apply { mkdirs() }
            val nestedDir = File(rootDir, "sub").apply { mkdirs() }
            File(nestedDir, "data.txt").writeText("nested payload")
            val engine = QuarantineVaultEngine(vaultDir)

            val moved = engine.moveToVault(rootDir, CleanCategory.ORPHAN_CORPSES) as VaultMoveResult.Success
            assertFalse(rootDir.exists())
            assertTrue(File(moved.item.vaultPath, "sub/data.txt").exists())

            val restored = engine.restoreFromVault(moved.item, RestoreConflictPolicy.ASK) as VaultRestoreResult.Restored
            assertEquals(rootDir.absolutePath, restored.restoredPath)
            assertEquals("nested payload", File(rootDir, "sub/data.txt").readText())
        } finally {
            sandbox.deleteRecursively()
        }
    }

    @Test
    fun moveSameVolumeRegularFileSucceedsAndRestoresContent() {
        val sandbox = createTempDirectory("super_vault_atomic_file").toFile()
        try {
            val vaultDir = File(sandbox, "vault")
            val sourceDir = File(sandbox, "src").apply { mkdirs() }
            val content = "atomic rename verification payload ".repeat(128)
            val original = File(sourceDir, "cache.tmp").apply { writeText(content) }
            val engine = QuarantineVaultEngine(vaultDir)

            val moved = engine.moveToVault(original, CleanCategory.LOGS_AND_TEMP) as VaultMoveResult.Success
            assertFalse(original.exists())
            assertTrue(File(moved.item.vaultPath).exists())
            assertEquals(content.toByteArray().size.toLong(), moved.item.sizeBytes)

            val restored = engine.restoreFromVault(moved.item, RestoreConflictPolicy.ASK) as VaultRestoreResult.Restored
            assertEquals(original.absolutePath, restored.restoredPath)
            assertEquals(content, original.readText())
        } finally {
            sandbox.deleteRecursively()
        }
    }
}
