package com.opensab.domain.safety

import kotlinx.coroutines.flow.Flow

/** Single 3-axis accelerometer reading in m/s² (including gravity). */
data class AccelSample(
    val x: Double,
    val y: Double,
    val z: Double,
    val timestampMillis: Long,
)

/** Platform accelerometer stream; collecting registers the sensor, cancelling unregisters it. */
fun interface AccelerometerSource {
    fun samples(): Flow<AccelSample>
}
