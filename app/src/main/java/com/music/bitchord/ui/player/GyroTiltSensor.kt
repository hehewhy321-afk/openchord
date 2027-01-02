// SPDX-License-Identifier: GPL-3.0-or-later

package com.music.bitchord.ui.player

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext

/**
 * Lifecycle-safe smoothed gyroscope / gravity tilt sensor returning normalized
 * `(tiltX, tiltY)` in `-1f..1f` for the Now Playing 3D artwork tilt & sheen.
 */
@Composable
fun rememberGyroTilt(enabled: Boolean): State<Pair<Float, Float>> {
    val context = LocalContext.current
    val state = remember { mutableStateOf(0f to 0f) }

    DisposableEffect(context, enabled) {
        if (!enabled) {
            state.value = 0f to 0f
            return@DisposableEffect onDispose {}
        }
        val manager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
            ?: return@DisposableEffect onDispose {}
        val sensor = manager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
            ?: manager.getDefaultSensor(Sensor.TYPE_GRAVITY)
            ?: return@DisposableEffect onDispose {}

        val rotationMatrix = FloatArray(9)
        val orientation = FloatArray(3)
        var smoothX = 0f
        var smoothY = 0f
        var basePitch: Float? = null
        var baseRoll: Float? = null

        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                val rawX: Float
                val rawY: Float
                if (event.sensor.type == Sensor.TYPE_ROTATION_VECTOR) {
                    SensorManager.getRotationMatrixFromVector(rotationMatrix, event.values)
                    SensorManager.getOrientation(rotationMatrix, orientation)
                    val pitch = orientation[1]
                    val roll = orientation[2]
                    if (basePitch == null) {
                        basePitch = pitch
                        baseRoll = roll
                    }
                    rawX = ((roll - (baseRoll ?: 0f)) / 0.55f).coerceIn(-1f, 1f)
                    rawY = ((pitch - (basePitch ?: 0f)) / 0.55f).coerceIn(-1f, 1f)
                } else {
                    rawX = (-event.values[0] / 5.5f).coerceIn(-1f, 1f)
                    rawY = ((event.values[1] - 4.5f) / 5.5f).coerceIn(-1f, 1f)
                }
                val alpha = 0.14f
                smoothX += (rawX - smoothX) * alpha
                smoothY += (rawY - smoothY) * alpha
                state.value = smoothX to smoothY
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        manager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_GAME)
        onDispose {
            manager.unregisterListener(listener)
            state.value = 0f to 0f
        }
    }

    return state
}
