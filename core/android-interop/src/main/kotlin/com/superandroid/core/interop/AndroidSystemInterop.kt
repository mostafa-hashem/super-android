package com.superandroid.core.interop

import android.app.ActivityManager
import android.app.AppOpsManager
import android.app.usage.StorageStatsManager
import android.app.usage.UsageStatsManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.PowerManager
import android.os.Process
import android.os.StatFs
import android.os.UserManager
import android.os.storage.StorageManager
import android.provider.MediaStore
import android.provider.Settings
import android.view.inputmethod.InputMethodManager
import com.superandroid.core.domain.model.AppInventoryItem
import com.superandroid.core.domain.model.AppStorageBreakdown
import com.superandroid.core.domain.model.BatteryTelemetry
import com.superandroid.core.domain.model.InstallerSource
import com.superandroid.core.domain.model.SpecialAccessAppAudit
import com.superandroid.core.domain.model.StorageVolumeInfo
import com.superandroid.core.domain.model.VolumeKind
import com.superandroid.core.domain.safety.PackageSafetyPolicy
import com.superandroid.core.domain.usecase.DebloaterCatalog
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.collections.immutable.toImmutableList
import kotlinx.collections.immutable.toImmutableSet
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Real Android storage, package, battery, usage, and security interop layer.
 * Zero simulated metrics — every value originates from official Android APIs.
 */
