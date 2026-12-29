package com.superandroid.feature.smartclean

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.superandroid.core.data.db.QuarantineDao
import com.superandroid.core.data.prefs.PreferencesRepository
import com.superandroid.core.data.vault.QuarantineVaultEngine
import com.superandroid.core.data.vault.VaultRestoreResult
import com.superandroid.core.domain.model.CleanCategory
import com.superandroid.core.domain.model.QuarantineItem
import com.superandroid.core.domain.model.RestoreConflictPolicy
import com.superandroid.core.domain.model.ScanStageProgress
import com.superandroid.core.domain.model.ScanStageStatus
import com.superandroid.core.domain.safety.PathSafetyPolicy
import com.superandroid.core.domain.usecase.ActionPlanBuilder
import com.superandroid.core.domain.usecase.DuplicatePipeline
import com.superandroid.core.interop.AndroidSystemInterop
import com.superandroid.core.privilege.PrivilegeCoordinator
import com.superandroid.feature.smartclean.data.SmartCleanExecutor
import com.superandroid.feature.smartclean.data.SmartCleanScanner
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext
import javax.inject.Inject

@HiltViewModel
class SmartCleanViewModel
    @Inject
    internal constructor(
        private val interop: AndroidSystemInterop,
        private val privilegeCoordinator: PrivilegeCoordinator,
        private val pathPolicy: PathSafetyPolicy,
        private val prefsRepo: PreferencesRepository,
        private val vaultEngine: QuarantineVaultEngine,
        private val quarantineDao: QuarantineDao,
        private val scanner: SmartCleanScanner,
    ) : ViewModel() {
        private val _state = MutableStateFlow(SmartCleanUiState())
        val state: StateFlow<SmartCleanUiState> = _state.asStateFlow()

        private val _effects = MutableSharedFlow<SmartCleanEffect>(extraBufferCapacity = 8)
        val effects: SharedFlow<SmartCleanEffect> = _effects.asSharedFlow()

        private val actionMutex = Mutex()
        private var scanJob: Job? = null

        init {
            refreshTelemetry()
            viewModelScope.launch {
                prefsRepo.preferences.collect { prefs ->
                    _state.update {
                        it.copy(
                            deleteMode = prefs.deleteMode,
                            includeNearDuplicates = prefs.includeNearDuplicates,
                        )
                    }
                }
            }
            viewModelScope.launch {
                quarantineDao.observeAll().collect { rows ->
                    val items =
                        rows.map {
                            QuarantineItem(
                                id = it.id,
                                originalPath = it.originalPath,
                                vaultPath = it.vaultPath,
                                displayName = it.displayName,
                                sizeBytes = it.sizeBytes,
                                sha256 = it.sha256,
                                category = runCatching { CleanCategory.valueOf(it.category) }.getOrDefault(CleanCategory.LOGS_AND_TEMP),
                                deletedAtMs = it.deletedAtMs,
                                expiresAtMs = it.expiresAtMs,
                            )
                        }.toImmutableList()
                    _state.update { it.copy(vaultItems = items) }
                }
            }
        }

        fun refreshTelemetry() {
            viewModelScope.launch(Dispatchers.IO) {
                val volumes = interop.queryStorageVolumes()
                val primary = volumes.firstOrNull()
                val (memUsed, memTotal) = interop.readMemoryInfo()
                val battery = interop.readBatteryTelemetry()
                val hasAccess = interop.hasAllFilesAccess()
                _state.update {
                    it.copy(
                        storageUsedBytes = primary?.userUsedBytes ?: 0L,
                        storageTotalBytes = primary?.userTotalBytes?.coerceAtLeast(1L) ?: 1L,
                        storageFreeBytes = primary?.userFreeBytes ?: 0L,
                        memoryUsedBytes = memUsed,
                        memoryTotalBytes = memTotal,
                        battery = battery,
                        hasStorageAccess = hasAccess,
                    )
                }
            }
        }

        fun requestScan() {
            if (!interop.hasAllFilesAccess()) {
                _state.update { it.copy(showPermissionRationale = true) }
                return
            }
            startScan()
        }

        fun dismissPermissionRationale() {
            _state.update { it.copy(showPermissionRationale = false) }
        }

        fun toggleNearDuplicates(enabled: Boolean) {
            viewModelScope.launch {
                prefsRepo.updateIncludeNearDuplicates(enabled)
            }
        }

        fun startScan() {
            if (scanJob?.isActive == true) return
            _effects.tryEmit(SmartCleanEffect.PlayClick)
            val initialStages =
                listOf(
                    ScanStageProgress("caches", "sc_stage_caches", "", ScanStageStatus.ACTIVE),
                    ScanStageProgress("corpses", "sc_stage_corpses", "", ScanStageStatus.PENDING),
                    ScanStageProgress("messenger", "sc_stage_messenger", "", ScanStageStatus.PENDING),
                    ScanStageProgress("apks", "sc_stage_apks", "", ScanStageStatus.PENDING),
                    ScanStageProgress("duplicates", "sc_stage_duplicates", "", ScanStageStatus.PENDING),
                ).toImmutableList()

            _state.update {
                it.copy(
                    phase = SmartCleanPhase.SCANNING,
                    discoveredBytes = 0L,
                    currentScanPath = "",
                    stages = initialStages,
                    candidates = persistentListOf(),
                    duplicateGroups = persistentListOf(),
                    lastOutcome = null,
                    errorMessage = null,
                )
            }

            scanJob =
                viewModelScope.launch {
                    try {
                        val snapshot =
                            scanner.runScan(
                                onWalkProgress = { path, bytes ->
                                    _state.update { it.copy(currentScanPath = path, discoveredBytes = bytes) }
                                },
                                onStageUpdate = ::markStage,
                            )
                        _state.update {
                            it.copy(
                                phase = SmartCleanPhase.RESULTS,
                                discoveredBytes = snapshot.totalDiscoveredBytes,
                                candidates = snapshot.candidates.toImmutableList(),
                                duplicateGroups = snapshot.duplicateGroups.toImmutableList(),
                                restrictedPathsCount = snapshot.restrictedPathsCount,
                                skippedSymlinksCount = snapshot.skippedSymlinksCount,
                                expandedCategories = snapshot.expandedCategories.toImmutableList(),
                            )
                        }
                    } catch (_: CancellationException) {
                        _effects.tryEmit(SmartCleanEffect.PlaySoftThud)
                        _state.update { it.copy(phase = SmartCleanPhase.HERO) }
                    } catch (e: Exception) {
                        _state.update {
                            it.copy(
                                phase = SmartCleanPhase.ERROR,
                                errorMessage = e.message ?: "Scan failed",
                            )
                        }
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
            bytes: Long,
            count: Int,
        ) {
            _state.update { st ->
                val updated = st.stages.toMutableList()
                if (index in updated.indices) {
                    updated[index] =
                        updated[index].copy(
                            status = status,
                            discoveredBytes = bytes,
                            itemCount = count,
                        )
                }
                st.copy(stages = updated.toImmutableList())
            }
        }

        fun toggleCategoryExpanded(category: CleanCategory) {
            _state.update { st ->
                val next = st.expandedCategories.toMutableList()
                if (category in next) next.remove(category) else next.add(category)
                st.copy(expandedCategories = next.toImmutableList())
            }
        }

        fun toggleCandidate(candidateId: String) {
            _effects.tryEmit(SmartCleanEffect.PlayTick)
            val current = _state.value
            val target = current.candidates.firstOrNull { it.id == candidateId } ?: return
            val newSelected = !target.isSelected

            // Enforce duplicate keep-one invariant.
            if (target.duplicateGroupId != null && newSelected) {
                val siblings = current.candidates.filter { it.duplicateGroupId == target.duplicateGroupId }
                if (!DuplicatePipeline.canToggleSelection(siblings, candidateId, true)) {
                    _effects.tryEmit(SmartCleanEffect.ShowMessage("At least one copy must remain unselected."))
                    _effects.tryEmit(SmartCleanEffect.PlaySoftThud)
                    return
                }
            }

            val updated =
                current.candidates.map {
                    if (it.id == candidateId) it.copy(isSelected = newSelected) else it
                }.toImmutableList()
            _state.update { it.copy(candidates = updated) }
        }

        fun requestCleanConfirmation() {
            val st = _state.value
            val plan =
                ActionPlanBuilder.buildCleanPlan(
                    title = "Smart Clean",
                    candidates = st.candidates,
                    deleteMode = st.deleteMode,
                    policy = pathPolicy,
                )
            if (plan.itemCount == 0) return
            _effects.tryEmit(SmartCleanEffect.PlayWarning)
            _state.update { it.copy(pendingConfirmationPlan = plan) }
        }

        fun cancelConfirmation() {
            _state.update { it.copy(pendingConfirmationPlan = null) }
        }

        fun executeConfirmedClean() {
            val plan = _state.value.pendingConfirmationPlan ?: return
            if (!actionMutex.tryLock()) return

            val selected = _state.value.selectedCandidates
            _state.update {
                it.copy(
                    pendingConfirmationPlan = null,
                    phase = SmartCleanPhase.CLEANING,
                    cleaningProgress = CleaningProgress(totalCount = selected.size),
                )
            }
            viewModelScope.launch {
                try {
                    val executor =
                        SmartCleanExecutor(
                            pathPolicy = pathPolicy,
                            vaultEngine = vaultEngine,
                            trimAllAppCaches = privilegeCoordinator::trimAllAppCaches,
                        )
                    val result =
                        withContext(Dispatchers.IO) {
                            val batch =
                                executor.execute(selected, plan.deleteMode) { progress ->
                                    _state.update { it.copy(cleaningProgress = progress) }
                                }
                            batch.quarantinedEntities.chunked(200).forEach { chunk ->
                                quarantineDao.insertAll(chunk)
                            }
                            batch
                        }

                    refreshTelemetry()
                    _effects.tryEmit(SmartCleanEffect.PlayCrescendo)
                    _state.update {
                        it.copy(
                            phase = SmartCleanPhase.COMPLETED,
                            cleaningProgress = CleaningProgress(),
                            purgeWaveTrigger = it.purgeWaveTrigger + 1,
                            lastOutcome = result.outcome,
                        )
                    }
                } catch (e: Exception) {
                    _state.update {
                        it.copy(
                            phase = SmartCleanPhase.ERROR,
                            cleaningProgress = CleaningProgress(),
                            errorMessage = e.message ?: "Cleanup failed",
                        )
                    }
                } finally {
                    actionMutex.unlock()
                }
            }
        }

        fun toggleVaultSheet(show: Boolean) {
            _state.update { it.copy(showVaultSheet = show) }
        }

        fun toggleFailureInspector(show: Boolean) {
            _state.update { it.copy(showFailureInspector = show) }
        }

        fun restoreVaultItem(
            item: QuarantineItem,
            policy: RestoreConflictPolicy = RestoreConflictPolicy.ASK,
        ) {
            viewModelScope.launch(Dispatchers.IO) {
                when (vaultEngine.restoreFromVault(item, policy)) {
                    is VaultRestoreResult.Restored -> {
                        quarantineDao.deleteById(item.id)
                        _state.update { it.copy(restoreConflictItem = null) }
                        refreshTelemetry()
                    }
                    is VaultRestoreResult.ConflictDetected -> {
                        _state.update { it.copy(restoreConflictItem = item) }
                    }
                    is VaultRestoreResult.Skipped -> {
                        _state.update { it.copy(restoreConflictItem = null) }
                    }
                    is VaultRestoreResult.Failed -> {
                        _state.update { it.copy(restoreConflictItem = null) }
                    }
                }
            }
        }

        fun dismissRestoreConflict() {
            _state.update { it.copy(restoreConflictItem = null) }
        }

        fun deleteVaultItemNow(item: QuarantineItem) {
            viewModelScope.launch(Dispatchers.IO) {
                if (vaultEngine.deletePermanently(item)) {
                    quarantineDao.deleteById(item.id)
                }
            }
        }

        fun emptyVault() {
            viewModelScope.launch(Dispatchers.IO) {
                _state.value.vaultItems.forEach { vaultEngine.deletePermanently(it) }
                quarantineDao.deleteAll()
            }
        }

        fun returnToHero() {
            refreshTelemetry()
            _state.update { it.copy(phase = SmartCleanPhase.HERO, lastOutcome = null) }
        }
    }
