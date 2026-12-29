package com.superandroid.feature.apps

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.provider.Settings
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.superandroid.core.data.db.DebloatLedgerDao
import com.superandroid.core.data.db.DebloatLedgerEntity
import com.superandroid.core.data.db.QuarantineDao
import com.superandroid.core.data.db.QuarantineItemEntity
import com.superandroid.core.data.vault.QuarantineVaultEngine
import com.superandroid.core.data.vault.VaultMoveResult
import com.superandroid.core.domain.model.AppInventoryItem
import com.superandroid.core.domain.model.CleanCategory
import com.superandroid.core.domain.model.DebloatProfile
import com.superandroid.core.domain.model.DebloatRecord
import com.superandroid.core.domain.model.DebloatTier
import com.superandroid.core.domain.model.InstallerSource
import com.superandroid.core.domain.model.LeftoverCandidate
import com.superandroid.core.domain.model.PrivilegeCapability
import com.superandroid.core.domain.safety.PackageSafetyPolicy
import com.superandroid.core.domain.safety.PathSafetyPolicy
import com.superandroid.core.interop.AccessibilityCacheHelperService
import com.superandroid.core.interop.AndroidSystemInterop
import com.superandroid.core.privilege.PrivilegeCoordinator
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.ImmutableSet
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentSetOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.collections.immutable.toImmutableSet
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import javax.inject.Inject

enum class AppFilter {
    ALL,
    USER,
    SYSTEM,
    BLOATWARE,
    DISABLED,
    SIDELOADED,
    UNUSED_30D,
    UNUSED_90D,
}

enum class AppSort {
    NAME_ASC,
    TOTAL_SIZE,
    APP_SIZE,
    DATA_SIZE,
    CACHE_SIZE,
    LAST_USED,
    INSTALL_DATE,
}

@Immutable
data class AppsUiState(
    val isLoading: Boolean = true,
    val searchQuery: String = "",
    val activeFilter: AppFilter = AppFilter.ALL,
    val activeSort: AppSort = AppSort.TOTAL_SIZE,
    val allApps: ImmutableList<AppInventoryItem> = persistentListOf(),
    val filteredApps: ImmutableList<AppInventoryItem> = persistentListOf(),
    val selectedApp: AppInventoryItem? = null,
    val batchMode: Boolean = false,
    val batchSelectedPackages: ImmutableSet<String> = persistentSetOf(),
    val batchProgressLabel: String? = null,
    val pendingUninstallApp: AppInventoryItem? = null,
    val backupApkBeforeUninstall: Boolean = false,
    val pendingLeftoverAppName: String? = null,
    val leftoverCandidates: ImmutableList<LeftoverCandidate> = persistentListOf(),
    val showRestoreCenter: Boolean = false,
    val debloatRecords: ImmutableList<DebloatRecord> = persistentListOf(),
    val canUsePrivilegedActions: Boolean = false,
    val statusBanner: String? = null,
)

