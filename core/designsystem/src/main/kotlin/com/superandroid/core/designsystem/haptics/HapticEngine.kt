package com.superandroid.core.designsystem.haptics

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView

/**
 * Semantic haptic grammar used across Super Android. Honors Settings toggle and system preferences.
 * Every hardware vibration call is guarded so missing permissions or vendor restrictions never crash the UI.
 */
class HapticEngine(
    private val context: Context,
    private val view: View,
    var enabled: Boolean = true,
) {
    private val vibrator: Vibrator? by lazy {
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val manager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                manager?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
        }.getOrNull()
    }

    fun tick() {
        if (!enabled) return
        runCatching { view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK) }
    }

    fun click() {
        if (!enabled) return
        runCatching { view.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK) }
    }

    fun warningDoublePulse() {
        if (!enabled) return
        val vibrated =
            runCatching {
                val vib = vibrator ?: return@runCatching false
                if (!vib.hasVibrator()) return@runCatching false
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    vib.vibrate(
                        VibrationEffect.createWaveform(longArrayOf(0L, 28L, 60L, 38L), intArrayOf(0, 140, 0, 210), -1),
                    )
                } else {
                    vib.vibrate(VibrationEffect.createOneShot(45L, VibrationEffect.DEFAULT_AMPLITUDE))
                }
                true
            }.getOrDefault(false)
        if (!vibrated) {
            runCatching { view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS) }
        }
    }

    fun softThud() {
        if (!enabled) return
        val vibrated =
            runCatching {
                val vib = vibrator ?: return@runCatching false
                if (!vib.hasVibrator()) return@runCatching false
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
                    vib.areAllPrimitivesSupported(VibrationEffect.Composition.PRIMITIVE_LOW_TICK)
                ) {
                    vib.vibrate(
                        VibrationEffect.startComposition()
                            .addPrimitive(VibrationEffect.Composition.PRIMITIVE_LOW_TICK, 0.5f)
                            .compose(),
                    )
                    true
                } else {
                    false
                }
            }.getOrDefault(false)
        if (!vibrated) {
            runCatching { view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS) }
        }
    }

    fun crescendo() {
        if (!enabled) return
        val vibrated =
            runCatching {
                val vib = vibrator ?: return@runCatching false
                if (!vib.hasVibrator()) return@runCatching false
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
                    vib.areAllPrimitivesSupported(
                        VibrationEffect.Composition.PRIMITIVE_LOW_TICK,
                        VibrationEffect.Composition.PRIMITIVE_TICK,
                        VibrationEffect.Composition.PRIMITIVE_CLICK,
                    )
                ) {
                    vib.vibrate(
                        VibrationEffect.startComposition()
                            .addPrimitive(VibrationEffect.Composition.PRIMITIVE_LOW_TICK, 0.45f)
                            .addPrimitive(VibrationEffect.Composition.PRIMITIVE_TICK, 0.7f, 70)
                            .addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, 1.0f, 80)
                            .compose(),
                    )
                } else {
                    vib.vibrate(VibrationEffect.createOneShot(60L, VibrationEffect.DEFAULT_AMPLITUDE))
                }
                true
            }.getOrDefault(false)
        if (!vibrated) {
            runCatching { view.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK) }
        }
    }
}

val LocalHapticEngine = staticCompositionLocalOf<HapticEngine?> { null }

@Composable
fun rememberHapticEngine(enabled: Boolean): HapticEngine {
    val context = LocalContext.current
    val view = LocalView.current
    return remember(context, view, enabled) {
        HapticEngine(context, view, enabled)
    }
}
