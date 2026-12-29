package com.superandroid.core.domain.model

import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.ImmutableSet
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentSetOf
import kotlinx.serialization.Serializable

@Serializable
enum class InstallerSource {
    PLAY_STORE,
    F_DROID,
    AMAZON_STORE,
    OEM_STORE,
    SIDELOADED,
    SYSTEM,
    UNKNOWN,
}

@Serializable
enum class DebloatTier {
    RECOMMENDED,
    ADVANCED,
    EXPERT,
    CRITICAL,
}

data class AppStorageBreakdown(
    val apkBytes: Long = 0L,
    val dataBytes: Long = 0L,
    val cacheBytes: Long = 0L,
    val externalBytes: Long = 0L,
    val isEstimated: Boolean = false,
) {
    val totalBytes: Long
        get() = apkBytes + dataBytes + cacheBytes + externalBytes
}

data class AppInventoryItem(
    val packageName: String,
    val appName: String,
    val versionName: String,
    val versionCode: Long,
    val targetSdk: Int,
    val minSdk: Int,
    val isSystemApp: Boolean,
    val isUpdatedSystemApp: Boolean,
    val isEnabled: Boolean,
    val isSuspended: Boolean = false,
    val installerSource: InstallerSource,
    val installedAtMs: Long,
    val updatedAtMs: Long,
    val lastUsedAtMs: Long?,
    val storage: AppStorageBreakdown,
    val profileIds: ImmutableSet<Int> = persistentSetOf(0),
    val sensitivePermissions: ImmutableList<String> = persistentListOf(),
    val debloatTier: DebloatTier? = null,
    val debloatDescription: String? = null,
    val isHardBlocked: Boolean = false,
    val splitApkCount: Int = 0,
    val baseApkPath: String = "",
)

data class LeftoverCandidate(
    val path: String,
    val displayName: String,
    val sizeBytes: Long,
    val confidenceHigh: Boolean,
    val isSelected: Boolean = false,
    val locationLabel: String = "",
)

data class DebloatRecord(
    val packageName: String,
    val appName: String,
    val tier: DebloatTier,
    val action: String,
    val timestampMs: Long,
)

@Serializable
data class DebloatProfile(
    val version: Int = 1,
    val exportedAtMs: Long,
    val packages: List<String>,
)

@Serializable
enum class VolumeKind {
    INTERNAL,
    SD_CARD,
    USB_OTG,
}

data class StorageVolumeInfo(
    val id: String,
    val label: String,
    val rootPath: String,
    val kind: VolumeKind,
    val totalHardwareBytes: Long,
    val userTotalBytes: Long,
    val userUsedBytes: Long,
    val userFreeBytes: Long,
    val isRemovable: Boolean,
    val isMounted: Boolean = true,
) {
    val systemReservedBytes: Long
        get() = (totalHardwareBytes - userTotalBytes).coerceAtLeast(0L)
}

@Serializable
enum class FileTypeCategory {
    IMAGES,
    VIDEOS,
    AUDIO,
    APKS,
    ARCHIVES,
    DOCUMENTS,
    OTHER,
}

data class StorageNode(
    val path: String,
    val name: String,
    val sizeBytes: Long,
    val logicalBytes: Long = sizeBytes,
    val isDirectory: Boolean,
    val fileCount: Int = 1,
    val lastModifiedMs: Long = 0L,
    val typeCategory: FileTypeCategory = FileTypeCategory.OTHER,
    val isProtected: Boolean = false,
    val isRestricted: Boolean = false,
    val requiresShizuku: Boolean = false,
    val children: ImmutableList<StorageNode> = persistentListOf(),
)

@Serializable
enum class HealthSeverity {
    HEALTHY,
    INFO,
    WARNING,
    CRITICAL,
}

@Serializable
enum class HealthCategory {
    PACKAGE_RUNTIME,
    STORAGE_MEDIASTORE,
    BATTERY_THERMAL,
    PRIVACY_ACCESS,
    ART_DEXOPT,
}

data class HealthDiagnosticItem(
    val id: String,
    val category: HealthCategory,
    val severity: HealthSeverity,
    val title: String,
    val summary: String,
    val packageName: String? = null,
    val actionLabel: String? = null,
    val deepLinkAction: String? = null,
    val requiresPrivilege: PrivilegeTier? = null,
)

data class BatteryTelemetry(
    val percent: Int = 0,
    val temperatureCelsius: Float = 0f,
    val voltageMv: Int = 0,
    val currentMicroAmps: Long = 0L,
    val chargeCounterMicroAh: Long = 0L,
    val cycleCount: Int? = null,
    val healthStatus: String = "Good",
    val thermalStatus: Int = 0,
    val isCharging: Boolean = false,
) {
    val estimatedWatts: Float
        get() = (kotlin.math.abs(currentMicroAmps) / 1_000_000f) * (voltageMv / 1000f)
}

data class SpecialAccessAppAudit(
    val packageName: String,
    val appName: String,
    val accessTypes: ImmutableList<String>,
    val isSideloaded: Boolean,
)

@Serializable
enum class RestoreConflictPolicy {
    ASK,
    KEEP_BOTH_RENAME,
    SKIP,
}

data class QuarantineItem(
    val id: String,
    val originalPath: String,
    val vaultPath: String,
    val displayName: String,
    val sizeBytes: Long,
    val sha256: String,
    val category: CleanCategory,
    val deletedAtMs: Long,
    val expiresAtMs: Long,
) {
    fun daysRemaining(nowMs: Long): Int {
        val diff = (expiresAtMs - nowMs).coerceAtLeast(0L)
        return (diff / 86_400_000L).toInt()
    }
}

@Serializable
enum class ExclusionKind {
    PATH,
    PACKAGE,
}

data class ExclusionRule(
    val id: String,
    val kind: ExclusionKind,
    val value: String,
    val label: String,
    val createdAtMs: Long,
)

@Serializable
data class ExclusionProfile(
    val version: Int = 1,
    val rules: List<ExclusionProfileItem>,
)

@Serializable
data class ExclusionProfileItem(
    val kind: ExclusionKind,
    val value: String,
    val label: String,
)
