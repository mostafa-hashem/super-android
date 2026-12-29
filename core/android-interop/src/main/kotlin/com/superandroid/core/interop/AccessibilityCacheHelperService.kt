package com.superandroid.core.interop

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

/**
 * Strictly opt-in Accessibility cache-clear helper for Standard privilege users.
 * Operates ONLY when explicitly armed by the user, only taps "Clear cache" on Android App Info
 * screens, never reads messages/passwords, and disarms automatically on completion or timeout.
 */
class AccessibilityCacheHelperService : AccessibilityService() {
    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (!isArmed || System.currentTimeMillis() > armedUntilMs) {
            isArmed = false
            return
        }
        val pkg = event?.packageName?.toString() ?: return
        if (pkg != "com.android.settings") return
        val root = rootInActiveWindow ?: return
        val labels = listOf("Clear cache", "مسح ذاكرة التخزين المؤقت")
        for (label in labels) {
            val nodes = root.findAccessibilityNodeInfosByText(label)
            val clickable = nodes?.firstOrNull { it.isEnabled && it.isClickable }
            if (clickable != null) {
                clickable.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                isArmed = false
                return
            }
        }
    }

    override fun onInterrupt() {
        isArmed = false
    }

    companion object {
        @Volatile
        private var isArmed: Boolean = false

        @Volatile
        private var armedUntilMs: Long = 0L

        fun armTemporarily(durationMs: Long = 20_000L) {
            isArmed = true
            armedUntilMs = System.currentTimeMillis() + durationMs
        }

        fun disarm() {
            isArmed = false
            armedUntilMs = 0L
        }
    }
}
