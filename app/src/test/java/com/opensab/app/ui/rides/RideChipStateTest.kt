package com.opensab.app.ui.rides

import com.opensab.domain.ride.LiveRide
import com.opensab.domain.ride.LiveRideStatus
import org.junit.Assert.assertEquals
import org.junit.Test

class RideChipStateTest {

    private val recording = LiveRide("s", 0L, 1_000.0, LiveRideStatus.RECORDING)

    @Test
    fun aRideBeingRecordedShowsItself() {
        assertEquals(RideChipState.Live(recording), RideChipState.of(recording, enabled = true, preciseGranted = true))
    }

    @Test
    fun withoutTheLocationTypeTheLiveRideSaysSo() {
        val waiting = recording.copy(status = LiveRideStatus.LOCATION_NEEDS_APP)

        assertEquals(RideChipState.Live(waiting), RideChipState.of(waiting, enabled = true, preciseGranted = true))
    }

    @Test
    fun withoutPreciseLocationItAsksForIt() {
        assertEquals(RideChipState.NeedsPrecise, RideChipState.of(recording, enabled = true, preciseGranted = false))
    }

    @Test
    fun aLogTurnedOffSaysItIsOff() {
        assertEquals(RideChipState.Off, RideChipState.of(null, enabled = false, preciseGranted = true))
    }

    @Test
    fun aSessionWhoseRecorderHasNotStartedIsWaiting() {
        assertEquals(RideChipState.Starting, RideChipState.of(null, enabled = true, preciseGranted = true))
    }
}
