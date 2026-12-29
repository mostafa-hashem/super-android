package com.superandroid.feature.health

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Environment
import android.provider.Settings
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.superandroid.core.domain.model.BatteryTelemetry
import com.superandroid.core.domain.model.HealthCategory
import com.superandroid.core.domain.model.HealthDiagnosticItem
import com.superandroid.core.domain.model.HealthSeverity
import com.superandroid.core.domain.model.PrivilegeCapability
import com.superandroid.core.domain.model.PrivilegeTier
import com.superandroid.core.domain.model.SpecialAccessAppAudit
import com.superandroid.core.interop.AndroidSystemInterop
import com.superandroid.core.privilege.PrivilegeCoordinator
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

@Immutable
data class HealthUiState(
    val isRefreshing: Boolean = false,
    val battery: BatteryTelemetry = BatteryTelemetry(),
    val diagnostics: ImmutableList<HealthDiagnosticItem> = persistentListOf(),
    val specialAccessApps: ImmutableList<SpecialAccessAppAudit> = persistentListOf(),
    val orphanedMediaCount: Int = 0,
    val securityPatch: String = "",
    val canCompileArt: Boolean = false,
    val canRunFstrim: Boolean = false,
    val actionStatus: String? = null,
)

@HiltViewModel
class HealthViewModel
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
        private val interop: AndroidSystemInterop,
        private val privilegeCoordinator: PrivilegeCoordinator,
    ) : ViewModel() {
        private val _state = MutableStateFlow(HealthUiState())
        val state: StateFlow<HealthUiState> = _state.asStateFlow()

        init {
            refresh()
        }

        fun refresh() {
            viewModelScope.launch {
                _state.update { it.copy(isRefreshing = true) }
                val result =
                    withContext(Dispatchers.IO) {
                        val battery = interop.readBatteryTelemetry()
                        val volumes = interop.queryStorageVolumes()
                        val primary = volumes.firstOrNull()
                        val apps = interop.queryAppInventory()
                        val special = interop.auditSpecialAccessApps()
                        val orphans = interop.countOrphanedMediaStoreEntries()

                        val items = mutableListOf<HealthDiagnosticItem>()

                        // 1. Package & Runtime integrity.
                        val criticalProviders =
                            listOf(
                                "com.google.android.webview",
                                "com.google.android.gms",
                                "com.android.vending",
                                "com.android.providers.downloads",
                            )
                        criticalProviders.forEach { pkg ->
                            val found = apps.firstOrNull { it.packageName == pkg }
                            if (found != null && !found.isEnabled) {
                                items +=
                                    HealthDiagnosticItem(
                                        id = "disabled_$pkg",
                                        category = HealthCategory.PACKAGE_RUNTIME,
                                        severity = HealthSeverity.CRITICAL,
                                        title = "${found.appName} is disabled",
                                        summary = "Disabling core runtime providers breaks updates, web rendering, or downloads.",
                                        packageName = pkg,
                                        deepLinkAction = Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                    )
                            }
                        }
                        val legacyApps = apps.filter { !it.isSystemApp && it.targetSdk in 1..27 }
                        if (legacyApps.isNotEmpty()) {
                            items +=
                                HealthDiagnosticItem(
                                    id = "legacy_sdk",
                                    category = HealthCategory.PACKAGE_RUNTIME,
                                    severity = HealthSeverity.INFO,
                                    title = "${legacyApps.size} app(s) target legacy Android API (<28)",
                                    summary = "Older targets may behave inconsistently on modern Android permissions.",
                                )
                        }

                        // 2. Storage & MediaStore Health.
                        if (primary != null && primary.userTotalBytes > 0L) {
                            val freeRatio = primary.userFreeBytes.toDouble() / primary.userTotalBytes.toDouble()
                            val severity =
                                when {
                                    freeRatio < 0.05 -> HealthSeverity.CRITICAL
                                    freeRatio < 0.10 -> HealthSeverity.WARNING
                                    else -> HealthSeverity.HEALTHY
                                }
                            items +=
                                HealthDiagnosticItem(
                                    id = "storage_pressure",
                                    category = HealthCategory.STORAGE_MEDIASTORE,
                                    severity = severity,
                                    title = "Internal storage free: ${(freeRatio * 100).toInt()}%",
                                    summary =
                                        if (severity == HealthSeverity.HEALTHY) {
                                            "Healthy headroom for UFS wear-leveling and OS updates."
                                        } else {
                                            "Low free space (<10%) degrades flash performance and can crash apps."
                                        },
                                )
                        }
                        if (orphans > 0) {
                            items +=
                                HealthDiagnosticItem(
                                    id = "orphaned_media",
                                    category = HealthCategory.STORAGE_MEDIASTORE,
                                    severity = HealthSeverity.WARNING,
                                    title = "$orphans stale MediaStore entries found",
                                    summary = "Safe MediaScanner re-index removes references to missing files.",
                                )
                        }

                        // 3. Battery & Thermal.
                        val thermalSev =
                            when {
                                battery.temperatureCelsius >= 43f || battery.thermalStatus >= 3 -> HealthSeverity.CRITICAL
                                battery.temperatureCelsius >= 39f || battery.thermalStatus >= 2 -> HealthSeverity.WARNING
                                else -> HealthSeverity.HEALTHY
                            }
                        items +=
                            HealthDiagnosticItem(
                                id = "battery_thermal",
                                category = HealthCategory.BATTERY_THERMAL,
                                severity = thermalSev,
                                title = "Battery ${battery.percent}% · ${battery.temperatureCelsius}°C (${battery.healthStatus})",
                                summary = "${battery.voltageMv} mV · ${"%.2f".format(battery.estimatedWatts)} W instantaneous",
                            )

                        // 4. Privacy & Security.
                        if (interop.isDeveloperOptionsEnabled() || interop.isUsbDebuggingEnabled()) {
                            items +=
                                HealthDiagnosticItem(
                                    id = "dev_options",
                                    category = HealthCategory.PRIVACY_ACCESS,
                                    severity = HealthSeverity.INFO,
                                    title = "Developer Options / USB Debugging active",
                                    summary = "Informational check — keep off if you do not actively use ADB or Shizuku.",
                                    deepLinkAction = Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS,
                                )
                        }

                        // 5. ART / DexOpt availability.
                        items +=
                            HealthDiagnosticItem(
                                id = "art_dexopt",
                                category = HealthCategory.ART_DEXOPT,
                                severity = HealthSeverity.INFO,
                                title = "ART / DexOpt Profile Optimization",
                                summary = "Runs Android's official speed-profile ahead-of-time compiler via Shizuku or Root.",
                                requiresPrivilege = PrivilegeTier.SHIZUKU,
                            )

                        Triple(battery, items, Pair(special, orphans))
                    }

                _state.update {
                    it.copy(
                        isRefreshing = false,
                        battery = result.first,
                        diagnostics = result.second.toImmutableList(),
                        specialAccessApps = result.third.first.toImmutableList(),
                        orphanedMediaCount = result.third.second,
                        securityPatch = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) Build.VERSION.SECURITY_PATCH else "",
                        canCompileArt = privilegeCoordinator.supports(PrivilegeCapability.ART_DEXOPT_COMPILE),
                        canRunFstrim = privilegeCoordinator.supports(PrivilegeCapability.FSTRIM_MAINTENANCE),
                    )
                }
            }
        }

        fun reindexMediaStore() {
            val root = Environment.getExternalStorageDirectory().absolutePath
            interop.triggerMediaReindex(root) {
                _state.update { it.copy(actionStatus = "MediaStore re-index requested.") }
            }
        }

        fun runFstrim() {
            viewModelScope.launch {
                val ok = privilegeCoordinator.runFstrim()
                _state.update {
                    it.copy(actionStatus = if (ok) "fstrim completed successfully." else "fstrim unavailable on this tier/device.")
                }
            }
        }

        fun optimizeArtProfiles() {
            viewModelScope.launch {
                val apps = withContext(Dispatchers.IO) { interop.queryAppInventory().filter { !it.isSystemApp }.take(15) }
                var compiled = 0
                for (app in apps) {
                    if (privilegeCoordinator.compileSpeedProfile(app.packageName)) compiled++
                }
                _state.update {
                    it.copy(actionStatus = "Compiled speed-profile for $compiled / ${apps.size} apps.")
                }
            }
        }

        fun openSettingsAction(action: String) {
            val intent = Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { context.startActivity(intent) }
        }

        fun openAppBatterySettings(pkg: String) {
            val intent =
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                    data = android.net.Uri.parse("package:$pkg")
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            runCatching { context.startActivity(intent) }
        }
    }
