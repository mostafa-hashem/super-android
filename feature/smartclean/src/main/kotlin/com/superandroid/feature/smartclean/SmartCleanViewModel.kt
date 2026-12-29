package com.superandroid.feature.smartclean

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.superandroid.core.data.db.ExclusionDao
import com.superandroid.core.data.db.QuarantineDao
import com.superandroid.core.data.db.QuarantineItemEntity
import com.superandroid.core.data.db.ScanHistoryDao
import com.superandroid.core.data.db.ScanHistoryEntity
import com.superandroid.core.data.prefs.PreferencesRepository
import com.superandroid.core.data.vault.QuarantineVaultEngine
import com.superandroid.core.data.vault.VaultMoveResult
import com.superandroid.core.data.vault.VaultRestoreResult
import com.superandroid.core.domain.model.ActionPlan
import com.superandroid.core.domain.model.BatteryTelemetry
import com.superandroid.core.domain.model.CleanCandidate
import com.superandroid.core.domain.model.CleanCategory
import com.superandroid.core.domain.model.DeleteMode
import com.superandroid.core.domain.model.DuplicateGroup
import com.superandroid.core.domain.model.ExecutionOutcome
import com.superandroid.core.domain.model.FailureEntry
import com.superandroid.core.domain.model.PrivilegeCapability
import com.superandroid.core.domain.model.QuarantineItem
import com.superandroid.core.domain.model.RestoreConflictPolicy
import com.superandroid.core.domain.model.SafetyTag
import com.superandroid.core.domain.model.ScanStageProgress
import com.superandroid.core.domain.model.ScanStageStatus
import com.superandroid.core.domain.safety.PathSafetyPolicy
import com.superandroid.core.domain.usecase.ActionPlanBuilder
import com.superandroid.core.domain.usecase.ApkClassifier
import com.superandroid.core.domain.usecase.CorpseMatcher
import com.superandroid.core.domain.usecase.DuplicateArchiveMatcher
import com.superandroid.core.domain.usecase.DuplicatePipeline
import com.superandroid.core.domain.usecase.MessengerRulesEngine
import com.superandroid.core.interop.AndroidSystemInterop
import com.superandroid.core.interop.SymlinkSafeFileWalker
import com.superandroid.core.privilege.PrivilegeCoordinator
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.collections.immutable.ImmutableList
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
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
import javax.inject.Inject

enum class SmartCleanPhase {
    HERO,
    SCANNING,
    RESULTS,
    CLEANING,
    COMPLETED,
    ERROR,
}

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

