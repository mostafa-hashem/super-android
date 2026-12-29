package com.superandroid.core.liquidglass

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LiquidGlassCapabilitiesTest {
    @Test
    fun highContrastAlwaysForcesOpaqueTier() {
        val tier =
            LiquidGlassCapabilities.resolveTier(
                preferredTier = GlassTier.ULTRA_LIQUID,
                sdkInt = 36,
                isLowRam = false,
                isPowerSave = false,
                reduceMotion = false,
                highContrast = true,
            )
        assertEquals(ResolvedGlassTier.HIGH_CONTRAST_OPAQUE, tier)
    }

    @Test
    fun lowRamAndPowerSaveDropToClassicFrost() {
        assertEquals(
            ResolvedGlassTier.TIER_C_CLASSIC_FROST,
            LiquidGlassCapabilities.resolveTier(GlassTier.AUTO, 36, true, false, false, false),
        )
        assertEquals(
            ResolvedGlassTier.TIER_C_CLASSIC_FROST,
            LiquidGlassCapabilities.resolveTier(GlassTier.AUTO, 36, false, true, false, false),
        )
    }

    @Test
    fun apiMatrixSelectsExpectedTiers() {
        assertEquals(
            ResolvedGlassTier.TIER_A_FULL_LIQUID,
            LiquidGlassCapabilities.resolveTier(GlassTier.AUTO, 33, false, false, false, false),
        )
        assertEquals(
            ResolvedGlassTier.TIER_B_FROSTED_OPTICAL,
            LiquidGlassCapabilities.resolveTier(GlassTier.AUTO, 31, false, false, false, false),
        )
        assertEquals(
            ResolvedGlassTier.TIER_C_CLASSIC_FROST,
            LiquidGlassCapabilities.resolveTier(GlassTier.AUTO, 26, false, false, false, false),
        )
        assertEquals(
            ResolvedGlassTier.TIER_B_FROSTED_OPTICAL,
            LiquidGlassCapabilities.resolveTier(GlassTier.AUTO, 35, false, false, true, false),
        )
    }

    @Test
    fun frameBudgetGovernorScalesDownOnSustainedDrops() {
        val governor = FrameBudgetGovernor(targetFrameNanos = 16_666_666L, windowSize = 10)
        var t = 1_000_000_000L
        governor.onFrame(t)
        repeat(25) {
            t += 28_000_000L
            governor.onFrame(t)
        }
        assertTrue(governor.qualityScale < 0.9f)
    }

    @Test
    fun luminanceGuardRaisesScrimForBrightDarkBackdrop() {
        val calm = AdaptiveLuminanceGuard.computeScrimAlpha(0.50f, isDarkTheme = true, backdropLuminance = 0.08f)
        val bright = AdaptiveLuminanceGuard.computeScrimAlpha(0.50f, isDarkTheme = true, backdropLuminance = 0.72f)
        assertTrue(bright > calm)
    }
}
