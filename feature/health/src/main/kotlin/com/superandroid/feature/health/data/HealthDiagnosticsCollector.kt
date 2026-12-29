package com.superandroid.feature.health.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import com.superandroid.core.domain.model.AppInventoryItem
import com.superandroid.core.domain.model.BatteryTelemetry
import com.superandroid.core.domain.model.HealthCategory
import com.superandroid.core.domain.model.HealthDiagnosticItem
import com.superandroid.core.domain.model.HealthSeverity
import com.superandroid.core.domain.model.PrivilegeTier
import com.superandroid.core.domain.model.SpecialAccessAppAudit
import com.superandroid.core.interop.AndroidSystemInterop
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject

internal data class HealthSnapshot(
    val battery: BatteryTelemetry,
    val diagnostics: List<HealthDiagnosticItem>,
    val specialAccessApps: List<SpecialAccessAppAudit>,
    val orphanedMediaCount: Int,
    val securityPatch: String,
)

/**
 * Collects real device diagnostics and dispatches official Android settings intents off the
 * ViewModel layer.
 */
internal class HealthDiagnosticsCollector
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
        private val interop: AndroidSystemInterop,
    ) {
        suspend fun collectSnapshot(): HealthSnapshot =
            withContext(Dispatchers.IO) {
                val battery = interop.readBatteryTelemetry()
                val primary = interop.queryStorageVolumes().firstOrNull()
                val apps = interop.queryAppInventory()
                val special = interop.auditSpecialAccessApps()
                val orphans = interop.countOrphanedMediaStoreEntries()
                val items = buildDiagnostics(battery, primary?.userFreeBytes, primary?.userTotalBytes, apps, orphans)

                HealthSnapshot(
                    battery = battery,
                    diagnostics = items,
                    specialAccessApps = special,
                    orphanedMediaCount = orphans,
                    securityPatch = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) Build.VERSION.SECURITY_PATCH else "",
                )
            }

        suspend fun queryUserPackages(limit: Int = 15): List<String> =
            withContext(Dispatchers.IO) {
                interop.queryAppInventory()
                    .filter { !it.isSystemApp }
                    .take(limit)
                    .map { it.packageName }
            }

        fun triggerMediaReindex(onDone: () -> Unit) {
            val root = Environment.getExternalStorageDirectory().absolutePath
            interop.triggerMediaReindex(root) { onDone() }
        }

        fun openSettingsAction(action: String) {
            val intent = Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { context.startActivity(intent) }
        }

        fun openAppDetails(pkg: String) {
            val intent =
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                    data = Uri.parse("package:$pkg")
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            runCatching { context.startActivity(intent) }
        }

        private fun buildDiagnostics(
            battery: BatteryTelemetry,
            freeBytes: Long?,
            totalBytes: Long?,
            apps: List<AppInventoryItem>,
            orphans: Int,
        ): List<HealthDiagnosticItem> {
            val items = mutableListOf<HealthDiagnosticItem>()
            addRuntimeDiagnostics(apps, items)
            addStorageDiagnostics(freeBytes, totalBytes, orphans, items)
            addBatteryDiagnostics(battery, items)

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

            items +=
                HealthDiagnosticItem(
                    id = "art_dexopt",
                    category = HealthCategory.ART_DEXOPT,
                    severity = HealthSeverity.INFO,
                    title = "ART / DexOpt Profile Optimization",
                    summary = "Runs Android's official speed-profile ahead-of-time compiler via Shizuku or Root.",
                    requiresPrivilege = PrivilegeTier.SHIZUKU,
                )
            return items
        }

        private fun addRuntimeDiagnostics(
            apps: List<AppInventoryItem>,
            out: MutableList<HealthDiagnosticItem>,
        ) {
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
                    out +=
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
                out +=
                    HealthDiagnosticItem(
                        id = "legacy_sdk",
                        category = HealthCategory.PACKAGE_RUNTIME,
                        severity = HealthSeverity.INFO,
                        title = "${legacyApps.size} app(s) target legacy Android API (<28)",
                        summary = "Older targets may behave inconsistently on modern Android permissions.",
                    )
            }
        }

        private fun addStorageDiagnostics(
            freeBytes: Long?,
            totalBytes: Long?,
            orphans: Int,
            out: MutableList<HealthDiagnosticItem>,
        ) {
            if (freeBytes != null && totalBytes != null && totalBytes > 0L) {
                val freeRatio = freeBytes.toDouble() / totalBytes.toDouble()
                val severity =
                    when {
                        freeRatio < 0.05 -> HealthSeverity.CRITICAL
                        freeRatio < 0.10 -> HealthSeverity.WARNING
                        else -> HealthSeverity.HEALTHY
                    }
                out +=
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
                out +=
                    HealthDiagnosticItem(
                        id = "orphaned_media",
                        category = HealthCategory.STORAGE_MEDIASTORE,
                        severity = HealthSeverity.WARNING,
                        title = "$orphans stale MediaStore entries found",
                        summary = "Safe MediaScanner re-index removes references to missing files.",
                    )
            }
        }

        private fun addBatteryDiagnostics(
            battery: BatteryTelemetry,
            out: MutableList<HealthDiagnosticItem>,
        ) {
            val thermalSev =
                when {
                    battery.temperatureCelsius >= 43f || battery.thermalStatus >= 3 -> HealthSeverity.CRITICAL
                    battery.temperatureCelsius >= 39f || battery.thermalStatus >= 2 -> HealthSeverity.WARNING
                    else -> HealthSeverity.HEALTHY
                }
            out +=
                HealthDiagnosticItem(
                    id = "battery_thermal",
                    category = HealthCategory.BATTERY_THERMAL,
                    severity = thermalSev,
                    title = "Battery ${battery.percent}% · ${battery.temperatureCelsius}°C (${battery.healthStatus})",
                    summary = "${battery.voltageMv} mV · ${"%.2f".format(battery.estimatedWatts)} W instantaneous",
                )
        }
    }
