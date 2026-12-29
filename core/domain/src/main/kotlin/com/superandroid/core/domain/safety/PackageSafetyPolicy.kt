package com.superandroid.core.domain.safety

/**
 * Pure Kotlin critical-package safety policy + dynamic runtime guards (Launcher, IME, Dialer,
 * SMS, active WebView provider, and self-protection).
 */
class PackageSafetyPolicy(
    private val selfPackageName: String = "com.superandroid",
) {
    private val packageRegex = Regex("^[a-zA-Z][a-zA-Z0-9_]*(\\.[a-zA-Z0-9_]+)+$")

    private val hardBlockedPackages =
        setOf(
            "android",
            "com.android.systemui",
            "com.android.settings",
            "com.android.phone",
            "com.android.server.telecom",
            "com.android.providers.telephony",
            "com.android.providers.settings",
            "com.android.providers.contacts",
            "com.android.providers.media",
            "com.android.providers.media.module",
            "com.android.packageinstaller",
            "com.google.android.packageinstaller",
            "com.android.permissioncontroller",
            "com.google.android.permissioncontroller",
            "com.android.keychain",
            "com.android.shell",
            "com.android.bluetooth",
            "com.android.nfc",
            "com.android.certinstaller",
        )

    fun isValidPackageName(packageName: String): Boolean = packageRegex.matches(packageName)

    fun evaluateModification(
        packageName: String,
        dynamicProtectedPackages: Set<String> = emptySet(),
    ): SafetyDecision {
        if (!isValidPackageName(packageName)) {
            return SafetyDecision.Blocked("Invalid package name format")
        }
        if (packageName == selfPackageName) {
            return SafetyDecision.Blocked("Super Android cannot modify or uninstall itself")
        }
        if (packageName in hardBlockedPackages) {
            return SafetyDecision.Blocked("Critical Android system package is hard-blocked")
        }
        if (packageName in dynamicProtectedPackages) {
            return SafetyDecision.Blocked("Active default role provider (Launcher/IME/Dialer/SMS/WebView) is protected")
        }
        return SafetyDecision.Allowed
    }
}