@Singleton
class AndroidSystemInterop
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
    ) {
        private val packageSafetyPolicy = PackageSafetyPolicy(context.packageName)

        fun hasAllFilesAccess(): Boolean =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                Environment.isExternalStorageManager()
            } else {
                context.checkSelfPermission(android.Manifest.permission.READ_EXTERNAL_STORAGE) ==
                    PackageManager.PERMISSION_GRANTED
            }

        fun hasUsageStatsAccess(): Boolean {
            val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as? AppOpsManager ?: return false
            val mode =
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    @Suppress("DEPRECATION")
                    appOps.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName)
                } else {
                    @Suppress("DEPRECATION")
                    appOps.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName)
                }
            return mode == AppOpsManager.MODE_ALLOWED
        }

        fun queryStorageVolumes(): List<StorageVolumeInfo> {
            val result = mutableListOf<StorageVolumeInfo>()
            val statsManager = context.getSystemService(Context.STORAGE_STATS_SERVICE) as? StorageStatsManager
            val storageManager = context.getSystemService(Context.STORAGE_SERVICE) as? StorageManager

            val primaryRoot = Environment.getExternalStorageDirectory().absolutePath
            val primaryStat = runCatching { StatFs(primaryRoot) }.getOrNull()
            val userTotal = primaryStat?.totalBytes ?: 0L
            val userFree = primaryStat?.availableBytes ?: 0L
            val hwTotal =
                runCatching {
                    statsManager?.getTotalBytes(StorageManager.UUID_DEFAULT)
                }.getOrNull()?.takeIf { it >= userTotal } ?: userTotal

            result +=
                StorageVolumeInfo(
                    id = "primary",
                    label = "Internal Storage",
                    rootPath = primaryRoot,
                    kind = VolumeKind.INTERNAL,
                    totalHardwareBytes = hwTotal,
                    userTotalBytes = userTotal,
                    userUsedBytes = (userTotal - userFree).coerceAtLeast(0L),
                    userFreeBytes = userFree,
                    isRemovable = false,
                    isMounted = true,
                )

            storageManager?.storageVolumes?.forEachIndexed { idx, vol ->
                if (!vol.isPrimary && vol.state == Environment.MEDIA_MOUNTED) {
                    val dir =
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                            vol.directory
                        } else {
                            null
                        } ?: return@forEachIndexed
                    val stat = runCatching { StatFs(dir.absolutePath) }.getOrNull() ?: return@forEachIndexed
                    val total = stat.totalBytes
                    val free = stat.availableBytes
                    val description = vol.getDescription(context).orEmpty()
                    val kind =
                        if (description.contains("usb", ignoreCase = true)) {
                            VolumeKind.USB_OTG
                        } else {
                            VolumeKind.SD_CARD
                        }
                    result +=
                        StorageVolumeInfo(
                            id = vol.uuid ?: "ext_$idx",
                            label = description.ifEmpty { kind.name },
                            rootPath = dir.absolutePath,
                            kind = kind,
                            totalHardwareBytes = total,
                            userTotalBytes = total,
                            userUsedBytes = (total - free).coerceAtLeast(0L),
                            userFreeBytes = free,
                            isRemovable = vol.isRemovable,
                            isMounted = true,
                        )
                }
            }
            return result
        }

        /**
         * Observes hot-unplug events (`ACTION_MEDIA_EJECT` / `ACTION_MEDIA_REMOVED`) so active
         * SD Card or USB OTG scans abort cleanly.
         */
        fun observeVolumeEjectEvents(): Flow<String> =
            callbackFlow {
                val receiver =
                    object : BroadcastReceiver() {
                        override fun onReceive(
                            c: Context,
                            intent: Intent,
                        ) {
                            val path = intent.data?.path ?: ""
                            trySend(path)
                        }
                    }
                val filter =
                    IntentFilter().apply {
                        addAction(Intent.ACTION_MEDIA_EJECT)
                        addAction(Intent.ACTION_MEDIA_REMOVED)
                        addAction(Intent.ACTION_MEDIA_UNMOUNTED)
                        addDataScheme("file")
                    }
                context.registerReceiver(receiver, filter)
                awaitClose { runCatching { context.unregisterReceiver(receiver) } }
            }

        /**
         * Informational real MemoryInfo — never paired with fake "RAM Boost" actions.
         */
        fun readMemoryInfo(): Pair<Long, Long> {
            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager ?: return 0L to 1L
            val info = ActivityManager.MemoryInfo()
            am.getMemoryInfo(info)
            val used = (info.totalMem - info.availMem).coerceAtLeast(0L)
            return used to info.totalMem.coerceAtLeast(1L)
        }

        fun readBatteryTelemetry(): BatteryTelemetry {
            val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
            val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
            val percent = if (level >= 0 && scale > 0) (level * 100 / scale) else 0
            val tempTenths = intent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0
            val voltage = intent?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0) ?: 0
            val status = intent?.getIntExtra(BatteryManager.EXTRA_STATUS, BatteryManager.BATTERY_STATUS_UNKNOWN) ?: 0
            val health = intent?.getIntExtra(BatteryManager.EXTRA_HEALTH, BatteryManager.BATTERY_HEALTH_UNKNOWN) ?: 0
            val bm = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
            val currentUa = bm?.getLongProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW) ?: 0L
            val counter = bm?.getLongProperty(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER) ?: 0L
            val cycles =
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    intent?.getIntExtra("android.os.extra.CYCLE_COUNT", -1)?.takeIf { it >= 0 }
                } else {
                    null
                }
            val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
            val thermal =
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    pm?.currentThermalStatus ?: 0
                } else {
                    0
                }
            val healthLabel =
                when (health) {
                    BatteryManager.BATTERY_HEALTH_GOOD -> "Good"
                    BatteryManager.BATTERY_HEALTH_OVERHEAT -> "Overheat"
                    BatteryManager.BATTERY_HEALTH_DEAD -> "Degraded"
                    BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE -> "Over voltage"
                    BatteryManager.BATTERY_HEALTH_COLD -> "Cold"
                    else -> "Unknown"
                }
            return BatteryTelemetry(
                percent = percent,
                temperatureCelsius = tempTenths / 10f,
                voltageMv = voltage,
                currentMicroAmps = currentUa,
                chargeCounterMicroAh = counter,
                cycleCount = cycles,
                healthStatus = healthLabel,
                thermalStatus = thermal,
                isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL,
            )
        }

        /**
         * Resolves active default Launcher, IME, Dialer, SMS, and WebView provider so they are
         * dynamically protected against accidental uninstall or disable.
         */
        fun resolveDynamicProtectedPackages(): Set<String> {
            val protectedSet = mutableSetOf(context.packageName)
            val pm = context.packageManager

            val homeIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
            pm.resolveActivity(homeIntent, PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName
                ?.let { protectedSet.add(it) }

            val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
            imm?.enabledInputMethodList?.forEach { protectedSet.add(it.packageName) }

            val defaultIme = Settings.Secure.getString(context.contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD)
            defaultIme?.substringBefore('/')?.takeIf { it.isNotBlank() }?.let { protectedSet.add(it) }

            val dialIntent = Intent(Intent.ACTION_DIAL)
            pm.resolveActivity(dialIntent, PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName
                ?.let { protectedSet.add(it) }

            val smsIntent = Intent(Intent.ACTION_SENDTO).setData(android.net.Uri.parse("smsto:"))
            pm.resolveActivity(smsIntent, PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName
                ?.let { protectedSet.add(it) }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                runCatching { android.webkit.WebView.getCurrentWebViewPackage()?.packageName }
                    .getOrNull()?.let { protectedSet.add(it) }
            }

            return protectedSet
        }

        /**
         * Collects installed package IDs across all accessible user/work/dual profiles so corpse
         * matching never flags a folder belonging to a Work or Cloned app.
         */
        fun queryAllProfilesPackageNames(): Set<String> {
            val pm = context.packageManager
            val result = mutableSetOf<String>()
            runCatching {
                pm.getInstalledPackages(PackageManager.MATCH_UNINSTALLED_PACKAGES).forEach {
                    result.add(it.packageName)
                }
            }
            val launcherApps = context.getSystemService(Context.LAUNCHER_APPS_SERVICE) as? android.content.pm.LauncherApps
            val userManager = context.getSystemService(Context.USER_SERVICE) as? UserManager
            if (launcherApps != null && userManager != null) {
                runCatching {
                    userManager.userProfiles.forEach { profile ->
                        launcherApps.getActivityList(null, profile).forEach { info ->
                            result.add(info.applicationInfo.packageName)
                        }
                    }
                }
            }
            return result
        }

        fun queryAppInventory(): List<AppInventoryItem> {
            val pm = context.packageManager
            val hasUsage = hasUsageStatsAccess()
            val statsManager = context.getSystemService(Context.STORAGE_STATS_SERVICE) as? StorageStatsManager
            val usageStats = if (hasUsage) queryLastUsedMap() else emptyMap()
            val dynamicProtected = resolveDynamicProtectedPackages()

            val flags = PackageManager.GET_PERMISSIONS or PackageManager.MATCH_DISABLED_COMPONENTS
            val packages = pm.getInstalledPackages(flags)
            return packages.mapNotNull { info ->
                val appInfo = info.applicationInfo ?: return@mapNotNull null
                val isSystem = (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0
                val isUpdatedSystem = (appInfo.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0
                val storage = queryAppStorage(appInfo, statsManager, hasUsage)
                val installerPkg = getInstallerPackage(pm, info.packageName)
                val installerSource = classifyInstaller(installerPkg, isSystem)
                val debloatEntry = DebloaterCatalog.lookup(info.packageName)
                val isBlocked =
                    !packageSafetyPolicy.evaluateModification(info.packageName, dynamicProtected).isAllowed ||
                        debloatEntry?.tier == com.superandroid.core.domain.model.DebloatTier.CRITICAL

                AppInventoryItem(
                    packageName = info.packageName,
                    appName = appInfo.loadLabel(pm).toString().ifBlank { info.packageName },
                    versionName = info.versionName ?: "",
                    versionCode =
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                            info.longVersionCode
                        } else {
                            @Suppress("DEPRECATION")
                            info.versionCode.toLong()
                        },
                    targetSdk = appInfo.targetSdkVersion,
                    minSdk = appInfo.minSdkVersion,
                    isSystemApp = isSystem,
                    isUpdatedSystemApp = isUpdatedSystem,
                    isEnabled = appInfo.enabled,
                    installerSource = installerSource,
                    installedAtMs = info.firstInstallTime,
                    updatedAtMs = info.lastUpdateTime,
                    lastUsedAtMs = usageStats[info.packageName],
                    storage = storage,
                    profileIds = setOf(0).toImmutableSet(),
                    sensitivePermissions = extractSensitivePermissions(info).toImmutableList(),
                    debloatTier = debloatEntry?.tier,
                    debloatDescription = debloatEntry?.impactSummary,
                    isHardBlocked = isBlocked,
                    splitApkCount = appInfo.splitSourceDirs?.size ?: 0,
                    baseApkPath = appInfo.sourceDir ?: "",
                )
            }.sortedBy { it.appName.lowercase() }
        }

        private fun queryAppStorage(
            appInfo: ApplicationInfo,
            statsManager: StorageStatsManager?,
            hasUsage: Boolean,
        ): AppStorageBreakdown {
            if (hasUsage && statsManager != null) {
                val stats =
                    runCatching {
                        statsManager.queryStatsForPackage(
                            appInfo.storageUuid,
                            appInfo.packageName,
                            Process.myUserHandle(),
                        )
                    }.getOrNull()
                if (stats != null) {
                    return AppStorageBreakdown(
                        apkBytes = stats.appBytes,
                        dataBytes = (stats.dataBytes - stats.cacheBytes).coerceAtLeast(0L),
                        cacheBytes = stats.cacheBytes,
                        externalBytes = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) stats.externalCacheBytes else 0L,
                        isEstimated = false,
                    )
                }
            }
            val baseSize = runCatching { File(appInfo.sourceDir).length() }.getOrDefault(0L)
            val splitsSize = appInfo.splitSourceDirs?.sumOf { runCatching { File(it).length() }.getOrDefault(0L) } ?: 0L
            return AppStorageBreakdown(
                apkBytes = baseSize + splitsSize,
                isEstimated = true,
            )
        }

        private fun queryLastUsedMap(): Map<String, Long> {
            val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager ?: return emptyMap()
            val end = System.currentTimeMillis()
            val start = end - (180L * 86_400_000L)
            return runCatching {
                usm.queryUsageStats(UsageStatsManager.INTERVAL_BEST, start, end)
                    ?.groupBy { it.packageName }
                    ?.mapValues { (_, list) -> list.maxOfOrNull { it.lastTimeUsed } ?: 0L }
                    ?.filterValues { it > 0L }
                    ?: emptyMap()
            }.getOrDefault(emptyMap())
        }

        private fun getInstallerPackage(
            pm: PackageManager,
            pkg: String,
        ): String? =
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    pm.getInstallSourceInfo(pkg).installingPackageName
                } else {
                    @Suppress("DEPRECATION")
                    pm.getInstallerPackageName(pkg)
                }
            }.getOrNull()

        private fun classifyInstaller(
            installerPkg: String?,
            isSystem: Boolean,
        ): InstallerSource =
            when {
                installerPkg == "com.android.vending" -> InstallerSource.PLAY_STORE
                installerPkg?.contains("fdroid", ignoreCase = true) == true -> InstallerSource.F_DROID
                installerPkg == "com.amazon.venezia" -> InstallerSource.AMAZON_STORE
                installerPkg?.contains("samsung", ignoreCase = true) == true ||
                    installerPkg?.contains("xiaomi", ignoreCase = true) == true ||
                    installerPkg?.contains("oppo", ignoreCase = true) == true -> InstallerSource.OEM_STORE
                isSystem -> InstallerSource.SYSTEM
                installerPkg == null -> InstallerSource.SIDELOADED
                else -> InstallerSource.UNKNOWN
            }

        private fun extractSensitivePermissions(info: PackageInfo): List<String> {
            val requested = info.requestedPermissions ?: return emptyList()
            val map =
                mapOf(
                    android.Manifest.permission.CAMERA to "Camera",
                    android.Manifest.permission.RECORD_AUDIO to "Mic",
                    android.Manifest.permission.ACCESS_FINE_LOCATION to "Location",
                    android.Manifest.permission.READ_CONTACTS to "Contacts",
                    android.Manifest.permission.READ_SMS to "SMS",
                    android.Manifest.permission.SYSTEM_ALERT_WINDOW to "Overlay",
                    android.Manifest.permission.REQUEST_INSTALL_PACKAGES to "Unknown Apps",
                    android.Manifest.permission.MANAGE_EXTERNAL_STORAGE to "All Files",
                )
            return requested.mapNotNull { map[it] }.distinct()
        }

        fun auditSpecialAccessApps(): List<SpecialAccessAppAudit> {
            return queryAppInventory()
                .filter { !it.isSystemApp && it.sensitivePermissions.isNotEmpty() }
                .filter {
                    it.sensitivePermissions.contains("Overlay") ||
                        it.sensitivePermissions.contains("Unknown Apps") ||
                        it.sensitivePermissions.contains("All Files") ||
                        it.sensitivePermissions.contains("SMS")
                }
                .map {
                    SpecialAccessAppAudit(
                        packageName = it.packageName,
                        appName = it.appName,
                        accessTypes = it.sensitivePermissions,
                        isSideloaded = it.installerSource == InstallerSource.SIDELOADED,
                    )
                }
        }

        fun countOrphanedMediaStoreEntries(maxCheck: Int = 500): Int {
            var orphans = 0
            val projection = arrayOf(MediaStore.Files.FileColumns.DATA)
            runCatching {
                context.contentResolver.query(
                    MediaStore.Files.getContentUri("external"),
                    projection,
                    null,
                    null,
                    null,
                )?.use { cursor ->
                    val dataIdx = cursor.getColumnIndex(MediaStore.Files.FileColumns.DATA)
                    var checked = 0
                    while (cursor.moveToNext() && checked < maxCheck && dataIdx >= 0) {
                        val path = cursor.getString(dataIdx) ?: continue
                        checked++
                        if (path.startsWith("/") && !File(path).exists()) {
                            orphans++
                        }
                    }
                }
            }
            return orphans
        }

        fun triggerMediaReindex(
            rootPath: String,
            onDone: (Int) -> Unit,
        ) {
            val scanDir = File(rootPath)
            val targets = arrayOf(scanDir.absolutePath)
            android.media.MediaScannerConnection.scanFile(context, targets, null) { _, _ ->
                onDone(1)
            }
        }

        fun inspectArchiveApk(apkPath: String): Triple<String?, Long?, Boolean> {
            val info =
                runCatching {
                    @Suppress("DEPRECATION")
                    context.packageManager.getPackageArchiveInfo(apkPath, 0)
                }.getOrNull() ?: return Triple(null, null, true)
            val versionCode =
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    info.longVersionCode
                } else {
                    @Suppress("DEPRECATION")
                    info.versionCode.toLong()
                }
            return Triple(info.packageName, versionCode, false)
        }

        fun isDeveloperOptionsEnabled(): Boolean =
            runCatching {
                Settings.Global.getInt(context.contentResolver, Settings.Global.DEVELOPMENT_SETTINGS_ENABLED, 0) == 1
            }.getOrDefault(false)

        fun isUsbDebuggingEnabled(): Boolean =
            runCatching {
                Settings.Global.getInt(context.contentResolver, Settings.Global.ADB_ENABLED, 0) == 1
            }.getOrDefault(false)
    }
