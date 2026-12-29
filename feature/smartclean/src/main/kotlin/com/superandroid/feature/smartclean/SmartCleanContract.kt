package com.superandroid.feature.smartclean

import androidx.compose.runtime.Immutable
import com.superandroid.core.domain.model.ActionPlan
import com.superandroid.core.domain.model.BatteryTelemetry
import com.superandroid.core.domain.model.CleanCandidate
import com.superandroid.core.domain.model.CleanCategory
import com.superandroid.core.domain.model.DeleteMode
import com.superandroid.core.domain.model.DuplicateGroup
import com.superandroid.core.domain.model.ExecutionOutcome
import com.superandroid.core.domain.model.QuarantineItem
import com.superandroid.core.domain.model.ScanStageProgress
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf

enum class SmartCleanPhase {
    HERO,
    SCANNING,
    RESULTS,
    CLEANING,
    COMPLETED,
    ERROR,
}

@Immutable
data class CleaningProgress(
    val processedCount: Int = 0,
    val totalCount: Int = 0,
    val freedBytes: Long = 0L,
    val currentItem: String = "",
)

@Immutable
data class SmartCleanUiState(
    val phase: SmartCleanPhase = SmartCleanPhase.HERO,
    val storageUsedBytes: Long = 0L,
    val storageTotalBytes: Long = 1L,
    val storageFreeBytes: Long = 0L,
    val memoryUsedBytes: Long = 0L,
    val memoryTotalBytes: Long = 1L,
    val battery: BatteryTelemetry = BatteryTelemetry(),
    val deleteMode: DeleteMode = DeleteMode.QUARANTINE_TRASH,
    val includeNearDuplicates: Boolean = false,
    val hasStorageAccess: Boolean = false,
    val showPermissionRationale: Boolean = false,
    val discoveredBytes: Long = 0L,
    val currentScanPath: String = "",
    val stages: ImmutableList<ScanStageProgress> = persistentListOf(),
    val candidates: ImmutableList<CleanCandidate> = persistentListOf(),
    val duplicateGroups: ImmutableList<DuplicateGroup> = persistentListOf(),
    val expandedCategories: ImmutableList<CleanCategory> = persistentListOf(),
    val restrictedPathsCount: Int = 0,
    val skippedSymlinksCount: Int = 0,
    val pendingConfirmationPlan: ActionPlan? = null,
    val cleaningProgress: CleaningProgress = CleaningProgress(),
    val purgeWaveTrigger: Int = 0,
    val lastOutcome: ExecutionOutcome? = null,
    val showFailureInspector: Boolean = false,
    val showVaultSheet: Boolean = false,
    val vaultItems: ImmutableList<QuarantineItem> = persistentListOf(),
    val restoreConflictItem: QuarantineItem? = null,
    val errorMessage: String? = null,
) {
    val selectedCandidates: List<CleanCandidate>
        get() = candidates.filter { it.isSelected }

    val selectedTotalBytes: Long
        get() = selectedCandidates.sumOf { it.sizeBytes }
}

sealed interface SmartCleanEffect {
    data object PlayClick : SmartCleanEffect

    data object PlayTick : SmartCleanEffect

    data object PlayWarning : SmartCleanEffect

    data object PlayCrescendo : SmartCleanEffect

    data object PlaySoftThud : SmartCleanEffect

    data class ShowMessage(val text: String) : SmartCleanEffect
}
