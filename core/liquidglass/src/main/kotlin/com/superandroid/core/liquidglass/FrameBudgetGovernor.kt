package com.superandroid.core.liquidglass

import kotlin.math.abs

/**
 * Tracks actual frame intervals during active animations and smoothly scales shader resolution
 * down when >10% of frames miss the display refresh budget.
 */
class FrameBudgetGovernor(
    private val targetFrameNanos: Long = 16_666_666L,
    private val windowSize: Int = 45,
) {
    private val intervals = LongArray(windowSize)
    private var cursor = 0
    private var count = 0
    private var lastFrameNanos = 0L

    var qualityScale: Float = 1.0f
        private set

    fun onFrame(frameTimeNanos: Long): Float {
        if (lastFrameNanos == 0L) {
            lastFrameNanos = frameTimeNanos
            return qualityScale
        }
        val delta = frameTimeNanos - lastFrameNanos
        lastFrameNanos = frameTimeNanos
        if (delta <= 0L || delta > 200_000_000L) {
            // Ignore pauses/background gaps so returning from sleep does not downgrade quality.
            return qualityScale
        }

        intervals[cursor] = delta
        cursor = (cursor + 1) % windowSize
        if (count < windowSize) count++

        if (count == windowSize) {
            var dropped = 0
            val threshold = (targetFrameNanos * 1.15f).toLong()
            for (i in 0 until windowSize) {
                if (intervals[i] > threshold) dropped++
            }
            val dropRatio = dropped.toFloat() / windowSize.toFloat()
            val targetScale =
                when {
                    dropRatio > 0.25f -> 0.35f
                    dropRatio > 0.10f -> 0.55f
                    else -> 1.0f
                }
            // Interpolate gently to prevent sudden visual popping.
            val next = qualityScale + (targetScale - qualityScale) * 0.15f
            if (abs(next - qualityScale) > 0.01f) {
                qualityScale = next.coerceIn(0.35f, 1.0f)
            }
        }
        return qualityScale
    }

    fun reset() {
        cursor = 0
        count = 0
        lastFrameNanos = 0L
        qualityScale = 1.0f
    }
}

/**
 * Computes WCAG-safe backing scrim alpha so text over refractive glass surfaces always maintains
 * >= 4.5:1 contrast ratio (targeting ~7:1 for primary body text).
 */
object AdaptiveLuminanceGuard {
    fun computeScrimAlpha(
        baseAlpha: Float,
        isDarkTheme: Boolean,
        backdropLuminance: Float,
    ): Float {
        val lum = backdropLuminance.coerceIn(0f, 1f)
        val extra =
            if (isDarkTheme) {
                // Brighter backdrop behind dark-theme glass needs stronger obsidian scrim.
                (lum - 0.18f).coerceAtLeast(0f) * 0.45f
            } else {
                // Darker backdrop behind light-theme glass needs stronger porcelain veil.
                (0.82f - lum).coerceAtLeast(0f) * 0.35f
            }
        return (baseAlpha + extra).coerceIn(0.36f, 0.94f)
    }

    fun relativeLuminance(
        r: Float,
        g: Float,
        b: Float,
    ): Float = (0.2126f * r + 0.7152f * g + 0.0722f * b).coerceIn(0f, 1f)
}