@HiltViewModel
class SmartCleanViewModel
    @Inject
    constructor(
        private val interop: AndroidSystemInterop,
        private val privilegeCoordinator: PrivilegeCoordinator,
        private val pathPolicy: PathSafetyPolicy,
        private val prefsRepo: PreferencesRepository,
        private val vaultEngine: QuarantineVaultEngine,
        private val quarantineDao: QuarantineDao,
        private val exclusionDao: ExclusionDao,
        private val scanHistoryDao: ScanHistoryDao,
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
            val volumes = interop.queryStorageVolumes()
            val primary = volumes.firstOrNull()
            val (memUsed, memTotal) = interop.readMemoryInfo()
            val battery = interop.readBatteryTelemetry()
            _state.update {
                it.copy(
                    storageUsedBytes = primary?.userUsedBytes ?: 0L,
                    storageTotalBytes = primary?.userTotalBytes?.coerceAtLeast(1L) ?: 1L,
                    storageFreeBytes = primary?.userFreeBytes ?: 0L,
                    memoryUsedBytes = memUsed,
                    memoryTotalBytes = memTotal,
                    battery = battery,
                    hasStorageAccess = interop.hasAllFilesAccess(),
                )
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
                        runRealScan()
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

        private suspend fun runRealScan() =
            withContext(Dispatchers.IO) {
                val prefs = prefsRepo.preferences.first()
                val exclusions = exclusionDao.getAll()
                val excludedPaths = exclusions.filter { it.kind == "PATH" }.map { it.value }.toSet()
                val excludedPkgs = exclusions.filter { it.kind == "PACKAGE" }.map { it.value }.toSet()
                val primaryRoot = interop.queryStorageVolumes().firstOrNull()?.rootPath ?: "/storage/emulated/0"

                val walker = SymlinkSafeFileWalker(pathPolicy)
                val walk =
                    walker.walkVolume(primaryRoot, maxDepth = 9) { path, totalBytes ->
                        _state.update { it.copy(currentScanPath = path, discoveredBytes = totalBytes.coerceAtLeast(0L)) }
                    }

                val discovered = mutableListOf<CleanCandidate>()
                // Stage 1: App Caches, Logs, Temp, Thumbnails, Empty Folders.
                val appInv = interop.queryAppInventory()
                collectStage1Junk(primaryRoot, appInv, walk, excludedPaths, discovered)
                markStage(0, ScanStageStatus.COMPLETED, discovered.sumOf { it.sizeBytes }, discovered.size)
                markStage(1, ScanStageStatus.ACTIVE, 0L, 0)

                // Stage 2: Orphaned Corpses across ALL user/work/dual profiles.
                val corpses = collectCorpses(primaryRoot, excludedPaths, excludedPkgs)
                discovered.addAll(corpses)
                markStage(1, ScanStageStatus.COMPLETED, corpses.sumOf { it.sizeBytes }, corpses.size)
                markStage(2, ScanStageStatus.ACTIVE, 0L, 0)

                // Stage 3: Social & Messenger cleaner.
                val messengerItems =
                    walk.allFiles.mapNotNull { file ->
                        if (isExcluded(file.path, excludedPaths)) return@mapNotNull null
                        MessengerRulesEngine.classifyPath(file.path, file.sizeBytes, file.lastModifiedMs, file.name)
                    }
                discovered.addAll(messengerItems)
                markStage(2, ScanStageStatus.COMPLETED, messengerItems.sumOf { it.sizeBytes }, messengerItems.size)
                markStage(3, ScanStageStatus.ACTIVE, 0L, 0)

                // Stage 4: Obsolete / Installed APKs & Large Forgotten Files.
                val (apkItems, largeOld) = collectApksAndLargeFiles(appInv, walk, prefs, excludedPaths)
                discovered.addAll(apkItems)
                discovered.addAll(largeOld)
                markStage(
                    3,
                    ScanStageStatus.COMPLETED,
                    apkItems.sumOf { it.sizeBytes } + largeOld.sumOf { it.sizeBytes },
                    apkItems.size + largeOld.size,
                )
                markStage(4, ScanStageStatus.ACTIVE, 0L, 0)

                // Stage 5: Exact Duplicates & Extracted Archives.
                val dupDescriptors =
                    walk.allFiles
                        .filter { it.sizeBytes >= 16_384L && !isExcluded(it.path, excludedPaths) }
                        .map { DuplicatePipeline.FileDescriptor(it.path, it.name, it.sizeBytes, it.lastModifiedMs) }
                val dupGroups = DuplicatePipeline.detectExactDuplicates(dupDescriptors)
                val dupCandidates = dupGroups.flatMap { it.files }
                discovered.addAll(dupCandidates)

                val archives =
                    walk.allFiles
                        .filter {
                            val lower = it.name.lowercase()
                            lower.endsWith(".zip") || lower.endsWith(".rar") || lower.endsWith(".7z") || lower.endsWith(".tar.gz")
                        }
                        .map { DuplicateArchiveMatcher.ArchiveEntry(it.path, it.parentPath, it.name, it.sizeBytes, it.lastModifiedMs) }
                val siblingSizes = walk.rootNode.children.filter { it.isDirectory }.associate { it.path to it.sizeBytes }
                val archiveMatches = DuplicateArchiveMatcher.findExtractedArchives(archives, siblingSizes)
                discovered.addAll(archiveMatches)
                markStage(4, ScanStageStatus.COMPLETED, dupCandidates.sumOf { it.sizeBytes }, dupGroups.size)

                val totalDiscovered = discovered.sumOf { it.sizeBytes }
                scanHistoryDao.insert(
                    ScanHistoryEntity(
                        id = UUID.randomUUID().toString(),
                        mode = "SMART_CLEAN",
                        discoveredBytes = totalDiscovered,
                        freedBytes = 0L,
                        itemCount = discovered.size,
                        timestampMs = System.currentTimeMillis(),
                    ),
                )

                _state.update {
                    it.copy(
                        phase = SmartCleanPhase.RESULTS,
                        discoveredBytes = totalDiscovered,
                        candidates = discovered.toImmutableList(),
                        duplicateGroups = dupGroups.toImmutableList(),
                        restrictedPathsCount = walk.restrictedPaths.size,
                        skippedSymlinksCount = walk.skippedSymlinks,
                        expandedCategories =
                            CleanCategory.entries.filter { cat ->
                                discovered.any { c -> c.category == cat && c.safetyTag == SafetyTag.SAFE }
                            }.toImmutableList(),
                    )
                }
            }

        private fun collectStage1Junk(
            primaryRoot: String,
            appInv: List<com.superandroid.core.domain.model.AppInventoryItem>,
            walk: SymlinkSafeFileWalker.WalkResult,
            excludedPaths: Set<String>,
            out: MutableList<CleanCandidate>,
        ) {
            val totalAppCache = appInv.sumOf { it.storage.cacheBytes }
            if (totalAppCache > 0L && privilegeCoordinator.supports(PrivilegeCapability.CLEAR_ALL_CACHES_INSTANT)) {
                out +=
                    CleanCandidate(
                        id = "app_cache:all",
                        path = "$primaryRoot/Android/data",
                        displayName = "System & App Caches",
                        category = CleanCategory.APP_CACHES,
                        sizeBytes = totalAppCache,
                        safetyTag = SafetyTag.SAFE,
                        defaultSelected = true,
                        isSelected = true,
                        detailHint = "Cleared via pm trim-caches",
                    )
            }
            for (file in walk.allFiles) {
                if (isExcluded(file.path, excludedPaths)) continue
                val lower = file.path.lowercase()
                val ext = file.name.substringAfterLast('.', "").lowercase()
                when {
                    ext in setOf("log", "tmp", "temp") || lower.contains("/tombstones/") -> {
                        out +=
                            CleanCandidate(
                                id = "log:${file.path}",
                                path = file.path,
                                displayName = file.name,
                                category = CleanCategory.LOGS_AND_TEMP,
                                sizeBytes = file.sizeBytes,
                                lastModifiedMs = file.lastModifiedMs,
                                safetyTag = SafetyTag.SAFE,
                                defaultSelected = true,
                                isSelected = true,
                                detailHint = file.parentPath,
                            )
                    }
                    lower.contains("/.thumbnails/") -> {
                        out +=
                            CleanCandidate(
                                id = "thumb:${file.path}",
                                path = file.path,
                                displayName = file.name,
                                category = CleanCategory.THUMBNAILS,
                                sizeBytes = file.sizeBytes,
                                lastModifiedMs = file.lastModifiedMs,
                                safetyTag = SafetyTag.SAFE,
                                defaultSelected = true,
                                isSelected = true,
                                detailHint = "Regenerated automatically by Gallery",
                            )
                    }
                }
            }
            walk.emptyDirs.take(250).forEach { dir ->
                if (!isExcluded(dir, excludedPaths) && !File(dir, ".nomedia").exists()) {
                    out +=
                        CleanCandidate(
                            id = "empty:$dir",
                            path = dir,
                            displayName = dir.substringAfterLast('/'),
                            category = CleanCategory.EMPTY_FOLDERS,
                            sizeBytes = 0L,
                            safetyTag = SafetyTag.SAFE,
                            defaultSelected = true,
                            isSelected = true,
                            detailHint = dir,
                        )
                }
            }
        }

        private fun collectCorpses(
            primaryRoot: String,
            excludedPaths: Set<String>,
            excludedPkgs: Set<String>,
        ): List<CleanCandidate> {
            val allProfilePkgs = interop.queryAllProfilesPackageNames()
            val androidDataDir = File("$primaryRoot/Android/data")
            val corpseFolders =
                androidDataDir.listFiles()?.filter { it.isDirectory }?.map {
                    CorpseMatcher.FolderEntry(it.absolutePath, it.name, 0L, it.lastModified(), true)
                } ?: emptyList()
            return CorpseMatcher.findCorpseCandidates(corpseFolders, allProfilePkgs, excludedPaths, excludedPkgs)
        }

        private fun collectApksAndLargeFiles(
            appInv: List<com.superandroid.core.domain.model.AppInventoryItem>,
            walk: SymlinkSafeFileWalker.WalkResult,
            prefs: com.superandroid.core.data.prefs.UserPreferences,
            excludedPaths: Set<String>,
        ): Pair<List<CleanCandidate>, List<CleanCandidate>> {
            val installedVersions = appInv.associate { it.packageName to ApkClassifier.InstalledVersion(it.versionCode, null) }
            val apkItems =
                walk.allFiles
                    .filter { it.name.endsWith(".apk", ignoreCase = true) && !isExcluded(it.path, excludedPaths) }
                    .map { file ->
                        val (pkg, ver, corrupt) = interop.inspectArchiveApk(file.path)
                        ApkClassifier.classify(
                            ApkClassifier.DiscoveredApk(
                                file.path,
                                file.name,
                                file.sizeBytes,
                                file.lastModifiedMs,
                                pkg,
                                ver,
                                null,
                                corrupt,
                            ),
                            installedVersions,
                        )
                    }
            val largeThresholdBytes = prefs.largeFileThresholdMb * 1024L * 1024L
            val oldCutoffMs = System.currentTimeMillis() - prefs.oldFileAgeDays * 86_400_000L
            val largeOld =
                walk.allFiles
                    .filter {
                        it.sizeBytes >= largeThresholdBytes &&
                            it.lastModifiedMs in 1..oldCutoffMs &&
                            !isExcluded(it.path, excludedPaths)
                    }
                    .take(100)
                    .map {
                        CleanCandidate(
                            id = "large:${it.path}",
                            path = it.path,
                            displayName = it.name,
                            category = CleanCategory.LARGE_OLD_FILES,
                            sizeBytes = it.sizeBytes,
                            lastModifiedMs = it.lastModifiedMs,
                            safetyTag = SafetyTag.REVIEW,
                            defaultSelected = false,
                            isSelected = false,
                            detailHint = it.parentPath,
                        )
                    }
            return apkItems to largeOld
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

        private fun isExcluded(
            path: String,
            excludedPaths: Set<String>,
        ): Boolean {
            val lower = path.lowercase()
            return excludedPaths.any { ex -> lower == ex.lowercase() || lower.startsWith("${ex.lowercase()}/") }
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

            _state.update { it.copy(pendingConfirmationPlan = null, phase = SmartCleanPhase.CLEANING) }
            viewModelScope.launch {
                try {
                    val selected = _state.value.selectedCandidates
                    var succeeded = 0
                    var skipped = 0
                    var failed = 0
                    var freed = 0L
                    val failures = mutableListOf<FailureEntry>()

                    withContext(Dispatchers.IO) {
                        for (candidate in selected) {
                            try {
                                if (candidate.category == CleanCategory.APP_CACHES) {
                                    if (privilegeCoordinator.trimAllAppCaches()) {
                                        succeeded++
                                        freed += candidate.sizeBytes
                                    } else {
                                        skipped++
                                    }
                                    continue
                                }

                                if (!pathPolicy.evaluateDeletion(candidate.path).isAllowed) {
                                    skipped++
                                    continue
                                }

                                val file = File(candidate.path)
                                if (!file.exists()) {
                                    skipped++
                                    continue
                                }

                                if (plan.deleteMode == DeleteMode.DIRECT_PERMANENT) {
                                    val deleted = if (file.isDirectory) file.deleteRecursively() else file.delete()
                                    if (deleted && !file.exists()) {
                                        succeeded++
                                        freed += candidate.sizeBytes
                                    } else {
                                        failed++
                                        failures += FailureEntry(candidate.path, "Locked or permission denied")
                                    }
                                } else {
                                    when (val res = vaultEngine.moveToVault(file, candidate.category)) {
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
                                            succeeded++
                                            freed += res.item.sizeBytes
                                        }
                                        is VaultMoveResult.InsufficientSpace -> {
                                            failed++
                                            failures += FailureEntry(candidate.path, "Insufficient space for Quarantine Vault")
                                        }
                                        is VaultMoveResult.Failed -> {
                                            failed++
                                            failures += FailureEntry(candidate.path, res.reason)
                                        }
                                    }
                                }
                            } catch (e: Exception) {
                                failed++
                                failures += FailureEntry(candidate.path, e.message ?: "Cleanup failed")
                            }
                        }
                    }

                    refreshTelemetry()
                    _effects.tryEmit(SmartCleanEffect.PlayCrescendo)
                    _state.update {
                        it.copy(
                            phase = SmartCleanPhase.COMPLETED,
                            purgeWaveTrigger = it.purgeWaveTrigger + 1,
                            lastOutcome =
                                ExecutionOutcome(
                                    succeededCount = succeeded,
                                    skippedCount = skipped,
                                    failedCount = failed,
                                    freedBytes = freed,
                                    failures = failures.toImmutableList(),
                                ),
                        )
                    }
                } catch (e: Exception) {
                    _state.update {
                        it.copy(
                            phase = SmartCleanPhase.ERROR,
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
