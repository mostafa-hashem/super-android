package com.superandroid.feature.apps

import androidx.compose.runtime.Immutable
import com.superandroid.core.domain.model.AppInventoryItem
import com.superandroid.core.domain.model.DebloatRecord
import com.superandroid.core.domain.model.LeftoverCandidate
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.ImmutableSet
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentSetOf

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
