package com.superandroid.feature.apps

import com.superandroid.core.domain.model.AppInventoryItem
import com.superandroid.core.domain.model.AppStorageBreakdown
import com.superandroid.core.domain.model.DebloatTier
import com.superandroid.core.domain.model.InstallerSource
import com.superandroid.core.domain.safety.PackageSafetyPolicy
import com.superandroid.core.domain.usecase.DebloaterCatalog
import com.superandroid.feature.apps.data.AppsRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppsSafetyRulesTest {
    @Test
    fun criticalSystemPackagesRemainHardBlocked() {
        val policy = PackageSafetyPolicy("com.superandroid")
        assertFalse(policy.evaluateModification("com.superandroid").isAllowed)
        assertFalse(policy.evaluateModification("com.android.systemui").isAllowed)
        assertEquals(DebloatTier.CRITICAL, DebloaterCatalog.lookup("com.google.android.gms")?.tier)
        assertTrue(policy.evaluateModification("com.facebook.services").isAllowed)
    }

    @Test
    fun filterAndSortHandleQueryBloatUnusedAndOrdering() {
        val now = 1_700_000_000_000L
        val day = 86_400_000L
        val apps =
            listOf(
                sampleApp("com.alpha.app", "Alpha", apk = 500L, lastUsed = now - 5 * day),
                sampleApp(
                    pkg = "com.beta.bloat",
                    name = "Beta Bloat",
                    isSystem = true,
                    tier = DebloatTier.RECOMMENDED,
                    apk = 200L,
                    lastUsed = now - 40 * day,
                ),
                sampleApp(
                    pkg = "com.gamma.old",
                    name = "Gamma Old",
                    apk = 900L,
                    lastUsed = now - 100 * day,
                    source = InstallerSource.SIDELOADED,
                ),
            )

        assertEquals(
            listOf("com.alpha.app"),
            AppsRepository.applyFilterAndSort(apps, "alpha", AppFilter.ALL, AppSort.NAME_ASC, now).map { it.packageName },
        )
        assertEquals(
            listOf("com.beta.bloat"),
            AppsRepository.applyFilterAndSort(apps, "", AppFilter.BLOATWARE, AppSort.NAME_ASC, now).map { it.packageName },
        )
        assertEquals(
            listOf("com.gamma.old", "com.beta.bloat"),
            AppsRepository.applyFilterAndSort(apps, "", AppFilter.UNUSED_30D, AppSort.TOTAL_SIZE, now).map { it.packageName },
        )
        assertEquals(
            listOf("com.gamma.old"),
            AppsRepository.applyFilterAndSort(apps, "", AppFilter.UNUSED_90D, AppSort.TOTAL_SIZE, now).map { it.packageName },
        )
        assertEquals(
            listOf("com.gamma.old", "com.alpha.app", "com.beta.bloat"),
            AppsRepository.applyFilterAndSort(apps, "", AppFilter.ALL, AppSort.TOTAL_SIZE, now).map { it.packageName },
        )
    }

    private fun sampleApp(
        pkg: String,
        name: String,
        isSystem: Boolean = false,
        tier: DebloatTier? = null,
        apk: Long = 100L,
        lastUsed: Long? = null,
        source: InstallerSource = InstallerSource.PLAY_STORE,
    ): AppInventoryItem =
        AppInventoryItem(
            packageName = pkg,
            appName = name,
            versionName = "1.0",
            versionCode = 1L,
            isSystemApp = isSystem,
            isEnabled = true,
            isUpdatedSystemApp = false,
            installerSource = source,
            installedAtMs = 1L,
            updatedAtMs = 1L,
            lastUsedAtMs = lastUsed,
            targetSdk = 35,
            minSdk = 26,
            baseApkPath = "",
            storage = AppStorageBreakdown(apkBytes = apk),
            debloatTier = tier,
        )
}
