package com.opensab.app.source.ride

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.location.LocationManager
import android.os.BatteryManager
import android.os.PowerManager
import androidx.core.content.ContextCompat
import com.opensab.domain.ride.BatteryState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Battery, screen and GPS availability, as the ride recorder needs them. **Owner of three receivers
 * registered for the life of the process**: there is one instance, made by the graph, and the
 * broadcasts are cheap. The precise permission has no broadcast: it is re-read with the provider and
 * whenever the app comes to the front ([refreshGnss]), which is where the rider grants it.
 */
class AndroidDeviceState(context: Context) {

    private val appContext = context.applicationContext
    private val _battery = MutableStateFlow(BatteryState(percent = 100, charging = false))
    private val _screenOn = MutableStateFlow(true)

    val battery: StateFlow<BatteryState> = _battery.asStateFlow()
    val screenOn: StateFlow<Boolean> = _screenOn.asStateFlow()

    private val _gnssAvailable = MutableStateFlow(false)

    /** Precise permission held and GPS provider on. */
    val gnssAvailable: StateFlow<Boolean> = _gnssAvailable.asStateFlow()

    init {
        val batteryReceiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) = readBattery(intent)
        }
        ContextCompat.registerReceiver(
            appContext,
            batteryReceiver,
            IntentFilter(Intent.ACTION_BATTERY_CHANGED),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )?.let(::readBattery)

        val screenReceiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                _screenOn.value = intent.action == Intent.ACTION_SCREEN_ON
            }
        }
        ContextCompat.registerReceiver(
            appContext,
            screenReceiver,
            IntentFilter().apply {
                addAction(Intent.ACTION_SCREEN_ON)
                addAction(Intent.ACTION_SCREEN_OFF)
            },
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        _screenOn.value = (appContext.getSystemService(Context.POWER_SERVICE) as? PowerManager)?.isInteractive ?: true

        val providerReceiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) = refreshGnss()
        }
        ContextCompat.registerReceiver(
            appContext,
            providerReceiver,
            IntentFilter(LocationManager.PROVIDERS_CHANGED_ACTION),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        refreshGnss()
    }

    fun refreshGnss() {
        val precise = ContextCompat.checkSelfPermission(appContext, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val manager = appContext.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
        _gnssAvailable.value = precise && manager?.isProviderEnabled(LocationManager.GPS_PROVIDER) == true
    }

    private fun readBattery(intent: Intent) {
        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
        val plugged = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0)
        if (level >= 0 && scale > 0) {
            _battery.value = BatteryState(percent = level * 100 / scale, charging = plugged != 0)
        }
    }
}
