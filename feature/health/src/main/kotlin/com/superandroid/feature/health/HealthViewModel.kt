package com.superandroid.feature.health

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.superandroid.core.domain.model.PrivilegeCapability
import com.superandroid.core.privilege.PrivilegeCoordinator
import com.superandroid.feature.health.data.HealthDiagnosticsCollector
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import javax.inject.Inject

@HiltViewModel
class HealthViewModel
    @Inject
    internal constructor(
        private val collector: HealthDiagnosticsCollector,
        private val privilegeCoordinator: PrivilegeCoordinator,
    ) : ViewModel() {
        private val _state = MutableStateFlow(HealthUiState())
        val state: StateFlow<HealthUiState> = _state.asStateFlow()
        private val actionMutex = Mutex()

        init {
            refresh()
        }

        fun refresh() {
            viewModelScope.launch {
                _state.update { it.copy(isRefreshing = true) }
                val snapshot = collector.collectSnapshot()
                _state.update {
                    it.copy(
                        isRefreshing = false,
                        battery = snapshot.battery,
                        diagnostics = snapshot.diagnostics.toImmutableList(),
                        specialAccessApps = snapshot.specialAccessApps.toImmutableList(),
                        orphanedMediaCount = snapshot.orphanedMediaCount,
                        securityPatch = snapshot.securityPatch,
                        canCompileArt = privilegeCoordinator.supports(PrivilegeCapability.ART_DEXOPT_COMPILE),
                        canRunFstrim = privilegeCoordinator.supports(PrivilegeCapability.FSTRIM_MAINTENANCE),
                    )
                }
            }
        }

        fun reindexMediaStore() {
            collector.triggerMediaReindex {
                _state.update { it.copy(actionStatus = "MediaStore re-index requested.") }
            }
        }

        fun runFstrim() {
            if (!actionMutex.tryLock()) return
            _state.update { it.copy(isActionRunning = true) }
            viewModelScope.launch {
                try {
                    val ok = privilegeCoordinator.runFstrim()
                    _state.update {
                        it.copy(
                            actionStatus = if (ok) "fstrim completed successfully." else "fstrim unavailable on this tier/device.",
                        )
                    }
                } finally {
                    _state.update { it.copy(isActionRunning = false) }
                    actionMutex.unlock()
                }
            }
        }

        fun optimizeArtProfiles() {
            if (!actionMutex.tryLock()) return
            _state.update { it.copy(isActionRunning = true) }
            viewModelScope.launch {
                try {
                    val packages = collector.queryUserPackages(limit = 15)
                    var compiled = 0
                    for (pkg in packages) {
                        if (privilegeCoordinator.compileSpeedProfile(pkg)) compiled++
                    }
                    _state.update {
                        it.copy(actionStatus = "Compiled speed-profile for $compiled / ${packages.size} apps.")
                    }
                } finally {
                    _state.update { it.copy(isActionRunning = false) }
                    actionMutex.unlock()
                }
            }
        }

        fun openSettingsAction(action: String) = collector.openSettingsAction(action)

        fun openAppBatterySettings(pkg: String) = collector.openAppDetails(pkg)
    }
