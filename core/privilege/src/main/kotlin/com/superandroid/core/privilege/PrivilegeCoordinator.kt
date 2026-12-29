package com.superandroid.core.privilege

import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.DeadObjectException
import android.os.IBinder
import com.superandroid.core.domain.model.PrivilegeCapability
import com.superandroid.core.domain.model.PrivilegePreference
import com.superandroid.core.domain.model.PrivilegeTier
import com.superandroid.core.domain.safety.PackageSafetyPolicy
import com.topjohnwu.superuser.Shell
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import rikka.shizuku.Shizuku
import javax.inject.Inject
import javax.inject.Singleton

data class PrivilegeStatus(
    val activeTier: PrivilegeTier = PrivilegeTier.STANDARD,
    val isShizukuInstalled: Boolean = false,
    val isShizukuRunning: Boolean = false,
    val isShizukuPermissionGranted: Boolean = false,
    val isRootAvailable: Boolean = false,
    val statusMessage: String? = null,
)

/**
 * Unified 3-tier Progressive Privilege Engine (Standard -> Shizuku UID 2000 -> Root via libsu).
 * Gracefully degrades back to Standard if Shizuku dies mid-operation without crashing.
 */
@Singleton
class PrivilegeCoordinator
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
    ) {
        private val packagePolicy = PackageSafetyPolicy(context.packageName)

        private val _status = MutableStateFlow(PrivilegeStatus())
        val status: StateFlow<PrivilegeStatus> = _status.asStateFlow()

        @Volatile
        private var shizukuService: ISuperPrivilegedService? = null
        private var preference: PrivilegePreference = PrivilegePreference.AUTO_SHIZUKU
        private var listenersRegistered = false

        private val binderReceivedListener =
            Shizuku.OnBinderReceivedListener {
                refreshStatus()
            }

        private val binderDeadListener =
            Shizuku.OnBinderDeadListener {
                shizukuService = null
                refreshStatus(statusOverride = "Shizuku stopped — fell back to Standard")
            }

        private val permissionResultListener =
            Shizuku.OnRequestPermissionResultListener { _, result ->
                if (result == PackageManager.PERMISSION_GRANTED) {
                    bindShizukuService()
                }
                refreshStatus()
            }

        private val shizukuConnection =
            object : ServiceConnection {
                override fun onServiceConnected(
                    name: ComponentName?,
                    service: IBinder?,
                ) {
                    if (service != null && service.pingBinder()) {
                        shizukuService = ISuperPrivilegedService.Stub.asInterface(service)
                        refreshStatus()
                    }
                }

                override fun onServiceDisconnected(name: ComponentName?) {
                    shizukuService = null
                    refreshStatus()
                }
            }

        fun startMonitoring() {
            if (listenersRegistered) return
            runCatching {
                Shizuku.addBinderReceivedListenerSticky(binderReceivedListener)
                Shizuku.addBinderDeadListener(binderDeadListener)
                Shizuku.addRequestPermissionResultListener(permissionResultListener)
                listenersRegistered = true
            }
            refreshStatus()
        }

        fun setPreference(pref: PrivilegePreference) {
            preference = pref
            refreshStatus()
        }

        fun requestShizukuPermission() {
            runCatching {
                if (Shizuku.pingBinder() && Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED) {
                    Shizuku.requestPermission(SHIZUKU_REQUEST_CODE)
                } else if (Shizuku.pingBinder()) {
                    bindShizukuService()
                }
            }
            refreshStatus()
        }

        private fun bindShizukuService() {
            if (shizukuService != null) return
            runCatching {
                val args =
                    Shizuku.UserServiceArgs(
                        ComponentName(context.packageName, ShizukuUserService::class.java.name),
                    )
                        .daemon(false)
                        .processNameSuffix("privileged")
                        .debuggable(false)
                        .version(1)
                Shizuku.bindUserService(args, shizukuConnection)
            }
        }

        fun refreshStatus(statusOverride: String? = null) {
            val shizukuInstalled =
                runCatching {
                    context.packageManager.getPackageInfo("moe.shizuku.privileged.api", 0)
                    true
                }.getOrDefault(false)
            val shizukuRunning = runCatching { Shizuku.pingBinder() }.getOrDefault(false)
            val shizukuGranted =
                shizukuRunning &&
                    runCatching {
                        Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
                    }.getOrDefault(false)

            if (shizukuGranted && shizukuService == null && preference != PrivilegePreference.STANDARD_ONLY) {
                bindShizukuService()
            }

            val rootAvailable =
                if (preference == PrivilegePreference.ROOT_OPT_IN) {
                    runCatching { Shell.isAppGrantedRoot() == true }.getOrDefault(false)
                } else {
                    false
                }

            val activeTier =
                when {
                    preference == PrivilegePreference.STANDARD_ONLY -> PrivilegeTier.STANDARD
                    preference == PrivilegePreference.ROOT_OPT_IN && rootAvailable -> PrivilegeTier.ROOT
                    shizukuRunning && shizukuGranted -> PrivilegeTier.SHIZUKU
                    else -> PrivilegeTier.STANDARD
                }

            _status.value =
                PrivilegeStatus(
                    activeTier = activeTier,
                    isShizukuInstalled = shizukuInstalled,
                    isShizukuRunning = shizukuRunning,
                    isShizukuPermissionGranted = shizukuGranted,
                    isRootAvailable = rootAvailable,
                    statusMessage = statusOverride,
                )
        }

        fun supports(capability: PrivilegeCapability): Boolean = supportsForTier(_status.value.activeTier, capability)

        suspend fun trimAllAppCaches(targetFreeBytes: Long = 10L * 1024 * 1024 * 1024): Boolean =
            withContext(Dispatchers.IO) {
                when (_status.value.activeTier) {
                    PrivilegeTier.SHIZUKU -> invokeShizuku { it.trimCaches(targetFreeBytes) == 0 }
                    PrivilegeTier.ROOT -> Shell.cmd("pm", "trim-caches", targetFreeBytes.toString()).exec().isSuccess
                    PrivilegeTier.STANDARD -> false
                }
            }

        suspend fun uninstallPackageUser0(
            packageName: String,
            keepData: Boolean = true,
        ): Boolean =
            withContext(Dispatchers.IO) {
                if (!packagePolicy.evaluateModification(packageName).isAllowed) return@withContext false
                when (_status.value.activeTier) {
                    PrivilegeTier.SHIZUKU -> invokeShizuku { it.uninstallPackageUser0(packageName, keepData) == 0 }
                    PrivilegeTier.ROOT -> {
                        val cmd =
                            if (keepData) {
                                arrayOf("pm", "uninstall", "-k", "--user", "0", packageName)
                            } else {
                                arrayOf("pm", "uninstall", "--user", "0", packageName)
                            }
                        Shell.cmd(cmd.joinToString(" ")).exec().isSuccess
                    }
                    PrivilegeTier.STANDARD -> false
                }
            }

        suspend fun restorePackage(packageName: String): Boolean =
            withContext(Dispatchers.IO) {
                if (!packagePolicy.isValidPackageName(packageName)) return@withContext false
                when (_status.value.activeTier) {
                    PrivilegeTier.SHIZUKU -> invokeShizuku { it.installExistingPackage(packageName) == 0 }
                    PrivilegeTier.ROOT -> Shell.cmd("cmd package install-existing $packageName").exec().isSuccess
                    PrivilegeTier.STANDARD -> false
                }
            }

        suspend fun setPackageEnabled(
            packageName: String,
            enabled: Boolean,
        ): Boolean =
            withContext(Dispatchers.IO) {
                if (!enabled && !packagePolicy.evaluateModification(packageName).isAllowed) return@withContext false
                if (!packagePolicy.isValidPackageName(packageName)) return@withContext false
                when (_status.value.activeTier) {
                    PrivilegeTier.SHIZUKU -> invokeShizuku { it.setPackageEnabled(packageName, enabled) == 0 }
                    PrivilegeTier.ROOT -> {
                        val cmd = if (enabled) "pm enable $packageName" else "pm disable-user --user 0 $packageName"
                        Shell.cmd(cmd).exec().isSuccess
                    }
                    PrivilegeTier.STANDARD -> false
                }
            }

        suspend fun compileSpeedProfile(packageName: String): Boolean =
            withContext(Dispatchers.IO) {
                if (!packagePolicy.isValidPackageName(packageName)) return@withContext false
                when (_status.value.activeTier) {
                    PrivilegeTier.SHIZUKU -> invokeShizuku { it.compilePackageSpeedProfile(packageName) == 0 }
                    PrivilegeTier.ROOT -> Shell.cmd("cmd package compile -m speed-profile -f $packageName").exec().isSuccess
                    PrivilegeTier.STANDARD -> false
                }
            }

        suspend fun runFstrim(): Boolean =
            withContext(Dispatchers.IO) {
                when (_status.value.activeTier) {
                    PrivilegeTier.ROOT -> Shell.cmd("fstrim -v /data").exec().isSuccess
                    PrivilegeTier.SHIZUKU -> invokeShizuku { it.runFstrim() == 0 }
                    PrivilegeTier.STANDARD -> false
                }
            }

        private fun invokeShizuku(block: (ISuperPrivilegedService) -> Boolean): Boolean {
            val svc = shizukuService ?: return false
            return try {
                block(svc)
            } catch (_: DeadObjectException) {
                shizukuService = null
                refreshStatus("Shizuku disconnected mid-operation")
                false
            } catch (_: Throwable) {
                false
            }
        }

        companion object {
            private const val SHIZUKU_REQUEST_CODE = 4096

            internal fun supportsForTier(
                tier: PrivilegeTier,
                capability: PrivilegeCapability,
            ): Boolean =
                when (capability) {
                    PrivilegeCapability.STORAGE_LENS_SHARED,
                    PrivilegeCapability.APP_CACHE_SIZES,
                    -> true
                    PrivilegeCapability.STORAGE_LENS_ANDROID_DATA,
                    PrivilegeCapability.CLEAR_ALL_CACHES_INSTANT,
                    PrivilegeCapability.ORPHAN_CORPSES_ANDROID_DATA,
                    PrivilegeCapability.SILENT_BATCH_UNINSTALL,
                    PrivilegeCapability.DEBLOAT_SYSTEM_APPS,
                    PrivilegeCapability.FREEZE_APPS,
                    PrivilegeCapability.ART_DEXOPT_COMPILE,
                    PrivilegeCapability.DEEP_BATTERY_STATS,
                    -> tier == PrivilegeTier.SHIZUKU || tier == PrivilegeTier.ROOT
                    PrivilegeCapability.STORAGE_LENS_DATA_DATA,
                    PrivilegeCapability.FSTRIM_MAINTENANCE,
                    -> tier == PrivilegeTier.ROOT
                }
        }
    }
