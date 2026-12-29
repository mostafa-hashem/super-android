package com.superandroid.feature.storage

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.superandroid.core.data.db.ExclusionDao
import com.superandroid.core.data.db.ExclusionRuleEntity
import com.superandroid.core.data.db.QuarantineDao
import com.superandroid.core.data.db.QuarantineItemEntity
import com.superandroid.core.data.vault.QuarantineVaultEngine
import com.superandroid.core.data.vault.VaultMoveResult
import com.superandroid.core.domain.model.CleanCategory
import com.superandroid.core.domain.model.FileTypeCategory
import com.superandroid.core.domain.model.ScanStageProgress
import com.superandroid.core.domain.model.ScanStageStatus
import com.superandroid.core.domain.model.StorageNode
import com.superandroid.core.domain.model.StorageVolumeInfo
import com.superandroid.core.domain.safety.PathSafetyPolicy
import com.superandroid.core.interop.AndroidSystemInterop
import com.superandroid.core.interop.SymlinkSafeFileWalker
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.ImmutableMap
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentMapOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.collections.immutable.toImmutableMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
import javax.inject.Inject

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

@HiltViewModel
class StorageLensViewModel
    @Inject
    constructor(
        private val interop: AndroidSystemInterop,
        private val pathPolicy: PathSafetyPolicy,
        private val vaultEngine: QuarantineVaultEngine,
        private val quarantineDao: QuarantineDao,
        private val exclusionDao: ExclusionDao,
    ) : ViewModel() {
        private val _state = MutableStateFlow(StorageLensUiState())
        val state: StateFlow<StorageLensUiState> = _state.asStateFlow()
        private var scanJob: Job? = null

        init {
            refreshVolumes()
            viewModelScope.launch {
                interop.observeVolumeEjectEvents().collect { ejectedPath ->
                    val activeRoot = _state.value.selectedVolume?.rootPath
                    if (activeRoot != null && (ejectedPath.isEmpty() || activeRoot.startsWith(ejectedPath))) {
                        cancelScan()
                        refreshVolumes()
                        _state.update {
                            it.copy(
                                phase = StorageLensPhase.HERO,
                                statusNotice = "Storage volume was ejected — scan stopped safely.",
                            )
                        }
                    }
                }
            }
        }

        fun refreshVolumes() {
            val vols = interop.queryStorageVolumes()
            _state.update {
                it.copy(
                    volumes = vols.toImmutableList(),
                    selectedVolume = it.selectedVolume?.takeIf { sel -> vols.any { v -> v.id == sel.id } } ?: vols.firstOrNull(),
                )
            }
        }

        fun selectVolume(volume: StorageVolumeInfo) {
            _state.update { it.copy(selectedVolume = volume, statusNotice = null) }
        }

        fun selectTab(tab: StorageLensTab) {
            _state.update { it.copy(activeTab = tab) }
        }

        fun toggleVisualMapStyle() {
            _state.update {
                it.copy(
                    visualMapStyle =
                        if (it.visualMapStyle == VisualMapStyle.SUNBURST) {
                            VisualMapStyle.BUBBLES
                        } else {
                            VisualMapStyle.SUNBURST
                        },
                )
            }
        }

        fun startMap() {
            val vol = _state.value.selectedVolume ?: return
            if (scanJob?.isActive == true) return
            val stages =
                listOf(
                    ScanStageProgress("layout", "storage_stage_layout", "", ScanStageStatus.ACTIVE),
                    ScanStageProgress("folders", "storage_stage_folders", "", ScanStageStatus.PENDING),
                    ScanStageProgress("sizing", "storage_stage_sizing", "", ScanStageStatus.PENDING),
                    ScanStageProgress("ranking", "storage_stage_ranking", "", ScanStageStatus.PENDING),
                ).toImmutableList()

            _state.update {
                it.copy(
                    phase = StorageLensPhase.SCANNING,
                    discoveredBytes = 0L,
                    currentPath = vol.rootPath,
                    stages = stages,
                    statusNotice = null,
                )
            }

            scanJob =
                viewModelScope.launch {
                    try {
                        val walk =
                            withContext(Dispatchers.IO) {
                                markStage(0, ScanStageStatus.COMPLETED)
                                markStage(1, ScanStageStatus.ACTIVE)
                                val walker = SymlinkSafeFileWalker(pathPolicy, maxConcurrency = 4)
                                val res =
                                    walker.walkVolume(vol.rootPath, maxDepth = 10) { path, bytes ->
                                        _state.update { it.copy(currentPath = path, discoveredBytes = bytes) }
                                    }
                                markStage(1, ScanStageStatus.COMPLETED)
                                markStage(2, ScanStageStatus.COMPLETED)
                                markStage(3, ScanStageStatus.ACTIVE)
                                res
                            }

                        val now = System.currentTimeMillis()
                        val untouchedCutoff = now - 90L * 86_400_000L
                        val large =
                            walk.allFiles
                                .sortedByDescending { it.sizeBytes }
                                .take(120)
                                .map {
                                    StorageNode(
                                        path = it.path,
                                        name = it.name,
                                        sizeBytes = it.sizeBytes,
                                        logicalBytes = it.logicalBytes,
                                        isDirectory = false,
                                        lastModifiedMs = it.lastModifiedMs,
                                        typeCategory = it.typeCategory,
                                    )
                                }.toImmutableList()

                        val untouched =
                            walk.allFiles
                                .filter { it.lastModifiedMs in 1..untouchedCutoff }
                                .sortedByDescending { it.sizeBytes }
                                .take(120)
                                .map {
                                    StorageNode(
                                        path = it.path,
                                        name = it.name,
                                        sizeBytes = it.sizeBytes,
                                        logicalBytes = it.logicalBytes,
                                        isDirectory = false,
                                        lastModifiedMs = it.lastModifiedMs,
                                        typeCategory = it.typeCategory,
                                    )
                                }.toImmutableList()

                        val types =
                            walk.allFiles
                                .groupBy { it.typeCategory }
                                .mapValues { (_, list) -> list.sumOf { it.sizeBytes } }
                                .toImmutableMap()

                        markStage(3, ScanStageStatus.COMPLETED)
                        _state.update {
                            it.copy(
                                phase = StorageLensPhase.EXPLORER,
                                rootNode = walk.rootNode,
                                breadcrumbStack = listOf(walk.rootNode).toImmutableList(),
                                largestFiles = large,
                                untouchedFiles = untouched,
                                typeBreakdown = types,
                                discoveredBytes = walk.rootNode.sizeBytes,
                            )
                        }
                    } catch (_: CancellationException) {
                        _state.update { it.copy(phase = StorageLensPhase.HERO) }
                    } catch (e: Exception) {
                        _state.update { it.copy(phase = StorageLensPhase.HERO, statusNotice = e.message ?: "Scan failed") }
                    }
                }
        }

        fun cancelScan() {
            scanJob?.cancel()
            scanJob = null
        }

        private fun markStage(
            index: Int,
            status: ScanStageStatus,
        ) {
            _state.update { st ->
                val next = st.stages.toMutableList()
                if (index in next.indices) {
                    next[index] = next[index].copy(status = status)
                }
                st.copy(stages = next.toImmutableList())
            }
        }

        fun drillDown(node: StorageNode) {
            if (!node.isDirectory) return
            _state.update { st ->
                st.copy(breadcrumbStack = (st.breadcrumbStack + node).toImmutableList())
            }
        }

        fun navigateToBreadcrumb(index: Int) {
            _state.update { st ->
                if (index in st.breadcrumbStack.indices) {
                    st.copy(breadcrumbStack = st.breadcrumbStack.take(index + 1).toImmutableList())
                } else {
                    st
                }
            }
        }

        fun navigateUp() {
            _state.update { st ->
                if (st.breadcrumbStack.size > 1) {
                    st.copy(breadcrumbStack = st.breadcrumbStack.dropLast(1).toImmutableList())
                } else {
                    st
                }
            }
        }

        fun addToWhitelist(node: StorageNode) {
            viewModelScope.launch(Dispatchers.IO) {
                exclusionDao.insert(
                    ExclusionRuleEntity(
                        id = UUID.randomUUID().toString(),
                        kind = "PATH",
                        value = node.path,
                        label = node.name,
                        createdAtMs = System.currentTimeMillis(),
                    ),
                )
                _state.update { it.copy(statusNotice = "Excluded: ${node.name}") }
            }
        }

        fun requestMoveToTrash(node: StorageNode) {
            if (!pathPolicy.evaluateDeletion(node.path).isAllowed) {
                _state.update { it.copy(statusNotice = "Protected path cannot be deleted.") }
                return
            }
            _state.update { it.copy(pendingTrashNode = node) }
        }

        fun cancelTrash() {
            _state.update { it.copy(pendingTrashNode = null) }
        }

        fun confirmMoveToTrash() {
            val node = _state.value.pendingTrashNode ?: return
            _state.update { it.copy(pendingTrashNode = null) }
            viewModelScope.launch(Dispatchers.IO) {
                val file = File(node.path)
                if (!file.exists()) return@launch
                when (val res = vaultEngine.moveToVault(file, CleanCategory.LARGE_OLD_FILES)) {
                    is VaultMoveResult.Success -> {
                        quarantineDao.insert(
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
                            ),
                        )
                        _state.update { it.copy(statusNotice = "Moved ${node.name} to Quarantine Vault.") }
                        startMap()
                    }
                    is VaultMoveResult.InsufficientSpace -> {
                        _state.update { it.copy(statusNotice = "Insufficient free space for Quarantine Vault.") }
                    }
                    is VaultMoveResult.Failed -> {
                        _state.update { it.copy(statusNotice = res.reason) }
                    }
                }
            }
        }

        fun dismissNotice() {
            _state.update { it.copy(statusNotice = null) }
        }
    }
