package com.opensab.domain.ride

import kotlinx.coroutines.awaitCancellation
import com.opensab.domain.geo.LatLon
import com.opensab.domain.ride.store.CloseKind
import com.opensab.domain.ride.store.RideCommand
import com.opensab.domain.settings.RideSettings
import com.opensab.domain.weather.WeatherConditionType
import com.opensab.domain.weather.WeatherInfo
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class RideRecorderTest {

    private class FakePositions : RidePositionSource {
        val requests = mutableListOf<GnssRequest>()
        var active = 0
        val emitted = MutableSharedFlow<Fix>(extraBufferCapacity = 256)

        override fun fixes(request: GnssRequest): Flow<Fix> = flow {
            requests += request
            active++
            try {
                emitted.collect { emit(it) }
            } finally {
                active--
            }
        }
    }

    private val origin = LatLon(42.5, -8.8)
    private val positions = FakePositions()
    private val battery = MutableStateFlow(BatteryState(percent = 40, charging = false))
    private val screenOn = MutableStateFlow(true)
    private val granted = MutableStateFlow(true)
    private val gnssOn = MutableStateFlow(true)
    private var pressureCollectors = 0
    private val weather = MutableStateFlow<WeatherInfo?>(null)
    private val markers = MutableSharedFlow<MarkerKind>(extraBufferCapacity = 16)
    private val settings = MutableStateFlow(RideSettings())
    private val commands = mutableListOf<RideCommand>()
    private val session = RideSessionInfo(sessionId = 7, vehicleAddress = "F8:55", vehicleName = "CB650R")

    private fun TestScope.recorder() = RideRecorder(
        sink = { commands += it },
        positions = positions,
        pressure = { flow { pressureCollectors++; try { awaitCancellation() } finally { pressureCollectors-- } } },
        conditions = DeviceConditions(battery, screenOn, granted, gnssOn),
        signals = RideSignals(weather, markers),
        settings = settings,
        clock = { T0 + testScheduler.currentTime },
        newId = { "seg" },
    )

    private fun riding(count: Int, fromSecond: Long = 0) =
        (0 until count).map { fixAt(fromSecond + it, east(origin, (fromSecond + it) * 10.0), speed = 10.0) }

    private val appends get() = commands.filterIsInstance<RideCommand.Append>()
    private val events get() = appends.flatMap { it.events }

    @Test
    fun liveDistanceIgnoresStationaryDrift() = runTest {
        val recorder = recorder()
        recorder.start(backgroundScope, session)
        runCurrent()
        val origin = LatLon(42.5, -8.8)
        positions.emitted.emit(fixAt(0, origin, speed = 0.0))
        positions.emitted.emit(fixAt(1, east(origin, 4.0), speed = 0.0))
        runCurrent()

        assertEquals(0.0, recorder.live.value!!.distanceMeters, 0.0)
    }

    @Test
    fun startingOpensASegmentForTheSession() = runTest {
        recorder().start(backgroundScope, session)
        runCurrent()

        assertEquals(RideCommand.Open("seg", 7, "F8:55", "CB650R", T0, 15 * 60_000L), commands.first())
    }

    @Test
    fun twentyFiveFixesAreDeliveredInTwoBatches() = runTest {
        recorder().start(backgroundScope, session)
        runCurrent()

        riding(25).forEach { positions.emitted.emit(it) }
        runCurrent()
        assertEquals(listOf(20), appends.map { it.fixes.size })

        advanceTimeBy(10_001)
        assertEquals(listOf(20, 5), appends.map { it.fixes.size })
    }

    @Test
    fun aRejectedFixNeverReachesTheStore() = runTest {
        recorder().start(backgroundScope, session)
        runCurrent()

        positions.emitted.emit(fixAt(0, origin, accuracy = 80.0))
        runCurrent()
        advanceTimeBy(10_001)

        assertEquals(0, appends.sumOf { it.fixes.size })
    }

    @Test
    fun lowBatteryAsksForANewRequestAndRecordsIt() = runTest {
        recorder().start(backgroundScope, session)
        runCurrent()

        battery.value = BatteryState(percent = 12, charging = false)
        runCurrent()
        advanceTimeBy(10_001)

        assertEquals(listOf(1_000L, 3_000L), positions.requests.map { it.intervalMillis })
        assertEquals(
            positions.requests,
            events.filterIsInstance<RideEvent.SamplingChanged>().map { it.request }
        )
        assertEquals(1, positions.active)
    }

    @Test
    fun criticalBatteryClosesTheSegmentAndStopsAsking() = runTest {
        val recorder = recorder()
        recorder.start(backgroundScope, session)
        runCurrent()
        riding(3).forEach { positions.emitted.emit(it) }
        runCurrent()

        battery.value = BatteryState(percent = 4, charging = false)
        runCurrent()

        val close = commands.last() as RideCommand.Close
        assertEquals(CloseKind.LOW_BATTERY, close.kind)
        assertEquals(3, appends.sumOf { it.fixes.size })
        assertTrue(MarkerKind.LOW_BATTERY in events.filterIsInstance<RideEvent.Marker>().map { it.kind })
        assertEquals(0, positions.active)
        assertNull(recorder.live.value)
    }

    @Test
    fun liveFollowsTheRide() = runTest {
        val recorder = recorder()
        recorder.start(backgroundScope, session)
        runCurrent()
        assertEquals(LiveRideStatus.WAITING_FOR_FIX, recorder.live.value!!.status)

        riding(11).forEach { positions.emitted.emit(it) }
        runCurrent()

        assertEquals(LiveRideStatus.RECORDING, recorder.live.value!!.status)
        assertEquals(100.0, recorder.live.value!!.distanceMeters, 0.01)
    }

    @Test
    fun eachNewWeatherReadingIsOneEventInCelsius() = runTest {
        recorder().start(backgroundScope, session)
        runCurrent()

        val reading = WeatherInfo(locationName = "A Illa", temperature = 68, temperatureUnit = "°F", type = WeatherConditionType.CLEAR)
        weather.value = reading
        runCurrent()
        weather.value = reading.copy(timestamp = reading.timestamp + 1)
        runCurrent()
        advanceTimeBy(10_001)

        val recorded = events.filterIsInstance<RideEvent.Weather>()
        assertEquals(1, recorded.size)
        assertEquals(20.0, recorded.single().celsius, 1e-9)
        assertEquals("A Illa", recorded.single().place)
    }

    @Test
    fun aReadingThatOnlyRenamesThePlaceIsNoNewEvent() = runTest {
        recorder().start(backgroundScope, session)
        runCurrent()

        val reading = WeatherInfo(locationName = "Fisterra", temperature = 12, temperatureUnit = "°C", type = WeatherConditionType.CLOUDY)
        weather.value = reading
        runCurrent()
        weather.value = reading.copy(locationName = "Corcubión", timestamp = reading.timestamp + 1)
        runCurrent()
        weather.value = reading.copy(temperature = 11, timestamp = reading.timestamp + 2)
        runCurrent()
        advanceTimeBy(10_001)

        val recorded = events.filterIsInstance<RideEvent.Weather>()
        assertEquals(listOf(12.0, 11.0), recorded.map { it.celsius })
    }

    @Test
    fun aMarkerCarriesThePositionOfTheLastFix() = runTest {
        recorder().start(backgroundScope, session)
        runCurrent()
        positions.emitted.emit(fixAt(0, origin, speed = 10.0))
        runCurrent()

        markers.emit(MarkerKind.CALL_INCOMING)
        runCurrent()
        advanceTimeBy(10_001)

        val marker = events.filterIsInstance<RideEvent.Marker>().single()
        assertEquals(MarkerKind.CALL_INCOMING, marker.kind)
        assertEquals(42.5, marker.latitude!!, 1e-9)
    }

    @Test
    fun stoppingDeliversWhatIsPendingAndCloses() = runTest {
        val recorder = recorder()
        recorder.start(backgroundScope, session)
        runCurrent()
        riding(3).forEach { positions.emitted.emit(it) }
        runCurrent()

        recorder.stop("DISCONNECT")
        runCurrent()

        assertEquals(3, (commands[commands.size - 2] as RideCommand.Append).fixes.size)
        assertEquals(RideCommand.Close("seg", CloseKind.SESSION_CLOSED, "DISCONNECT", T0), commands.last())
        assertEquals(0, positions.active)
        assertNull(recorder.live.value)
    }

    @Test
    fun withoutTheGrantNoFixIsAskedForUntilItArrives() = runTest {
        granted.value = false
        val recorder = recorder()
        recorder.start(backgroundScope, session)
        runCurrent()

        assertEquals(emptyList<GnssRequest>(), positions.requests)
        assertEquals(LiveRideStatus.LOCATION_NEEDS_APP, recorder.live.value!!.status)

        granted.value = true
        runCurrent()
        advanceTimeBy(10_001)

        assertEquals(1, positions.requests.size)
        assertEquals(MarkerKind.LOCATION_NEEDS_APP, events.filterIsInstance<RideEvent.Marker>().first().kind)
    }

    @Test
    fun aDisabledLogRecordsNothing() = runTest {
        settings.value = RideSettings(enabled = false)
        val recorder = recorder()
        recorder.start(backgroundScope, session)
        runCurrent()

        assertEquals(emptyList<RideCommand>(), commands)
        assertEquals(emptyList<GnssRequest>(), positions.requests)
        assertNull(recorder.live.value)
    }

    @Test
    fun turningTheLogOffMidRideClosesTheSegment() = runTest {
        recorder().start(backgroundScope, session)
        runCurrent()

        settings.value = RideSettings(enabled = false)
        runCurrent()

        assertEquals(CloseKind.SESSION_CLOSED, (commands.last() as RideCommand.Close).kind)
        assertEquals(0, positions.active)
    }

    @Test
    fun withTheGpsOffTheSegmentIsMarkedAndAsksForFixesOnceItIsTurnedOn() = runTest {
        gnssOn.value = false
        recorder().start(backgroundScope, session)
        runCurrent()

        assertEquals(0, positions.active)
        gnssOn.value = true
        runCurrent()
        assertEquals(1, positions.active)
        advanceTimeBy(10_001)
        assertTrue(events.any { it is RideEvent.Marker && it.kind == MarkerKind.GNSS_DISABLED })
    }

    @Test
    fun theBarometerIsReadOnlyWhileFixesCanBeAskedFor() = runTest {
        granted.value = false
        recorder().start(backgroundScope, session)
        runCurrent()

        assertEquals(0, pressureCollectors)
        granted.value = true
        runCurrent()
        assertEquals(1, pressureCollectors)
    }
}
