package com.opensab.app.source.ride

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import com.opensab.domain.ride.PressureSource
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate

/** The barometer, registered only while collected. A phone without one gives an empty flow. */
class AndroidPressureSource(context: Context) : PressureSource {

    private val sensors = context.applicationContext.getSystemService(Context.SENSOR_SERVICE) as? SensorManager

    override fun readings(): Flow<Double> = callbackFlow {
        val sensor = sensors?.getDefaultSensor(Sensor.TYPE_PRESSURE)
        if (sensors == null || sensor == null) {
            close()
            return@callbackFlow
        }
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                trySend(event.values[0].toDouble())
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        sensors.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_NORMAL)
        awaitClose { sensors.unregisterListener(listener) }
    }.conflate()
}
