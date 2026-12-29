package com.superandroid.core.domain.model

import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.ImmutableSet
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentSetOf
import kotlinx.serialization.Serializable

/**
 * The 4 flagship modes of Super Android.
 */
@Serializable
enum class SuperMode {
    SMART_CLEAN,
    APPS,
    STORAGE_LENS,
    HEALTH,
}

/**
 * Progressive privilege tiers.
 */
@Serializable
enum class PrivilegeTier {
    STANDARD,
    SHIZUKU,
    ROOT,
}

/**
 * Explicit user preference for privilege backend.
 */
@Serializable
enum class PrivilegePreference {
    AUTO_SHIZUKU,
    STANDARD_ONLY,
    ROOT_OPT_IN,
}

/**
 * Capabilities adapted cleanly by the active privilege tier.
 */
@Serializable
enum class PrivilegeCapability {
    STORAGE_LENS_SHARED,
    STORAGE_LENS_ANDROID_DATA,
    STORAGE_LENS_DATA_DATA,
    APP_CACHE_SIZES,
    CLEAR_ALL_CACHES_INSTANT,
    ORPHAN_CORPSES_ANDROID_DATA,
    SILENT_BATCH_UNINSTALL,
    DEBLOAT_SYSTEM_APPS,
    FREEZE_APPS,
    ART_DEXOPT_COMPILE,
    FSTRIM_MAINTENANCE,
    DEEP_BATTERY_STATS,
}

/**
 * Default is always reversible Quarantine Vault / Trash.
 */
@Serializable
enum class DeleteMode {
    QUARANTINE_TRASH,
    DIRECT_PERMANENT,
}

@Serializable
enum class ThemeMode {
    DARK_OBSIDIAN,
    LIGHT_PORCELAIN,
    SYSTEM,
}

@Serializable
enum class AppLanguage(val tag: String) {
    SYSTEM(""),
    ENGLISH("en"),
    ARABIC("ar"),
}

@Serializable
enum class SafetyTag {
    SAFE,
    REVIEW,
    PROTECTED,
    CRITICAL_LOCKED,
}

@Serializable
enum class CleanCategory {
    APP_CACHES,
    LOGS_AND_TEMP,
    THUMBNAILS,
    EMPTY_FOLDERS,
    ORPHAN_CORPSES,
    MESSENGER_CACHE,
    MESSENGER_MEDIA,
    OBSOLETE_APKS,
    EXACT_DUPLICATES,
    NEAR_DUPLICATE_PHOTOS,
    DUPLICATE_ARCHIVES,
    LARGE_OLD_FILES,
}

@Serializable
enum class ApkStatus {
    INSTALLED,
    OLDER_VERSION,
    NEWER_OR_BACKUP,
    UNINSTALLED,
    CORRUPTED,
}

@Serializable
enum class ScanStageStatus {
    PENDING,
    ACTIVE,
    COMPLETED,
    SKIPPED,
    FAILED,
}

data class ScanStageProgress(
    val id: String,
    val titleKey: String,
    val subtitleKey: String,
    val status: ScanStageStatus = ScanStageStatus.PENDING,
    val discoveredBytes: Long = 0L,
    val itemCount: Int = 0,
)

data class CleanCandidate(
    val id: String,
    val path: String,
    val displayName: String,
    val category: CleanCategory,
    val sizeBytes: Long,
    val logicalBytes: Long = sizeBytes,
    val lastModifiedMs: Long = 0L,
    val safetyTag: SafetyTag,
    val defaultSelected: Boolean,
    val isSelected: Boolean = defaultSelected,
    val detailHint: String = "",
    val packageName: String? = null,
    val apkStatus: ApkStatus? = null,
    val duplicateGroupId: String? = null,
    val keepByDefault: Boolean = false,
    val isMediaStoreEligible: Boolean = false,
)

data class DuplicateGroup(
    val groupId: String,
    val sha256: String,
    val fileSizeBytes: Long,
    val files: ImmutableList<CleanCandidate>,
)

data class ActionPlan(
    val id: String,
    val title: String,
    val deleteMode: DeleteMode,
    val paths: ImmutableList<String>,
    val packages: ImmutableList<String> = persistentListOf(),
    val totalBytes: Long,
    val itemCount: Int,
    val backupApkFirst: Boolean = false,
    val isLeftoverStep: Boolean = false,
)

data class FailureEntry(
    val target: String,
    val reason: String,
)

data class ExecutionOutcome(
    val succeededCount: Int,
    val skippedCount: Int,
    val failedCount: Int,
    val freedBytes: Long,
    val failures: ImmutableList<FailureEntry> = persistentListOf(),
    val wasCanceled: Boolean = false,
    val partialReason: String? = null,
)

data class ScanSnapshot(
    val isScanning: Boolean = false,
    val currentPath: String = "",
    val discoveredBytes: Long = 0L,
    val stages: ImmutableList<ScanStageProgress> = persistentListOf(),
    val candidates: ImmutableList<CleanCandidate> = persistentListOf(),
    val duplicateGroups: ImmutableList<DuplicateGroup> = persistentListOf(),
    val restrictedPaths: ImmutableSet<String> = persistentSetOf(),
    val skippedSymlinksCount: Int = 0,
    val deniedPathsCount: Int = 0,
    val partialWarning: String? = null,
    val completedAtMs: Long? = null,
)

/**
 * Formats byte sizes deterministically with tabular readability and exact units.
 */
object ByteFormatter {
    private val units = arrayOf("B", "KB", "MB", "GB", "TB")

    fun format(bytes: Long): String {
        val safe = bytes.coerceAtLeast(0L).toDouble()
        if (safe < 1024.0) return "${safe.toLong()} B"
        var value = safe
        var idx = 0
        while (value >= 1024.0 && idx < units.lastIndex) {
            value /= 1024.0
            idx++
        }
        return if (value >= 100.0 || idx == 0) {
            "%.0f %s".format(java.util.Locale.US, value, units[idx])
        } else {
            "%.2f %s".format(java.util.Locale.US, value, units[idx])
        }
    }
}
