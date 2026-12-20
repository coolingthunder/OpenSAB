package com.opensab.domain.ride

import com.opensab.domain.ride.metrics.Distance
import com.opensab.domain.ride.store.CloseKind
import com.opensab.domain.ride.store.RideCommand
import com.opensab.domain.settings.RideSettings
import com.opensab.domain.weather.WeatherConditionType
import com.opensab.domain.weather.WeatherInfo
import com.opensab.domain.weather.WmoCaption
import com.opensab.logging.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * **Owner of the recording in progress**: the receiver subscription, the filter, the motion state,
 * the batch not yet handed over and [live]. At most one recording at a time; it runs on the scope
 * [start] is given, the session's, and dies with it.
 *
 * It never writes a file: batches go to [sink] every [BATCH_MILLIS] or [BATCH_FIXES] fixes, and
 * [stop] hands over what is pending and the close without suspending, because a session's closing
 * participants may not launch. The store closes the segment on its own scope.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class RideRecorder(
    private val sink: RideCommandSink,
    private val positions: RidePositionSource,
    private val pressure: PressureSource,
    private val conditions: DeviceConditions,
    private val signals: RideSignals,
    private val settings: Flow<RideSettings>,
    private val clock: () -> Long,
    private val newId: () -> String,
) {

    private data class Motion(val state: MotionState, val longStop: Boolean)

    private class Segment(val id: String, val startMillis: Long) {
        val fixes = mutableListOf<Fix>()
        val events = mutableListOf<RideEvent>()
        val filter = FixFilter()
        val detector = MotionDetector()
        val motion = MutableStateFlow(Motion(MotionState.STOPPED, longStop = false))
        var lastFix: Fix? = null
        var distanceMeters = 0.0
        var pressureHpa: Double? = null
    }

    private val _live = MutableStateFlow<LiveRide?>(null)

    /** The ride being recorded, or null when nothing is. */
    val live: StateFlow<LiveRide?> = _live.asStateFlow()

    private var job: Job? = null
    private var segment: Segment? = null

    fun start(scope: CoroutineScope, session: RideSessionInfo) {
        stop(reason = "REPLACED")
        job = scope.launch { record(session) }
    }

    /** Hands over what is pending and the close. Never suspends. */
    fun stop(reason: String?) {
        close(CloseKind.SESSION_CLOSED, reason)
        job?.cancel()
        job = null
    }

    private suspend fun record(session: RideSessionInfo) = coroutineScope {
        val initial = settings.first()
        if (!initial.enabled) {
            Log.i("Ride log is off, session #%d is not recorded", session.sessionId)
            return@coroutineScope
        }
        val current = Segment(newId(), clock())
        segment = current
        sink.submit(
            RideCommand.Open(
                current.id,
                session.sessionId,
                session.vehicleAddress,
                session.vehicleName,
                current.startMillis,
                initial.mergeWindowMillis,
            )
        )
        publish(current, LiveRideStatus.WAITING_FOR_FIX)
        Log.i("Ride segment %s recording for session #%d", current.id, session.sessionId)

        launch {
            while (true) {
                delay(BATCH_MILLIS)
                flush(current)
            }
        }
        launch { signals.markers.collect { mark(current, it) } }
        launch {
            // The place name flips between neighbouring towns on the same reading: only the weather counts.
            signals.weather.filterNotNull().map(::reading).distinctUntilChanged { a, b -> a.celsius == b.celsius && a.condition == b.condition }.collect { reading ->
                current.events += RideEvent.Weather(
                    clock(),
                    current.lastFix?.latitude,
                    current.lastFix?.longitude,
                    reading.celsius,
                    reading.condition,
                    reading.caption,
                    reading.place,
                )
            }
        }
        launch {
            settings.first { !it.enabled }
            Log.i("Ride log turned off mid-ride")
            stop(reason = "RIDE_LOG_OFF")
        }

        // Re-evaluated whenever the permission, the provider or the service type changes, so turning
        // the GPS on or granting precise location mid-ride starts the fixes without anything else moving.
        combine(conditions.locationGranted, conditions.gnssAvailable) { granted, gnss -> granted to gnss }
            .distinctUntilChanged()
            .collectLatest { (granted, gnss) ->
            if (!granted) {
                mark(current, MarkerKind.LOCATION_NEEDS_APP)
                publish(current, LiveRideStatus.LOCATION_NEEDS_APP)
                return@collectLatest
            }
            if (!gnss) {
                mark(current, MarkerKind.GNSS_DISABLED)
                publish(current, LiveRideStatus.GNSS_OFF)
                return@collectLatest
            }
            publish(current, if (current.lastFix == null) LiveRideStatus.WAITING_FOR_FIX else LiveRideStatus.RECORDING)
            coroutineScope {
            // The barometer only runs while fixes can be asked for: a session that cannot record pays nothing.
            launch { pressure.readings().collect { current.pressureHpa = it } }
            combine(
                settings.map { it.gnssMode }.distinctUntilChanged(),
                conditions.battery,
                conditions.screenOn,
                current.motion,
            ) { mode, battery, screenOn, motion ->
                SamplingPolicy.decide(
                    SamplingInput(
                        mode = mode,
                        charging = battery.charging,
                        batteryPercent = battery.percent,
                        motion = motion.state,
                        stoppedForMillis = if (motion.longStop) SamplingPolicy.LONG_STOP_MILLIS else 0L,
                        screenOn = screenOn,
                    )
                )
            }.distinctUntilChanged().collectLatest { decision ->
                when (decision) {
                    SamplingDecision.CloseLowBattery -> {
                        mark(current, MarkerKind.LOW_BATTERY)
                        Log.w("Battery critical, closing ride segment %s", current.id)
                        close(CloseKind.LOW_BATTERY, null)
                        job?.cancel()
                    }
                    is SamplingDecision.Request -> {
                        current.events += RideEvent.SamplingChanged(
                            clock(),
                            current.lastFix?.latitude,
                            current.lastFix?.longitude,
                            decision.request,
                        )
                        positions.fixes(decision.request).collect { onFix(current, it) }
                    }
                }
            }
            }
        }
    }

    private fun onFix(current: Segment, raw: Fix) {
        val fix = if (raw.pressureHpa == null && current.pressureHpa != null) raw.copy(pressureHpa = current.pressureHpa) else raw
        if (current.filter.accept(fix) != FixVerdict.ACCEPTED) return
        val state = current.detector.update(fix)
        val longStop = state == MotionState.STOPPED &&
            current.detector.stoppedForMillis(fix.timeMillis) >= SamplingPolicy.LONG_STOP_MILLIS
        current.motion.value = Motion(state, longStop)
        current.lastFix?.let { current.distanceMeters += Distance.legMeters(it, fix) }
        current.lastFix = fix
        current.fixes += fix
        publish(current, LiveRideStatus.RECORDING)
        if (current.fixes.size >= BATCH_FIXES) flush(current)
    }

    private fun mark(current: Segment, kind: MarkerKind) {
        current.events += RideEvent.Marker(clock(), current.lastFix?.latitude, current.lastFix?.longitude, kind)
    }

    private fun flush(current: Segment) {
        if (current.fixes.isEmpty() && current.events.isEmpty()) return
        sink.submit(RideCommand.Append(current.id, current.fixes.toList(), current.events.toList()))
        current.fixes.clear()
        current.events.clear()
    }

    private fun close(kind: CloseKind, reason: String?) {
        val current = segment ?: return
        segment = null
        flush(current)
        sink.submit(RideCommand.Close(current.id, kind, reason, clock()))
        _live.value = null
        Log.i("Ride segment %s handed over for closing (%s), %.1f km", current.id, kind, current.distanceMeters / 1_000.0)
    }

    private fun publish(current: Segment, status: LiveRideStatus) {
        if (segment !== current) return
        _live.value = LiveRide(current.id, current.startMillis, current.distanceMeters, status)
    }

    private data class Reading(
        val celsius: Double,
        val condition: WeatherConditionType,
        val caption: WmoCaption,
        val place: String?,
    )

    private fun reading(info: WeatherInfo): Reading {
        val celsius = if (info.temperatureUnit.contains('F')) {
            ((info.temperature - 32) * 5.0 / 9.0 * 10).roundToInt() / 10.0
        } else {
            info.temperature.toDouble()
        }
        return Reading(celsius, info.type, info.caption, info.locationName.takeIf(String::isNotBlank))
    }

    companion object {
        const val BATCH_MILLIS = 10_000L
        const val BATCH_FIXES = 20
    }
}
