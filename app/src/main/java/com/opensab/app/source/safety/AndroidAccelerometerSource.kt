package com.opensab.app.source.safety

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import com.opensab.domain.safety.AccelSample
import com.opensab.domain.safety.AccelerometerSource
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

/**
 * Thin Android [SensorManager] adapter for [AccelerometerSource].
 *
 * Registers `TYPE_ACCELEROMETER` at `SENSOR_DELAY_GAME` only while collected and unregisters
 * automatically on flow cancellation.
 */
class AndroidAccelerometerSource(
    private val context: Context,
) : AccelerometerSource {

    override fun samples(): Flow<AccelSample> = callbackFlow {
        val manager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val sensor = manager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        if (manager == null || sensor == null) {
            close()
            return@callbackFlow
        }

        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                if (event.values.size >= 3) {
                    trySend(
                        AccelSample(
                            x = event.values[0].toDouble(),
                            y = event.values[1].toDouble(),
                            z = event.values[2].toDouble(),
                            timestampMillis = event.timestamp / 1_000_000L,
                        )
                    )
                }
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }

        manager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_GAME)
        awaitClose { manager.unregisterListener(listener) }
    }
}
