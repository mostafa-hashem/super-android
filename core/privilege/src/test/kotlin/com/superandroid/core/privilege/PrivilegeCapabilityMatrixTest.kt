package com.superandroid.core.privilege

import com.superandroid.core.domain.model.PrivilegeCapability
import com.superandroid.core.domain.model.PrivilegeTier
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PrivilegeCapabilityMatrixTest {
    @Test
    fun capabilityMatrixMatchesThreeTierSpecification() {
        assertTrue(PrivilegeCoordinator.supportsForTier(PrivilegeTier.STANDARD, PrivilegeCapability.STORAGE_LENS_SHARED))
        assertFalse(PrivilegeCoordinator.supportsForTier(PrivilegeTier.STANDARD, PrivilegeCapability.DEBLOAT_SYSTEM_APPS))
        assertTrue(PrivilegeCoordinator.supportsForTier(PrivilegeTier.SHIZUKU, PrivilegeCapability.DEBLOAT_SYSTEM_APPS))
        assertTrue(PrivilegeCoordinator.supportsForTier(PrivilegeTier.SHIZUKU, PrivilegeCapability.CLEAR_ALL_CACHES_INSTANT))
        assertFalse(PrivilegeCoordinator.supportsForTier(PrivilegeTier.SHIZUKU, PrivilegeCapability.STORAGE_LENS_DATA_DATA))
        assertTrue(PrivilegeCoordinator.supportsForTier(PrivilegeTier.ROOT, PrivilegeCapability.FSTRIM_MAINTENANCE))
        assertTrue(PrivilegeCoordinator.supportsForTier(PrivilegeTier.ROOT, PrivilegeCapability.STORAGE_LENS_DATA_DATA))
    }
}
