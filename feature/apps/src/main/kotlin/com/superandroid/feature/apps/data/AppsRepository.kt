package com.superandroid.feature.apps.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.provider.Settings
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
import com.superandroid.core.domain.safety.PathSafetyPolicy
import com.superandroid.core.interop.AndroidSystemInterop
import com.superandroid.feature.apps.AppFilter
import com.superandroid.feature.apps.AppSort
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import javax.inject.Inject

/**
 * Owns app inventory queries, leftover scanning, Quarantine Vault moves, APK/Split-APK backups,
 * system intents, and pure filter/sort logic so [com.superandroid.feature.apps.AppsViewModel]
 * remains a thin MVI coordinator.
 */
internal class AppsRepository
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
        private val interop: AndroidSystemInterop,
        private val pathPolicy: PathSafetyPolicy,
        private val vaultEngine: QuarantineVaultEngine,
        private val quarantineDao: QuarantineDao,
    ) {
        suspend fun queryApps(): List<AppInventoryItem> =
            withContext(Dispatchers.IO) {
                interop.queryAppInventory()
            }

        fun isPackageInstalled(pkg: String): Boolean =
            runCatching {
                context.packageManager.getPackageInfo(pkg, 0)
                true
            }.getOrDefault(false)

        suspend fun scanExternalLeftovers(pkg: String): List<LeftoverCandidate> =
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

        suspend fun moveLeftoversToVault(selected: List<LeftoverCandidate>): Int =
            withContext(Dispatchers.IO) {
                val movedEntities = mutableListOf<QuarantineItemEntity>()
                for (cand in selected) {
                    if (!pathPolicy.evaluateDeletion(cand.path).isAllowed) continue
                    val file = File(cand.path)
                    if (!file.exists()) continue
                    when (val res = vaultEngine.moveToVault(file, CleanCategory.ORPHAN_CORPSES)) {
                        is VaultMoveResult.Success -> {
                            movedEntities +=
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
                                )
                        }
                        else -> Unit
                    }
                }
                if (movedEntities.isNotEmpty()) {
                    quarantineDao.insertAll(movedEntities)
                }
                movedEntities.size
            }

        suspend fun createApkBackupFile(app: AppInventoryItem): String? =
            withContext(Dispatchers.IO) {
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
                            val read = input.read(buf)
                            if (read <= 0) break
                            digest.update(buf, 0, read)
                        }
                    }
                    dest.name
                }.getOrNull()
            }

        fun encodeDebloatProfile(records: List<DebloatRecord>): String {
            val profile =
                DebloatProfile(
                    exportedAtMs = System.currentTimeMillis(),
                    packages = records.map { it.packageName },
                )
            return Json.encodeToString(DebloatProfile.serializer(), profile)
        }

        fun launchSystemUninstall(pkg: String) {
            val intent =
                Intent(Intent.ACTION_DELETE, Uri.parse("package:$pkg")).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            runCatching { context.startActivity(intent) }
        }

        fun openAppInfo(pkg: String) {
            val intent =
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$pkg")).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            runCatching { context.startActivity(intent) }
        }

        companion object {
            fun applyFilterAndSort(
                source: List<AppInventoryItem>,
                query: String,
                filter: AppFilter,
                sort: AppSort,
                nowMs: Long = System.currentTimeMillis(),
            ): List<AppInventoryItem> {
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
                                AppFilter.UNUSED_30D -> app.lastUsedAtMs != null && (nowMs - app.lastUsedAtMs!!) > 30L * DAY_MS
                                AppFilter.UNUSED_90D -> app.lastUsedAtMs != null && (nowMs - app.lastUsedAtMs!!) > 90L * DAY_MS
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

            private const val DAY_MS = 86_400_000L
        }
    }
