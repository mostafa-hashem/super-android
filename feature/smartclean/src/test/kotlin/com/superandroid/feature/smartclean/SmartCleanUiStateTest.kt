package com.superandroid.feature.smartclean

import com.superandroid.core.domain.model.CleanCandidate
import com.superandroid.core.domain.model.CleanCategory
import com.superandroid.core.domain.model.SafetyTag
import com.superandroid.core.domain.usecase.DuplicatePipeline
import kotlinx.collections.immutable.persistentListOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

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
}
