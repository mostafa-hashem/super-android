package com.superandroid.core.privilege

import com.superandroid.core.domain.safety.PackageSafetyPolicy
import com.superandroid.core.domain.safety.PathSafetyPolicy
import java.io.File
import kotlin.system.exitProcess

/**
 * Isolated privileged UserService implementation executing under Shizuku (shell UID 2000).
 * Enforces the identical path and package denylists independently of the UI process (defense in depth).
 */
class ShizukuUserService : ISuperPrivilegedService.Stub() {
    private val packagePolicy = PackageSafetyPolicy()
    private val pathPolicy = PathSafetyPolicy()

    override fun destroy() {
        exitProcess(0)
    }

    override fun trimCaches(freeBytesTarget: Long): Int {
        val safeTarget = freeBytesTarget.coerceAtLeast(1_073_741_824L)
        return runArgv(listOf("pm", "trim-caches", safeTarget.toString()))
    }

    override fun uninstallPackageUser0(
        packageName: String,
        keepData: Boolean,
    ): Int {
        if (!packagePolicy.evaluateModification(packageName).isAllowed) return -100
        val args = mutableListOf("pm", "uninstall")
        if (keepData) args += "-k"
        args += listOf("--user", "0", packageName)
        return runArgv(args)
    }

    override fun installExistingPackage(packageName: String): Int {
        if (!packagePolicy.isValidPackageName(packageName)) return -100
        return runArgv(listOf("cmd", "package", "install-existing", packageName))
    }

    override fun setPackageEnabled(
        packageName: String,
        enabled: Boolean,
    ): Int {
        if (!enabled && !packagePolicy.evaluateModification(packageName).isAllowed) return -100
        if (!packagePolicy.isValidPackageName(packageName)) return -100
        return if (enabled) {
            runArgv(listOf("pm", "enable", packageName))
        } else {
            runArgv(listOf("pm", "disable-user", "--user", "0", packageName))
        }
    }

    override fun compilePackageSpeedProfile(packageName: String): Int {
        if (!packagePolicy.isValidPackageName(packageName)) return -100
        return runArgv(listOf("cmd", "package", "compile", "-m", "speed-profile", "-f", packageName))
    }

    override fun runFstrim(): Int = runArgv(listOf("sm", "fstrim"))

    override fun listDirectory(path: String): Array<String> {
        if (!pathPolicy.canTraverseDirectory(path)) return emptyArray()
        return runCatching {
            File(path).list() ?: emptyArray()
        }.getOrDefault(emptyArray())
    }

    private fun runArgv(args: List<String>): Int =
        runCatching {
            val process = ProcessBuilder(args).redirectErrorStream(true).start()
            process.waitFor()
        }.getOrDefault(-1)
}
