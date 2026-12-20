package com.opensab.app.source.ride

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.core.location.GnssStatusCompat
import androidx.core.location.LocationListenerCompat
import androidx.core.location.LocationManagerCompat
import androidx.core.location.LocationRequestCompat
import com.opensab.domain.ride.Fix
import com.opensab.domain.ride.GnssRequest
import com.opensab.domain.ride.RidePositionSource
import com.opensab.logging.Log
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import java.util.concurrent.Executor
import java.util.concurrent.atomic.AtomicReference

/**
 * [RidePositionSource] over the platform's GPS provider, without Play Services.
 *
 * **Owner of the listener registration**: each collection registers one listener and one GNSS
 * status callback and removes both when it is cancelled. Without the precise permission or the GPS
 * provider the flow completes empty, and the recorder simply gets no fixes.
 */
class AndroidRidePositionSource(context: Context) : RidePositionSource {

    private val appContext = context.applicationContext
    private val direct = Executor { it.run() }

    @SuppressLint("MissingPermission")
    override fun fixes(request: GnssRequest): Flow<Fix> = callbackFlow {
        if (ContextCompat.checkSelfPermission(appContext, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            Log.w("No precise location permission, the ride gets no fixes")
            close()
            return@callbackFlow
        }
        val manager = appContext.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
        if (manager == null || !manager.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
            Log.w("GPS provider unavailable or disabled, the ride gets no fixes")
            close()
            return@callbackFlow
        }

        val satellites = AtomicReference<Int?>(null)
        val gnss = object : GnssStatusCompat.Callback() {
            override fun onSatelliteStatusChanged(status: GnssStatusCompat) {
                satellites.set((0 until status.satelliteCount).count { status.usedInFix(it) })
            }
        }
        val listener = LocationListenerCompat { location -> trySend(GnssRequestMapping.fixOf(fields(location, satellites.get()))) }
        val platform = GnssRequestMapping.platformRequest(request)
        val locationRequest = LocationRequestCompat.Builder(platform.intervalMillis)
            .setQuality(LocationRequestCompat.QUALITY_HIGH_ACCURACY)
            .setMinUpdateDistanceMeters(platform.minUpdateDistanceMeters)
            .setMaxUpdateDelayMillis(platform.maxUpdateDelayMillis)
            .build()

        LocationManagerCompat.registerGnssStatusCallback(manager, direct, gnss)
        LocationManagerCompat.requestLocationUpdates(manager, LocationManager.GPS_PROVIDER, locationRequest, direct, listener)
        Log.d("GNSS requested every %d ms, %.0f m, batched %d ms", platform.intervalMillis, platform.minUpdateDistanceMeters, platform.maxUpdateDelayMillis)

        awaitClose {
            LocationManagerCompat.removeUpdates(manager, listener)
            LocationManagerCompat.unregisterGnssStatusCallback(manager, gnss)
        }
    }

    private fun fields(location: Location, satellites: Int?): LocationFields = LocationFields(
        timeMillis = location.time,
        latitude = location.latitude,
        longitude = location.longitude,
        altitude = if (location.hasAltitude()) location.altitude else null,
        mslAltitude = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE && location.hasMslAltitude()) {
            location.mslAltitudeMeters
        } else {
            null
        },
        speed = if (location.hasSpeed()) location.speed else null,
        bearing = if (location.hasBearing()) location.bearing else null,
        accuracy = if (location.hasAccuracy()) location.accuracy else null,
        verticalAccuracy = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && location.hasVerticalAccuracy()) {
            location.verticalAccuracyMeters
        } else {
            null
        },
        satellites = satellites,
    )
}
