package com.opensab.app.source.ride

import com.opensab.domain.ride.BatteryState
import com.opensab.domain.ride.DeviceConditions
import com.opensab.domain.ride.RideCommandSink
import com.opensab.domain.ride.RideRecorder
import com.opensab.domain.ride.RideSignals
import com.opensab.domain.settings.RideSettings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flowOf

/** For rigs that are not about the ride log: it is off, so the participant records nothing. */
object IdleRideRecorder {
    val sink = RideCommandSink { }

    fun create(): RideRecorder = RideRecorder(
        sink = sink,
        positions = { emptyFlow() },
        pressure = { emptyFlow() },
        conditions = DeviceConditions(MutableStateFlow(BatteryState(100, true)), MutableStateFlow(true), MutableStateFlow(false), MutableStateFlow(false)),
        signals = RideSignals(emptyFlow(), emptyFlow()),
        settings = flowOf(RideSettings(enabled = false)),
        clock = { 0L },
        newId = { "idle" },
    )
}
