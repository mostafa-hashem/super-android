package com.superandroid.feature.smartclean

import com.superandroid.core.data.vault.QuarantineVaultEngine
import com.superandroid.core.domain.model.CleanCandidate
import com.superandroid.core.domain.model.CleanCategory
import com.superandroid.core.domain.model.DeleteMode
import com.superandroid.core.domain.model.SafetyTag
import com.superandroid.core.domain.safety.PathSafetyPolicy
import com.superandroid.core.domain.safety.SafetyDecision
import com.superandroid.core.domain.usecase.DuplicatePipeline
import com.superandroid.feature.smartclean.data.SmartCleanExecutor
import io.mockk.every
import io.mockk.mockk
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.io.path.createTempDirectory

class SmartCleanUiStateTest {
    @Test
    fun selectedTotalsCountOnlyOptedInItems() {
        val safe =
            CleanCandidate(
                id = "1",
                path = "/storage/emulated/0/Download/a.log",
                displayName = "a.log",
                category = CleanCategory.LOGS_AND_TEMP,
                sizeBytes = 1024L,
                safetyTag = SafetyTag.SAFE,
                defaultSelected = true,
            )
        val review =
            CleanCandidate(
                id = "2",
                path = "/storage/emulated/0/Download/b.apk",
                displayName = "b.apk",
                category = CleanCategory.OBSOLETE_APKS,
                sizeBytes = 2048L,
                safetyTag = SafetyTag.REVIEW,
                defaultSelected = false,
            )
        val state = SmartCleanUiState(candidates = persistentListOf(safe, review))
        assertEquals(1, state.selectedCandidates.size)
        assertEquals(1024L, state.selectedTotalBytes)
    }

    @Test
    fun duplicateKeepOneGuardBlocksSelectingEveryCopy() {
        val a =
            CleanCandidate(
                id = "a",
                path = "/storage/emulated/0/DCIM/1.jpg",
                displayName = "1.jpg",
                category = CleanCategory.EXACT_DUPLICATES,
                sizeBytes = 5000L,
                safetyTag = SafetyTag.REVIEW,
                defaultSelected = false,
                isSelected = true,
                duplicateGroupId = "g1",
            )
        val b =
            CleanCandidate(
                id = "b",
                path = "/storage/emulated/0/Download/1.jpg",
                displayName = "1.jpg",
                category = CleanCategory.EXACT_DUPLICATES,
                sizeBytes = 5000L,
                safetyTag = SafetyTag.REVIEW,
                defaultSelected = false,
                isSelected = false,
                duplicateGroupId = "g1",
            )
        assertFalse(DuplicatePipeline.canToggleSelection(listOf(a, b), "b", true))
        assertTrue(DuplicatePipeline.canToggleSelection(listOf(a, b), "a", false))
    }

    @Test
    fun executorCleansFilesAndNestedDirsInQuarantineAndPermanentModes() =
        runTest {
            val sandbox = createTempDirectory("super_clean_exec_test").toFile()
            try {
                val vaultDir = File(sandbox, "vault")
                val policy = mockk<PathSafetyPolicy>()
                every { policy.evaluateDeletion(any()) } returns SafetyDecision.Allowed
                val engine = QuarantineVaultEngine(vaultDir)
                val executor =
                    SmartCleanExecutor(
                        pathPolicy = policy,
                        vaultEngine = engine,
                        trimAllAppCaches = { true },
                    )

                // Quarantine mode with regular files + nested empty folders.
                val file1 = File(sandbox, "a.log").apply { writeText("log 1") }
                val file2 = File(sandbox, "b.tmp").apply { writeText("temp 22") }
                val parentDir = File(sandbox, "parent_empty").apply { mkdirs() }
                val childDir = File(parentDir, "child_empty").apply { mkdirs() }

                val vaultCandidates =
                    listOf(
                        CleanCandidate(
                            id = "f1",
                            path = file1.absolutePath,
                            displayName = file1.name,
                            category = CleanCategory.LOGS_AND_TEMP,
                            sizeBytes = file1.length(),
                            safetyTag = SafetyTag.SAFE,
                            defaultSelected = true,
                        ),
                        CleanCandidate(
                            id = "f2",
                            path = file2.absolutePath,
                            displayName = file2.name,
                            category = CleanCategory.LOGS_AND_TEMP,
                            sizeBytes = file2.length(),
                            safetyTag = SafetyTag.SAFE,
                            defaultSelected = true,
                        ),
                        CleanCandidate(
                            id = "dp",
                            path = parentDir.absolutePath,
                            displayName = parentDir.name,
                            category = CleanCategory.EMPTY_FOLDERS,
                            sizeBytes = 0L,
                            safetyTag = SafetyTag.SAFE,
                            defaultSelected = true,
                        ),
                        CleanCandidate(
                            id = "dc",
                            path = childDir.absolutePath,
                            displayName = childDir.name,
                            category = CleanCategory.EMPTY_FOLDERS,
                            sizeBytes = 0L,
                            safetyTag = SafetyTag.SAFE,
                            defaultSelected = true,
                        ),
                    )
                var lastProgress = CleaningProgress()
                val vaultResult =
                    executor.execute(vaultCandidates, DeleteMode.QUARANTINE_TRASH) { progress ->
                        lastProgress = progress
                    }

                assertEquals(4, vaultResult.outcome.succeededCount)
                assertEquals(0, vaultResult.outcome.failedCount)
                assertEquals(4, vaultResult.quarantinedEntities.size)
                assertEquals(4, lastProgress.processedCount)
                assertEquals(4, lastProgress.totalCount)
                assertFalse(file1.exists())
                assertFalse(file2.exists())
                assertFalse(parentDir.exists())
                assertFalse(childDir.exists())

                // Direct permanent mode.
                val permFile = File(sandbox, "perm.log").apply { writeText("gone") }
                val permParent = File(sandbox, "perm_parent").apply { mkdirs() }
                val permChild = File(permParent, "perm_child").apply { mkdirs() }
                val permCandidates =
                    listOf(
                        CleanCandidate(
                            id = "p1",
                            path = permFile.absolutePath,
                            displayName = permFile.name,
                            category = CleanCategory.LOGS_AND_TEMP,
                            sizeBytes = permFile.length(),
                            safetyTag = SafetyTag.SAFE,
                            defaultSelected = true,
                        ),
                        CleanCandidate(
                            id = "pp",
                            path = permParent.absolutePath,
                            displayName = permParent.name,
                            category = CleanCategory.EMPTY_FOLDERS,
                            sizeBytes = 0L,
                            safetyTag = SafetyTag.SAFE,
                            defaultSelected = true,
                        ),
                        CleanCandidate(
                            id = "pc",
                            path = permChild.absolutePath,
                            displayName = permChild.name,
                            category = CleanCategory.EMPTY_FOLDERS,
                            sizeBytes = 0L,
                            safetyTag = SafetyTag.SAFE,
                            defaultSelected = true,
                        ),
                    )
                var lastPermProgress = CleaningProgress()
                val permResult =
                    executor.execute(permCandidates, DeleteMode.DIRECT_PERMANENT) { progress ->
                        lastPermProgress = progress
                    }

                assertEquals(3, permResult.outcome.succeededCount)
                assertEquals(0, permResult.outcome.failedCount)
                assertEquals(0, permResult.quarantinedEntities.size)
                assertEquals(3, lastPermProgress.processedCount)
                assertEquals(3, lastPermProgress.totalCount)
                assertFalse(permFile.exists())
                assertFalse(permParent.exists())
                assertFalse(permChild.exists())
            } finally {
                sandbox.deleteRecursively()
            }
        }
}