@HiltViewModel
class AppsViewModel
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
        private val interop: AndroidSystemInterop,
        private val privilegeCoordinator: PrivilegeCoordinator,
        private val pathPolicy: PathSafetyPolicy,
        private val vaultEngine: QuarantineVaultEngine,
        private val quarantineDao: QuarantineDao,
        private val debloatLedgerDao: DebloatLedgerDao,
    ) : ViewModel() {
        private val packagePolicy = PackageSafetyPolicy(context.packageName)
        private val _state = MutableStateFlow(AppsUiState())
        val state: StateFlow<AppsUiState> = _state.asStateFlow()
        private val actionMutex = Mutex()
        private var awaitingSystemUninstallPkg: String? = null
        private var awaitingSystemUninstallName: String? = null

        init {
            loadApps()
            viewModelScope.launch {
                privilegeCoordinator.status.collect { priv ->
                    _state.update {
                        it.copy(canUsePrivilegedActions = privilegeCoordinator.supports(PrivilegeCapability.DEBLOAT_SYSTEM_APPS))
                    }
                }
            }
            viewModelScope.launch {
                debloatLedgerDao.observeAll().collect { rows ->
                    val records =
                        rows.map {
                            DebloatRecord(
                                packageName = it.packageName,
                                appName = it.appName,
                                tier = runCatching { DebloatTier.valueOf(it.tier) }.getOrDefault(DebloatTier.RECOMMENDED),
                                action = it.action,
                                timestampMs = it.timestampMs,
                            )
                        }.toImmutableList()
                    _state.update { it.copy(debloatRecords = records) }
                }
            }
        }

        fun loadApps() {
            viewModelScope.launch {
                _state.update { it.copy(isLoading = true) }
                val apps = withContext(Dispatchers.IO) { interop.queryAppInventory() }
                _state.update { st ->
                    val filtered = applyFilterAndSort(apps, st.searchQuery, st.activeFilter, st.activeSort)
                    st.copy(
                        isLoading = false,
                        allApps = apps.toImmutableList(),
                        filteredApps = filtered.toImmutableList(),
                    )
                }
            }
        }

        fun updateSearch(query: String) {
            _state.update { st ->
                st.copy(
                    searchQuery = query,
                    filteredApps = applyFilterAndSort(st.allApps, query, st.activeFilter, st.activeSort).toImmutableList(),
                )
            }
        }

        fun selectFilter(filter: AppFilter) {
            _state.update { st ->
                st.copy(
                    activeFilter = filter,
                    filteredApps = applyFilterAndSort(st.allApps, st.searchQuery, filter, st.activeSort).toImmutableList(),
                )
            }
        }

        fun selectSort(sort: AppSort) {
            _state.update { st ->
                st.copy(
                    activeSort = sort,
                    filteredApps = applyFilterAndSort(st.allApps, st.searchQuery, st.activeFilter, sort).toImmutableList(),
                )
            }
        }

        fun openAppDetail(app: AppInventoryItem?) {
            _state.update { it.copy(selectedApp = app) }
        }

        fun toggleBatchMode() {
            _state.update {
                it.copy(
                    batchMode = !it.batchMode,
                    batchSelectedPackages = persistentSetOf(),
                )
            }
        }

        fun toggleBatchSelection(pkg: String) {
            val app = _state.value.allApps.firstOrNull { it.packageName == pkg } ?: return
            if (app.isHardBlocked || app.isSystemApp) return
            _state.update { st ->
                val next = st.batchSelectedPackages.toMutableSet()
                if (pkg in next) next.remove(pkg) else next.add(pkg)
                st.copy(batchSelectedPackages = next.toImmutableSet())
            }
        }

        fun requestUninstall(app: AppInventoryItem) {
            if (app.isHardBlocked || !packagePolicy.evaluateModification(app.packageName).isAllowed) {
                _state.update { it.copy(statusBanner = "Protected critical package cannot be removed.") }
                return
            }
            _state.update {
                it.copy(
                    selectedApp = null,
                    pendingUninstallApp = app,
                    backupApkBeforeUninstall = false,
                )
            }
        }

        fun toggleBackupBeforeUninstall(checked: Boolean) {
            _state.update { it.copy(backupApkBeforeUninstall = checked) }
        }

        fun cancelUninstallConfirmation() {
            _state.update { it.copy(pendingUninstallApp = null) }
        }

        /**
         * Step 1 of 2-step safe uninstall. Step 2 (separate leftover confirmation) is ONLY triggered
         * after verifying via PackageManager that the app is actually gone.
         */
        fun confirmUninstall() {
            val app = _state.value.pendingUninstallApp ?: return
            val saveBackup = _state.value.backupApkBeforeUninstall
            if (!actionMutex.tryLock()) return

            _state.update { it.copy(pendingUninstallApp = null) }
            viewModelScope.launch {
                try {
                    if (saveBackup) {
                        backupApk(app)
                    }

                    val canSilent = privilegeCoordinator.supports(PrivilegeCapability.SILENT_BATCH_UNINSTALL)
                    if (canSilent) {
                        val ok = privilegeCoordinator.uninstallPackageUser0(app.packageName, keepData = app.isSystemApp)
                        if (ok) {
                            if (app.isSystemApp) {
                                debloatLedgerDao.insert(
                                    DebloatLedgerEntity(
                                        packageName = app.packageName,
                                        appName = app.appName,
                                        tier = (app.debloatTier ?: DebloatTier.ADVANCED).name,
                                        action = "UNINSTALL_USER_0",
                                        timestampMs = System.currentTimeMillis(),
                                    ),
                                )
                            }
                            loadApps()
                            val leftovers = scanExternalLeftovers(app.packageName, pathPolicy)
                            if (leftovers.isNotEmpty()) {
                                _state.update {
                                    it.copy(
                                        pendingLeftoverAppName = app.appName,
                                        leftoverCandidates = leftovers.toImmutableList(),
                                    )
                                }
                            }
                        } else {
                            _state.update { it.copy(statusBanner = "Uninstall failed or blocked by policy.") }
                        }
                    } else {
                        awaitingSystemUninstallPkg = app.packageName
                        awaitingSystemUninstallName = app.appName
                        val intent =
                            Intent(Intent.ACTION_DELETE, Uri.parse("package:${app.packageName}")).apply {
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            }
                        runCatching { context.startActivity(intent) }
                    }
                } finally {
                    actionMutex.unlock()
                }
            }
        }

        /**
         * Called when returning from Android's system uninstall dialog to verify whether the user
         * actually completed removal. Canceling skips leftover hunting completely.
         */
        fun verifyPendingSystemUninstall() {
            val pkg = awaitingSystemUninstallPkg ?: return
            val name = awaitingSystemUninstallName ?: pkg
            awaitingSystemUninstallPkg = null
            awaitingSystemUninstallName = null

            val stillInstalled =
                runCatching {
                    context.packageManager.getPackageInfo(pkg, 0)
                    true
                }.getOrDefault(false)

            if (stillInstalled) {
                _state.update { it.copy(statusBanner = "Uninstall canceled — leftover scan skipped.") }
            } else {
                loadApps()
                viewModelScope.launch {
                    val leftovers = scanExternalLeftovers(pkg, pathPolicy)
                    if (leftovers.isNotEmpty()) {
                        _state.update {
                            it.copy(
                                pendingLeftoverAppName = name,
                                leftoverCandidates = leftovers.toImmutableList(),
                            )
                        }
                    }
                }
            }
        }

        fun toggleLeftoverSelection(path: String) {
            _state.update { st ->
                st.copy(
                    leftoverCandidates =
                        st.leftoverCandidates.map {
                            if (it.path == path) it.copy(isSelected = !it.isSelected) else it
                        }.toImmutableList(),
                )
            }
        }

        fun dismissLeftovers() {
            _state.update { it.copy(pendingLeftoverAppName = null, leftoverCandidates = persistentListOf()) }
        }

        fun confirmLeftoverCleanup() {
            val selected = _state.value.leftoverCandidates.filter { it.isSelected }
            _state.update { it.copy(pendingLeftoverAppName = null, leftoverCandidates = persistentListOf()) }
            viewModelScope.launch(Dispatchers.IO) {
                var freed = 0L
                for (cand in selected) {
                    if (!pathPolicy.evaluateDeletion(cand.path).isAllowed) continue
                    val file = File(cand.path)
                    if (!file.exists()) continue
                    when (val res = vaultEngine.moveToVault(file, CleanCategory.ORPHAN_CORPSES)) {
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
                            freed += res.item.sizeBytes
                        }
                        else -> Unit
                    }
                }
                _state.update { it.copy(statusBanner = "Moved ${selected.size} leftover folder(s) to Quarantine Vault.") }
            }
        }

        fun backupApk(app: AppInventoryItem) {
            viewModelScope.launch(Dispatchers.IO) {
                val savedName = createApkBackupFile(context, app)
                _state.update {
                    it.copy(
                        statusBanner = if (savedName != null) "APK backup saved: $savedName" else "APK backup failed",
                    )
                }
            }
        }

        fun toggleFreeze(app: AppInventoryItem) {
            if (app.isHardBlocked) return
            viewModelScope.launch {
                val enable = !app.isEnabled
                val ok = privilegeCoordinator.setPackageEnabled(app.packageName, enable)
                if (ok) {
                    if (!enable) {
                        debloatLedgerDao.insert(
                            DebloatLedgerEntity(
                                packageName = app.packageName,
                                appName = app.appName,
                                tier = (app.debloatTier ?: DebloatTier.ADVANCED).name,
                                action = "FREEZE",
                                timestampMs = System.currentTimeMillis(),
                            ),
                        )
                    } else {
                        debloatLedgerDao.delete(app.packageName)
                    }
                    loadApps()
                } else {
                    _state.update { it.copy(statusBanner = "Freeze/Unfreeze requires Shizuku or Root.") }
                }
            }
        }

        fun openAppInfo(pkg: String) {
            val intent =
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$pkg")).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            runCatching { context.startActivity(intent) }
        }

        fun guidedClearCache(pkg: String) {
            AccessibilityCacheHelperService.armTemporarily()
            openAppInfo(pkg)
        }

        fun toggleRestoreCenter(show: Boolean) {
            _state.update { it.copy(showRestoreCenter = show) }
        }

        fun restoreDebloatedPackage(record: DebloatRecord) {
            viewModelScope.launch {
                val ok =
                    if (record.action == "FREEZE") {
                        privilegeCoordinator.setPackageEnabled(record.packageName, true)
                    } else {
                        privilegeCoordinator.restorePackage(record.packageName)
                    }
                if (ok) {
                    debloatLedgerDao.delete(record.packageName)
                    loadApps()
                } else {
                    _state.update { it.copy(statusBanner = "Restore requires Shizuku or Root.") }
                }
            }
        }

        fun exportDebloatProfileJson(): String = encodeDebloatProfile(_state.value.debloatRecords)

        fun executeBatchUninstall() {
            val targets = _state.value.batchSelectedPackages.toList()
            if (targets.isEmpty()) return
            if (!privilegeCoordinator.supports(PrivilegeCapability.SILENT_BATCH_UNINSTALL)) {
                _state.update { it.copy(statusBanner = "Batch silent uninstall requires Shizuku or Root.") }
                return
            }
            viewModelScope.launch {
                targets.forEachIndexed { idx, pkg ->
                    _state.update { it.copy(batchProgressLabel = "${idx + 1} / ${targets.size}") }
                    privilegeCoordinator.uninstallPackageUser0(pkg, keepData = false)
                }
                _state.update {
                    it.copy(
                        batchMode = false,
                        batchSelectedPackages = persistentSetOf(),
                        batchProgressLabel = null,
                    )
                }
                loadApps()
            }
        }

        fun dismissBanner() {
            _state.update { it.copy(statusBanner = null) }
        }
    }

