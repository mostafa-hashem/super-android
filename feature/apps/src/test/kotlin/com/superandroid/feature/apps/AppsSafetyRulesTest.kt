package com.superandroid.feature.apps

import com.superandroid.core.domain.model.DebloatTier
import com.superandroid.core.domain.safety.PackageSafetyPolicy
import com.superandroid.core.domain.usecase.DebloaterCatalog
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
}
