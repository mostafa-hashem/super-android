package com.superandroid.core.liquidglass

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlin.math.abs

/**
 * Low-pass filtered device tilt vector in normalized [-1f, 1f] range for specular rim lighting.
 */
@Immutable
data class TiltVector(
    val x: Float = 0f,
    val y: Float = 0f,
)

/**
 * Observes [Sensor.TYPE_ROTATION_VECTOR] strictly while the host lifecycle is resumed and
 * motion effects are permitted. Automatically unregisters in ON_PAUSE to avoid battery drain.
 */
@Composable
fun rememberDeviceTiltState(enabled: Boolean): State<TiltVector> {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val tiltState = remember { mutableStateOf(TiltVector()) }

    DisposableEffect(context, lifecycleOwner, enabled) {
        if (!enabled) {
            tiltState.value = TiltVector()
            return@DisposableEffect onDispose {}
        }

        val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val rotationSensor = sensorManager?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
        if (sensorManager == null || rotationSensor == null) {
            return@DisposableEffect onDispose {}
        }

        val rotationMatrix = FloatArray(9)
        val orientation = FloatArray(3)
        var filteredX = 0f
        var filteredY = 0f
        var registered = false

        val listener =
            object : SensorEventListener {
                override fun onSensorChanged(event: SensorEvent) {
                    SensorManager.getRotationMatrixFromVector(rotationMatrix, event.values)
                    SensorManager.getOrientation(rotationMatrix, orientation)
                    // Map roll and pitch gently into [-1, 1] with a deadzone so the orb never jitters.
                    val targetX = (orientation[2] / 0.65f).coerceIn(-1f, 1f)
                    val targetY = (orientation[1] / 0.65f).coerceIn(-1f, 1f)
                    val alpha = 0.12f
                    val nextX = filteredX + (targetX - filteredX) * alpha
                    val nextY = filteredY + (targetY - filteredY) * alpha
                    if (abs(nextX - filteredX) > 0.004f || abs(nextY - filteredY) > 0.004f) {
                        filteredX = nextX
                        filteredY = nextY
                        tiltState.value = TiltVector(x = nextX, y = nextY)
                    }
                }

                override fun onAccuracyChanged(
                    sensor: Sensor?,
                    accuracy: Int,
                ) = Unit
            }

        fun register() {
            if (!registered) {
                sensorManager.registerListener(listener, rotationSensor, SensorManager.SENSOR_DELAY_GAME)
                registered = true
            }
        }

        fun unregister() {
            if (registered) {
                sensorManager.unregisterListener(listener)
                registered = false
            }
        }

        val observer =
            LifecycleEventObserver { _, event ->
                when (event) {
                    Lifecycle.Event.ON_RESUME -> register()
                    Lifecycle.Event.ON_PAUSE -> unregister()
                    else -> Unit
                }
            }

        if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            register()
        }
        lifecycleOwner.lifecycle.addObserver(observer)

        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            unregister()
        }
    }

    return tiltState
}
