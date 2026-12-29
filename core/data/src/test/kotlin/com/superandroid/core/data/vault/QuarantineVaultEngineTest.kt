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
}
