package com.superandroid.feature.smartclean.data

import com.superandroid.core.data.db.ExclusionDao
import com.superandroid.core.data.db.ScanHistoryDao
import com.superandroid.core.data.db.ScanHistoryEntity
import com.superandroid.core.data.prefs.PreferencesRepository
import com.superandroid.core.data.prefs.UserPreferences
import com.superandroid.core.domain.model.AppInventoryItem
import com.superandroid.core.domain.model.CleanCandidate
import com.superandroid.core.domain.model.CleanCategory
import com.superandroid.core.domain.model.DuplicateGroup
import com.superandroid.core.domain.model.PrivilegeCapability
import com.superandroid.core.domain.model.SafetyTag
import com.superandroid.core.domain.model.ScanStageStatus
import com.superandroid.core.domain.safety.PathSafetyPolicy
import com.superandroid.core.domain.usecase.ApkClassifier
import com.superandroid.core.domain.usecase.CorpseMatcher
import com.superandroid.core.domain.usecase.DuplicateArchiveMatcher
import com.superandroid.core.domain.usecase.DuplicatePipeline
import com.superandroid.core.domain.usecase.MessengerRulesEngine
import com.superandroid.core.interop.AndroidSystemInterop
import com.superandroid.core.interop.SymlinkSafeFileWalker
import com.superandroid.core.privilege.PrivilegeCoordinator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
import javax.inject.Inject

internal data class ScanSnapshot(
    val totalDiscoveredBytes: Long,
    val candidates: List<CleanCandidate>,
    val duplicateGroups: List<DuplicateGroup>,
    val restrictedPathsCount: Int,
    val skippedSymlinksCount: Int,
    val expandedCategories: List<CleanCategory>,
)

/**
 * Coordinates the 5-stage Smart Clean discovery pipeline off the main thread while honoring
 * exclusions, symlink boundaries, and safe opt-in defaults.
 */
internal class SmartCleanScanner
    @Inject
    constructor(
        private val interop: AndroidSystemInterop,
        private val privilegeCoordinator: PrivilegeCoordinator,
        private val pathPolicy: PathSafetyPolicy,
        private val prefsRepo: PreferencesRepository,
        private val exclusionDao: ExclusionDao,
        private val scanHistoryDao: ScanHistoryDao,
    ) {
        suspend fun runScan(
            onWalkProgress: (path: String, bytes: Long) -> Unit,
            onStageUpdate: (index: Int, status: ScanStageStatus, bytes: Long, count: Int) -> Unit,
        ): ScanSnapshot =
            withContext(Dispatchers.IO) {
                val prefs = prefsRepo.preferences.first()
                val exclusions = exclusionDao.getAll()
                val excludedPaths = exclusions.filter { it.kind == "PATH" }.map { it.value }.toSet()
                val excludedPkgs = exclusions.filter { it.kind == "PACKAGE" }.map { it.value }.toSet()
                val primaryRoot = interop.queryStorageVolumes().firstOrNull()?.rootPath ?: "/storage/emulated/0"

                val walker = SymlinkSafeFileWalker(pathPolicy)
                val walk =
                    walker.walkVolume(primaryRoot, maxDepth = 9) { path, totalBytes ->
                        onWalkProgress(path, totalBytes.coerceAtLeast(0L))
                    }

                val discovered = mutableListOf<CleanCandidate>()

                // Stage 1: App Caches, Logs, Temp, Thumbnails, Empty Folders.
                val appInv = interop.queryAppInventory()
                collectStage1Junk(primaryRoot, appInv, walk, excludedPaths, discovered)
                onStageUpdate(0, ScanStageStatus.COMPLETED, discovered.sumOf { it.sizeBytes }, discovered.size)
                onStageUpdate(1, ScanStageStatus.ACTIVE, 0L, 0)

                // Stage 2: Orphaned Corpses across ALL user/work/dual profiles.
                val corpses = collectCorpses(primaryRoot, excludedPaths, excludedPkgs)
                discovered.addAll(corpses)
                onStageUpdate(1, ScanStageStatus.COMPLETED, corpses.sumOf { it.sizeBytes }, corpses.size)
                onStageUpdate(2, ScanStageStatus.ACTIVE, 0L, 0)

                // Stage 3: Social & Messenger cleaner.
                val messengerItems =
                    walk.allFiles.mapNotNull { file ->
                        if (isExcluded(file.path, excludedPaths)) return@mapNotNull null
                        MessengerRulesEngine.classifyPath(file.path, file.sizeBytes, file.lastModifiedMs, file.name)
                    }
                discovered.addAll(messengerItems)
                onStageUpdate(2, ScanStageStatus.COMPLETED, messengerItems.sumOf { it.sizeBytes }, messengerItems.size)
                onStageUpdate(3, ScanStageStatus.ACTIVE, 0L, 0)

                // Stage 4: Obsolete / Installed APKs & Large Forgotten Files.
                val (apkItems, largeOld) = collectApksAndLargeFiles(appInv, walk, prefs, excludedPaths)
                discovered.addAll(apkItems)
                discovered.addAll(largeOld)
                onStageUpdate(
                    3,
                    ScanStageStatus.COMPLETED,
                    apkItems.sumOf { it.sizeBytes } + largeOld.sumOf { it.sizeBytes },
                    apkItems.size + largeOld.size,
                )
                onStageUpdate(4, ScanStageStatus.ACTIVE, 0L, 0)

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
                onStageUpdate(4, ScanStageStatus.COMPLETED, dupCandidates.sumOf { it.sizeBytes }, dupGroups.size)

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

                ScanSnapshot(
                    totalDiscoveredBytes = totalDiscovered,
                    candidates = discovered,
                    duplicateGroups = dupGroups,
                    restrictedPathsCount = walk.restrictedPaths.size,
                    skippedSymlinksCount = walk.skippedSymlinks,
                    expandedCategories =
                        CleanCategory.entries.filter { cat ->
                            discovered.any { c -> c.category == cat && c.safetyTag == SafetyTag.SAFE }
                        },
                )
            }

        private fun collectStage1Junk(
            primaryRoot: String,
            appInv: List<AppInventoryItem>,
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
            appInv: List<AppInventoryItem>,
            walk: SymlinkSafeFileWalker.WalkResult,
            prefs: UserPreferences,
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

        private fun isExcluded(
            path: String,
            excludedPaths: Set<String>,
        ): Boolean {
            val lower = path.lowercase()
            return excludedPaths.any { ex -> lower == ex.lowercase() || lower.startsWith("${ex.lowercase()}/") }
        }
    }
