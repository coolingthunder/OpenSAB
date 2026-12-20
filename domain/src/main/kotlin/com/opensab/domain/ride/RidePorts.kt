package com.opensab.domain.ride

import com.opensab.domain.ride.store.RideCommand
import com.opensab.domain.weather.WeatherInfo
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

/** The platform's receiver. Collecting the flow asks for fixes; cancelling it stops asking. */
fun interface RidePositionSource {
    fun fixes(request: GnssRequest): Flow<Fix>
}

/** Barometric pressure in hPa while collected; an empty flow on a phone without the sensor. */
fun interface PressureSource {
    fun readings(): Flow<Double>
}

data class BatteryState(val percent: Int, val charging: Boolean)

/** What the phone is doing, as far as the recorder needs to know. */
data class DeviceConditions(
    val battery: StateFlow<BatteryState>,
    val screenOn: StateFlow<Boolean>,
    /** True while the foreground service holds the location type: without it no fix is asked for. */
    val locationGranted: StateFlow<Boolean>,
    /** True while the precise permission is held and the GPS provider is on: it can come back mid-ride. */
    val gnssAvailable: StateFlow<Boolean>,
)

/** What the sources already publish during a session, read without knowing the sources. */
data class RideSignals(
    val weather: Flow<WeatherInfo?>,
    val markers: Flow<MarkerKind>,
)

/** Where the recorder hands its work. Never suspends. */
fun interface RideCommandSink {
    fun submit(command: RideCommand)
}

data class RideSessionInfo(val sessionId: Long, val vehicleAddress: String?, val vehicleName: String?)

enum class LiveRideStatus { WAITING_FOR_FIX, RECORDING, LOCATION_NEEDS_APP, GNSS_OFF }

/** The ride being recorded now, for the live screen. */
data class LiveRide(
    val segmentId: String,
    val startMillis: Long,
    val distanceMeters: Double,
    val status: LiveRideStatus,
)
