package com.superandroid.core.domain.safety

/**
 * Pure Kotlin hard-blocked path safety policy shared by scanning, UI action planning,
 * Shizuku UserService, and Root helper backends (defense in depth).
 */
class PathSafetyPolicy(
    private val selfVaultDir: String? = null,
    private val selfBackupDir: String? = null,
) {
    private val hardBlockedPrefixes =
        listOf(
            "/system",
            "/system_ext",
            "/vendor",
            "/product",
            "/odm",
            "/apex",
            "/boot",
            "/recovery",
            "/proc",
            "/sys",
            "/dev",
            "/acct",
            "/config",
            "/oem",
            "/metadata",
            "/mnt",
            "/efs",
            "/persist",
            "/data/system",
            "/data/misc/keystore",
            "/data/misc/keychain",
            "/data/misc/vold",
            "/data/property",
            "/data/drm",
            "/data/knox",
        )

    private val protectedExactDirs =
        setOf(
            "/storage/emulated/0",
            "/storage/emulated/0/dcim",
            "/storage/emulated/0/dcim/camera",
            "/storage/emulated/0/pictures",
            "/storage/emulated/0/movies",
            "/storage/emulated/0/music",
            "/storage/emulated/0/documents",
            "/storage/emulated/0/download",
            "/storage/emulated/0/alarms",
            "/storage/emulated/0/notifications",
            "/storage/emulated/0/ringtones",
            "/storage/emulated/0/podcasts",
            "/storage/emulated/0/audiobooks",
            "/storage/emulated/0/recordings",
            "/storage/emulated/0/android",
            "/storage/emulated/0/android/data",
            "/storage/emulated/0/android/obb",
            "/storage/emulated/0/android/media",
        )

    private val blockedDbRegexes =
        listOf(
            Regex("""^msgstore\.db(\.crypt\d+)?$""", RegexOption.IGNORE_CASE),
            Regex("""^msgstore-\d{4}-\d{2}-\d{2}\.1\.db(\.crypt\d+)?$""", RegexOption.IGNORE_CASE),
            Regex("""^wa\.db(\.crypt\d+)?$""", RegexOption.IGNORE_CASE),
            Regex(""".*\.crypt(12|14|15)$""", RegexOption.IGNORE_CASE),
            Regex("""^signal\.db(-wal|-shm)?$""", RegexOption.IGNORE_CASE),
            Regex("""^key$""", RegexOption.IGNORE_CASE),
        )

    /**
     * Canonicalizes aliases such as `/sdcard` to `/storage/emulated/0` and normalizes slashes.
     */
    fun canonicalize(rawPath: String): String {
        val trimmed = rawPath.trim().replace('\\', '/')
        if (trimmed.isEmpty()) return ""
        val collapsed = trimmed.replace(Regex("/+"), "/")
        val withoutTrailing = if (collapsed.length > 1) collapsed.trimEnd('/') else collapsed
        return when {
            withoutTrailing == "/sdcard" -> "/storage/emulated/0"
            withoutTrailing.startsWith("/sdcard/") -> "/storage/emulated/0" + withoutTrailing.removePrefix("/sdcard")
            withoutTrailing == "/storage/self/primary" -> "/storage/emulated/0"
            withoutTrailing.startsWith("/storage/self/primary/") -> {
                "/storage/emulated/0" + withoutTrailing.removePrefix("/storage/self/primary")
            }
            else -> withoutTrailing
        }
    }

    /**
     * Rejects path traversal tokens (`..`), empty paths, OS partitions, essential root folders,
     * encrypted messenger databases, and Super Android's own vault/backup directories.
     */
    fun evaluateDeletion(
        rawPath: String,
        isSymlink: Boolean = false,
    ): SafetyDecision {
        if (isSymlink) return SafetyDecision.Blocked("Symbolic links are never traversed or deleted")
        val path = canonicalize(rawPath)
        if (path.isEmpty() || !path.startsWith("/")) {
            return SafetyDecision.Blocked("Invalid or relative path")
        }
        if (path.split('/').any { it == ".." }) {
            return SafetyDecision.Blocked("Path traversal segment rejected")
        }
        val lower = path.lowercase()
        if (lower == "/") return SafetyDecision.Blocked("Root directory is hard-blocked")

        // Check self Quarantine Vault and APK Backup directories.
        selfVaultDir?.let { vault ->
            val canonVault = canonicalize(vault).lowercase()
            if (canonVault.isNotEmpty() && (lower == canonVault || lower.startsWith("$canonVault/"))) {
                return SafetyDecision.Blocked("Super Android Quarantine Vault is protected")
            }
        }
        selfBackupDir?.let { backup ->
            val canonBackup = canonicalize(backup).lowercase()
            if (canonBackup.isNotEmpty() && (lower == canonBackup || lower.startsWith("$canonBackup/"))) {
                return SafetyDecision.Blocked("Super Android APK backup directory is protected")
            }
        }

        if (hardBlockedPrefixes.any { prefix -> lower == prefix || lower.startsWith("$prefix/") }) {
            return SafetyDecision.Blocked("Protected OS or firmware partition")
        }

        if (lower in protectedExactDirs) {
            return SafetyDecision.Blocked("Essential shared storage directory cannot be deleted")
        }

        val fileName = lower.substringAfterLast('/')
        if (blockedDbRegexes.any { it.matches(fileName) }) {
            return SafetyDecision.Blocked("Active encrypted messenger database or key file is hard-blocked")
        }

        if (lower.contains("/tgdata/") && !lower.contains("/cache")) {
            return SafetyDecision.Blocked("Active Telegram database directory is protected")
        }

        return SafetyDecision.Allowed
    }

    /**
     * Checks whether a directory may be entered during scanning without crossing into protected
     * OS mounts or Super Android's private vault/backup folders.
     */
    fun canTraverseDirectory(
        rawPath: String,
        isSymlink: Boolean = false,
    ): Boolean {
        if (isSymlink) return false
        val lower = canonicalize(rawPath).lowercase()
        if (lower.isEmpty() || !lower.startsWith("/")) return false
        if (lower.split('/').any { it == ".." }) return false
        if (hardBlockedPrefixes.any { prefix -> lower == prefix || lower.startsWith("$prefix/") }) {
            return false
        }
        selfVaultDir?.let { vault ->
            val v = canonicalize(vault).lowercase()
            if (v.isNotEmpty() && (lower == v || lower.startsWith("$v/"))) return false
        }
        selfBackupDir?.let { backup ->
            val b = canonicalize(backup).lowercase()
            if (b.isNotEmpty() && (lower == b || lower.startsWith("$b/"))) return false
        }
        return true
    }

    fun isProtectedRootFolder(rawPath: String): Boolean {
        val lower = canonicalize(rawPath).lowercase()
        return lower in protectedExactDirs || hardBlockedPrefixes.any { lower == it || lower.startsWith("$it/") }
    }
}

sealed interface SafetyDecision {
    data object Allowed : SafetyDecision

    data class Blocked(val reason: String) : SafetyDecision

    val isAllowed: Boolean
        get() = this is Allowed
}
