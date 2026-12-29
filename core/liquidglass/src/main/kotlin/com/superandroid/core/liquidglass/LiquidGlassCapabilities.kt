package com.superandroid.core.liquidglass

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.runtime.Immutable

/**
 * User-selectable rendering tier for the optical Liquid Glass engine.
 */
enum class GlassTier {
    AUTO,
    ULTRA_LIQUID,
    BALANCED_BLUR,
    CLASSIC_FROST,
    BATTERY_SAVER,
}

/**
 * Effective rendering pipeline selected after evaluating OS API level, device RAM,
 * battery saver state, Reduce Motion, High-Contrast accessibility, and user override.
 */
enum class ResolvedGlassTier {
    TIER_A_FULL_LIQUID,
    TIER_B_FROSTED_OPTICAL,
    TIER_C_CLASSIC_FROST,
    HIGH_CONTRAST_OPAQUE,
}

/**
 * Semantic thickness tokens governing blur radius, refraction depth, and rim intensity.
 */
enum class GlassElevation(
    val blurRadiusDp: Float,
    val refractionPx: Float,
    val dispersionPx: Float,
    val baseTintAlphaDark: Float,
    val baseTintAlphaLight: Float,
    val specularAlpha: Float,
    val cornerRadiusDp: Float,
) {
    Dock(
        blurRadiusDp = 28f,
        refractionPx = 14f,
        dispersionPx = 1.2f,
        baseTintAlphaDark = 0.62f,
        baseTintAlphaLight = 0.72f,
        specularAlpha = 0.24f,
        cornerRadiusDp = 32f,
    ),
    Card(
        blurRadiusDp = 20f,
        refractionPx = 9f,
        dispersionPx = 0.9f,
        baseTintAlphaDark = 0.50f,
        baseTintAlphaLight = 0.64f,
        specularAlpha = 0.18f,
        cornerRadiusDp = 22f,
    ),
    Pill(
        blurRadiusDp = 14f,
        refractionPx = 6f,
        dispersionPx = 0.7f,
        baseTintAlphaDark = 0.44f,
        baseTintAlphaLight = 0.58f,
        specularAlpha = 0.22f,
        cornerRadiusDp = 999f,
    ),
    Sheet(
        blurRadiusDp = 32f,
        refractionPx = 10f,
        dispersionPx = 0.8f,
        baseTintAlphaDark = 0.76f,
        baseTintAlphaLight = 0.84f,
        specularAlpha = 0.20f,
        cornerRadiusDp = 28f,
    ),
    Bar(
        blurRadiusDp = 24f,
        refractionPx = 8f,
        dispersionPx = 0.8f,
        baseTintAlphaDark = 0.78f,
        baseTintAlphaLight = 0.86f,
        specularAlpha = 0.20f,
        cornerRadiusDp = 24f,
    ),
}

@Immutable
data class LiquidGlassEnvironment(
    val resolvedTier: ResolvedGlassTier,
    val reduceMotion: Boolean,
    val highContrast: Boolean,
    val isLowRam: Boolean,
    val isPowerSaveMode: Boolean,
    val qualityScale: Float = 1.0f,
) {
    val allowsContinuousShaders: Boolean
        get() = resolvedTier == ResolvedGlassTier.TIER_A_FULL_LIQUID && !reduceMotion && !highContrast

    val allowsMotion: Boolean
        get() = !reduceMotion && !highContrast
}

/**
 * Evaluates device capabilities and accessibility settings to pick the highest safe rendering tier.
 */
object LiquidGlassCapabilities {
    fun isReduceMotionEnabled(context: Context): Boolean =
        runCatching {
            val scale =
                Settings.Global.getFloat(
                    context.contentResolver,
                    Settings.Global.ANIMATOR_DURATION_SCALE,
                    1.0f,
                )
            scale == 0f
        }.getOrDefault(false)

    fun isHighContrastEnabled(context: Context): Boolean =
        runCatching {
            Settings.Secure.getInt(
                context.contentResolver,
                "high_text_contrast_enabled",
                0,
            ) == 1
        }.getOrDefault(false)

    fun resolve(
        context: Context,
        preferredTier: GlassTier,
        manualHighContrast: Boolean,
        sdkInt: Int = Build.VERSION.SDK_INT,
        qualityScale: Float = 1.0f,
    ): LiquidGlassEnvironment {
        val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val powerManager = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val isLowRam = activityManager?.isLowRamDevice == true
        val isPowerSave = powerManager?.isPowerSaveMode == true
        val reduceMotion = isReduceMotionEnabled(context)
        val highContrast = manualHighContrast || isHighContrastEnabled(context)

        val resolved =
            resolveTier(
                preferredTier = preferredTier,
                sdkInt = sdkInt,
                isLowRam = isLowRam,
                isPowerSave = isPowerSave,
                reduceMotion = reduceMotion,
                highContrast = highContrast,
            )

        return LiquidGlassEnvironment(
            resolvedTier = resolved,
            reduceMotion = reduceMotion,
            highContrast = highContrast,
            isLowRam = isLowRam,
            isPowerSaveMode = isPowerSave,
            qualityScale = qualityScale.coerceIn(0.35f, 1.0f),
        )
    }

    internal fun resolveTier(
        preferredTier: GlassTier,
        sdkInt: Int,
        isLowRam: Boolean,
        isPowerSave: Boolean,
        reduceMotion: Boolean,
        highContrast: Boolean,
    ): ResolvedGlassTier {
        if (highContrast) return ResolvedGlassTier.HIGH_CONTRAST_OPAQUE
        if (preferredTier == GlassTier.BATTERY_SAVER || preferredTier == GlassTier.CLASSIC_FROST) {
            return ResolvedGlassTier.TIER_C_CLASSIC_FROST
        }
        if (isLowRam || isPowerSave) return ResolvedGlassTier.TIER_C_CLASSIC_FROST

        return when (preferredTier) {
            GlassTier.ULTRA_LIQUID ->
                when {
                    sdkInt >= Build.VERSION_CODES.TIRAMISU -> ResolvedGlassTier.TIER_A_FULL_LIQUID
                    sdkInt >= Build.VERSION_CODES.S -> ResolvedGlassTier.TIER_B_FROSTED_OPTICAL
                    else -> ResolvedGlassTier.TIER_C_CLASSIC_FROST
                }
            GlassTier.BALANCED_BLUR ->
                when {
                    sdkInt >= Build.VERSION_CODES.S -> ResolvedGlassTier.TIER_B_FROSTED_OPTICAL
                    else -> ResolvedGlassTier.TIER_C_CLASSIC_FROST
                }
            GlassTier.AUTO ->
                when {
                    sdkInt >= Build.VERSION_CODES.TIRAMISU && !reduceMotion -> ResolvedGlassTier.TIER_A_FULL_LIQUID
                    sdkInt >= Build.VERSION_CODES.S -> ResolvedGlassTier.TIER_B_FROSTED_OPTICAL
                    else -> ResolvedGlassTier.TIER_C_CLASSIC_FROST
                }
            else -> ResolvedGlassTier.TIER_C_CLASSIC_FROST
        }
    }
}
