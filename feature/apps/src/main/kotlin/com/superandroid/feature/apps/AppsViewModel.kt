package com.superandroid.feature.apps

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.superandroid.core.data.db.DebloatLedgerDao
import com.superandroid.core.data.db.DebloatLedgerEntity
import com.superandroid.core.domain.model.AppInventoryItem
import com.superandroid.core.domain.model.DebloatRecord
import com.superandroid.core.domain.model.DebloatTier
import com.superandroid.core.domain.model.PrivilegeCapability
import com.superandroid.core.domain.safety.PackageSafetyPolicy
import com.superandroid.core.interop.AccessibilityCacheHelperService
import com.superandroid.core.privilege.PrivilegeCoordinator
import com.superandroid.feature.apps.data.AppsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.collections.immutable.persistentSetOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.collections.immutable.toImmutableSet
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import javax.inject.Inject

@HiltViewModel
class AppsViewModel
    @Inject
    internal constructor(
        @ApplicationContext private val context: Context,
        private val repository: AppsRepository,
        private val privilegeCoordinator: PrivilegeCoordinator,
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
                privilegeCoordinator.status.collect {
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
                val apps = repository.queryApps()
                _state.update { st ->
                    val filtered = AppsRepository.applyFilterAndSort(apps, st.searchQuery, st.activeFilter, st.activeSort)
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
                    filteredApps = AppsRepository.applyFilterAndSort(st.allApps, query, st.activeFilter, st.activeSort).toImmutableList(),
                )
            }
        }

        fun selectFilter(filter: AppFilter) {
            _state.update { st ->
                st.copy(
                    activeFilter = filter,
                    filteredApps = AppsRepository.applyFilterAndSort(st.allApps, st.searchQuery, filter, st.activeSort).toImmutableList(),
                )
            }
        }

        fun selectSort(sort: AppSort) {
            _state.update { st ->
                st.copy(
                    activeSort = sort,
                    filteredApps = AppsRepository.applyFilterAndSort(st.allApps, st.searchQuery, st.activeFilter, sort).toImmutableList(),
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
         * Step 1 of 2-step safe uninstall. Step 2 (separate leftover confirmation) is only triggered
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
                        val savedName = repository.createApkBackupFile(app)
                        _state.update {
                            it.copy(
                                statusBanner = if (savedName != null) "APK backup saved: $savedName" else "APK backup failed",
                            )
                        }
                    }

                    if (privilegeCoordinator.supports(PrivilegeCapability.SILENT_BATCH_UNINSTALL)) {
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
                            val leftovers = repository.scanExternalLeftovers(app.packageName)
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
                        repository.launchSystemUninstall(app.packageName)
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

            if (repository.isPackageInstalled(pkg)) {
                _state.update { it.copy(statusBanner = "Uninstall canceled — leftover scan skipped.") }
            } else {
                loadApps()
                viewModelScope.launch {
                    val leftovers = repository.scanExternalLeftovers(pkg)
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
            _state.update { it.copy(pendingLeftoverAppName = null, leftoverCandidates = kotlinx.collections.immutable.persistentListOf()) }
        }

        fun confirmLeftoverCleanup() {
            val selected = _state.value.leftoverCandidates.filter { it.isSelected }
            dismissLeftovers()
            viewModelScope.launch {
                val movedCount = repository.moveLeftoversToVault(selected)
                _state.update { it.copy(statusBanner = "Moved $movedCount leftover folder(s) to Quarantine Vault.") }
            }
        }

        fun backupApk(app: AppInventoryItem) {
            viewModelScope.launch {
                val savedName = repository.createApkBackupFile(app)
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

        fun openAppInfo(pkg: String) = repository.openAppInfo(pkg)

        fun guidedClearCache(pkg: String) {
            AccessibilityCacheHelperService.armTemporarily()
            repository.openAppInfo(pkg)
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

        fun exportDebloatProfileJson(): String = repository.encodeDebloatProfile(_state.value.debloatRecords)

        fun executeBatchUninstall() {
            val targets = _state.value.batchSelectedPackages.toList()
            if (targets.isEmpty() || !actionMutex.tryLock()) return
            if (!privilegeCoordinator.supports(PrivilegeCapability.SILENT_BATCH_UNINSTALL)) {
                actionMutex.unlock()
                _state.update { it.copy(statusBanner = "Batch silent uninstall requires Shizuku or Root.") }
                return
            }
            viewModelScope.launch {
                try {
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
                } finally {
                    actionMutex.unlock()
                }
            }
        }

        fun dismissBanner() {
            _state.update { it.copy(statusBanner = null) }
        }
    }