private suspend fun scanExternalLeftovers(
    pkg: String,
    pathPolicy: PathSafetyPolicy,
): List<LeftoverCandidate> =
    withContext(Dispatchers.IO) {
        val root = Environment.getExternalStorageDirectory().absolutePath
        val probePaths =
            listOf(
                "$root/Android/data/$pkg" to "Android/data",
                "$root/Android/obb/$pkg" to "Android/obb",
                "$root/Android/media/$pkg" to "Android/media",
            )
        probePaths.mapNotNull { (path, label) ->
            val dir = File(path)
            if (!dir.exists() || !pathPolicy.evaluateDeletion(path).isAllowed) return@mapNotNull null
            val size = dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
            LeftoverCandidate(
                path = path,
                displayName = dir.name,
                sizeBytes = size,
                confidenceHigh = true,
                // Leftover removal is always opt-in.
                isSelected = false,
                locationLabel = label,
            )
        }
    }

private fun encodeDebloatProfile(records: List<DebloatRecord>): String {
    val profile =
        DebloatProfile(
            exportedAtMs = System.currentTimeMillis(),
            packages = records.map { it.packageName },
        )
    return Json.encodeToString(DebloatProfile.serializer(), profile)
}

private fun createApkBackupFile(
    context: Context,
    app: AppInventoryItem,
): String? =
    runCatching {
        val backupDir =
            File(
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
                "SuperAndroid/Backups",
            ).apply { mkdirs() }
        val baseApk = File(app.baseApkPath)
        if (!baseApk.exists()) return@runCatching null
        val appInfo = context.packageManager.getApplicationInfo(app.packageName, 0)
        val splits = appInfo.splitSourceDirs?.map { File(it) }?.filter { it.exists() }.orEmpty()
        val dest =
            if (splits.isEmpty()) {
                File(backupDir, "${app.packageName}_${app.versionCode}.apk").also { out ->
                    baseApk.copyTo(out, overwrite = true)
                }
            } else {
                File(backupDir, "${app.packageName}_${app.versionCode}.apks").also { zipFile ->
                    ZipOutputStream(FileOutputStream(zipFile)).use { zos ->
                        (listOf(baseApk) + splits).forEach { src ->
                            zos.putNextEntry(ZipEntry(src.name))
                            src.inputStream().use { it.copyTo(zos) }
                            zos.closeEntry()
                        }
                    }
                }
            }
        val digest = MessageDigest.getInstance("SHA-256")
        dest.inputStream().use { input ->
            val buf = ByteArray(64 * 1024)
            while (true) {
                val r = input.read(buf)
                if (r <= 0) break
                digest.update(buf, 0, r)
            }
        }
        dest.name
    }.getOrNull()

