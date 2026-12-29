package com.superandroid.feature.storage

import androidx.compose.runtime.Immutable
import com.superandroid.core.domain.model.FileTypeCategory
import com.superandroid.core.domain.model.ScanStageProgress
import com.superandroid.core.domain.model.StorageNode
import com.superandroid.core.domain.model.StorageVolumeInfo
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.ImmutableMap
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentMapOf

enum class StorageLensPhase {
    HERO,
    SCANNING,
    EXPLORER,
}

enum class StorageLensTab {
    VISUAL_MAP,
    FOLDERS,
    LARGE_FILES,
    FILE_TYPES,
    UNTOUCHED,
}

enum class VisualMapStyle {
    SUNBURST,
    BUBBLES,
}

@Immutable
data class StorageLensUiState(
    val phase: StorageLensPhase = StorageLensPhase.HERO,
    val volumes: ImmutableList<StorageVolumeInfo> = persistentListOf(),
    val selectedVolume: StorageVolumeInfo? = null,
    val activeTab: StorageLensTab = StorageLensTab.VISUAL_MAP,
    val visualMapStyle: VisualMapStyle = VisualMapStyle.SUNBURST,
    val discoveredBytes: Long = 0L,
    val currentPath: String = "",
    val stages: ImmutableList<ScanStageProgress> = persistentListOf(),
    val rootNode: StorageNode? = null,
    val breadcrumbStack: ImmutableList<StorageNode> = persistentListOf(),
    val largestFiles: ImmutableList<StorageNode> = persistentListOf(),
    val untouchedFiles: ImmutableList<StorageNode> = persistentListOf(),
    val typeBreakdown: ImmutableMap<FileTypeCategory, Long> = persistentMapOf(),
    val statusNotice: String? = null,
    val pendingTrashNode: StorageNode? = null,
) {
    val activeNode: StorageNode?
        get() = breadcrumbStack.lastOrNull() ?: rootNode
}
