package com.superandroid.core.domain.usecase

import com.superandroid.core.domain.model.CleanCandidate
import com.superandroid.core.domain.model.CleanCategory
import com.superandroid.core.domain.model.SafetyTag

/**
 * Matches leftover directories against the complete installed-package inventory across ALL user
 * profiles (Main, Work, Dual Messenger, Clone Apps) so cloned/work apps are NEVER flagged.
 */
object CorpseMatcher {
    private val ignoredFolders =
        setOf(
            "cache",
            "files",
            "obb",
            "media",
            "data",
            ".nomedia",
            "backups",
            "temp",
            "logs",
        )

    fun findCorpseCandidates(
        discoveredFolders: List<FolderEntry>,
        installedPackagesAllProfiles: Set<String>,
        excludedPaths: Set<String> = emptySet(),
        excludedPackages: Set<String> = emptySet(),
    ): List<CleanCandidate> {
        val normalizedInstalled = installedPackagesAllProfiles.map { it.lowercase() }.toSet()
        val normalizedExcludedPkgs = excludedPackages.map { it.lowercase() }.toSet()
        val installedPrefixes = normalizedInstalled.map { it.substringBeforeLast('.') }.toSet()

        return discoveredFolders.mapNotNull { entry ->
            val lowerPath = entry.path.lowercase()
            if (excludedPaths.any { ex -> lowerPath == ex.lowercase() || lowerPath.startsWith(ex.lowercase() + "/") }) {
                return@mapNotNull null
            }
            val folderName = entry.name.trim().lowercase()
            if (folderName in ignoredFolders || folderName.length < 4) return@mapNotNull null

            val isPackageShaped = folderName.contains('.') && folderName.count { it == '.' } >= 2
            if (!isPackageShaped) {
                // Non-package folders require an explicit heuristic match and stay opt-in.
                val matchesInstalledName = normalizedInstalled.any { it.endsWith(".$folderName") }
                if (matchesInstalledName) return@mapNotNull null
                return@mapNotNull null
            }

            if (folderName in normalizedInstalled || folderName in normalizedExcludedPkgs) {
                return@mapNotNull null
            }

            // High confidence if exact package ID is absent across ALL profiles and has a known reverse-DNS shape.
            val highConfidence = entry.isInAndroidDataOrObb && folderName !in installedPrefixes
            CleanCandidate(
                id = "corpse:${entry.path}",
                path = entry.path,
                displayName = entry.name,
                category = CleanCategory.ORPHAN_CORPSES,
                sizeBytes = entry.sizeBytes,
                lastModifiedMs = entry.lastModifiedMs,
                safetyTag = if (highConfidence) SafetyTag.SAFE else SafetyTag.REVIEW,
                defaultSelected = highConfidence,
                isSelected = highConfidence,
                detailHint = if (highConfidence) "No matching app in any profile" else "Heuristic leftover — review first",
                packageName = entry.name,
            )
        }
    }

    data class FolderEntry(
        val path: String,
        val name: String,
        val sizeBytes: Long,
        val lastModifiedMs: Long,
        val isInAndroidDataOrObb: Boolean,
    )
}