private fun applyFilterAndSort(
    source: List<AppInventoryItem>,
    query: String,
    filter: AppFilter,
    sort: AppSort,
): List<AppInventoryItem> {
    val now = System.currentTimeMillis()
    val q = query.trim().lowercase()
    val filtered =
        source.filter { app ->
            val matchesQuery =
                q.isEmpty() ||
                    app.appName.lowercase().contains(q) ||
                    app.packageName.lowercase().contains(q)
            val matchesFilter =
                when (filter) {
                    AppFilter.ALL -> true
                    AppFilter.USER -> !app.isSystemApp
                    AppFilter.SYSTEM -> app.isSystemApp
                    AppFilter.BLOATWARE -> app.debloatTier != null && app.debloatTier != DebloatTier.CRITICAL
                    AppFilter.DISABLED -> !app.isEnabled
                    AppFilter.SIDELOADED -> app.installerSource == InstallerSource.SIDELOADED
                    AppFilter.UNUSED_30D -> app.lastUsedAtMs != null && (now - app.lastUsedAtMs!!) > 30L * 86_400_000L
                    AppFilter.UNUSED_90D -> app.lastUsedAtMs != null && (now - app.lastUsedAtMs!!) > 90L * 86_400_000L
                }
            matchesQuery && matchesFilter
        }

    return when (sort) {
        AppSort.NAME_ASC -> filtered.sortedBy { it.appName.lowercase() }
        AppSort.TOTAL_SIZE -> filtered.sortedByDescending { it.storage.totalBytes }
        AppSort.APP_SIZE -> filtered.sortedByDescending { it.storage.apkBytes }
        AppSort.DATA_SIZE -> filtered.sortedByDescending { it.storage.dataBytes }
        AppSort.CACHE_SIZE -> filtered.sortedByDescending { it.storage.cacheBytes }
        AppSort.LAST_USED -> filtered.sortedByDescending { it.lastUsedAtMs ?: 0L }
        AppSort.INSTALL_DATE -> filtered.sortedByDescending { it.installedAtMs }
    }
}
