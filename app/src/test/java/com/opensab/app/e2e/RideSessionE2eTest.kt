package com.opensab.app.e2e

import com.opensab.app.ui.MainDispatcherRule
import com.opensab.domain.ride.Fix
import com.opensab.domain.ride.store.CloseKind
import com.opensab.domain.ride.store.FileRideStore
import com.opensab.domain.ride.store.RideDocument
import com.opensab.domain.settings.RideSettings
import com.opensab.sab.session.SabSessionState
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** Every session records the ride, through the controller and the real participant list. */
@OptIn(ExperimentalCoroutinesApi::class)
class RideSessionE2eTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val start = 1_781_429_400_000L

    private fun fixes(fromSecond: Int, count: Int, fromMeters: Double = 0.0) = (0 until count).map {
        val second = fromSecond + it
        Fix(
            timeMillis = start + second * 1_000L,
            latitude = 42.5,
            longitude = -8.8 + (fromMeters + it * 10.0) / 82_000.0,
            speedMps = 10.0,
            horizontalAccuracyMeters = 4.0,
        )
    }

    private suspend fun TestScope.ride(harness: SessionHarness, fixes: List<Fix>) {
        fixes.forEach { harness.ridePositions.emit(it) }
        runCurrent()
    }

    private suspend fun FileRideStore.settled(): List<RideDocument> {
        flush()
        return rides.value
    }

    @Test
    fun `a session that ends leaves a closed segment with its summary`() = runTest {
        val harness = SessionHarness(backgroundScope)
        assertTrue(harness.connect().isSuccess)
        runCurrent()

        ride(harness, fixes(0, 30))
        harness.disconnect()
        runCurrent()

        val ride = harness.rideStore.settled().single()
        val segment = harness.rideStore.load(ride.id)!!.segments.single()
        assertEquals(CloseKind.SESSION_CLOSED, segment.document!!.closeKind)
        assertEquals(30, segment.fixes.size)
        assertTrue(ride.summary!!.distanceMeters > 250.0)
        assertEquals(0, harness.ridePositions.active)
    }

    @Test
    fun `a reconnection within the window continues the same ride`() = runTest {
        val harness = SessionHarness(backgroundScope)
        harness.connect()
        runCurrent()
        ride(harness, fixes(0, 10))
        harness.disconnect()
        runCurrent()
        advanceTimeBy(30_000)

        harness.connect()
        runCurrent()
        ride(harness, fixes(40, 10, fromMeters = 100.0))
        harness.disconnect()
        runCurrent()

        assertEquals(2, harness.rideStore.settled().single().segmentIds.size)
    }

    @Test
    fun `with the log off nothing is written`() = runTest {
        val harness = SessionHarness(backgroundScope)
        harness.settings.updateSettings { it.copy(rides = RideSettings(enabled = false)) }
        harness.connect()
        runCurrent()
        harness.disconnect()
        runCurrent()

        assertEquals(emptyList<RideDocument>(), harness.rideStore.settled())
        assertEquals(0, harness.ridePositions.requests.size)
    }

    @Test
    fun `without the location type no fix is asked for until the service is promoted`() = runTest {
        val harness = SessionHarness(backgroundScope)
        harness.rideLocationGranted.value = false
        harness.connect()
        runCurrent()
        assertEquals(0, harness.ridePositions.requests.size)

        harness.rideLocationGranted.value = true
        runCurrent()

        assertEquals(1, harness.ridePositions.requests.size)
        assertTrue(harness.sessions.state.value is SabSessionState.Connected)
    }
}
