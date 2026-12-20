package com.opensab.app.ui.navigation

import com.opensab.domain.ride.LiveRide
import com.opensab.domain.ride.LiveRideStatus
import org.junit.Assert.assertEquals
import org.junit.Test
import com.opensab.sab.session.ConnectionStep
import com.opensab.sab.session.SabSessionState

class TabBadgesTest {

    @Test
    fun connectingHidesUpdateWithoutLightingBikeTab() {
        val session = SabSessionState.Connecting(ConnectionStep.entries.first())
        assertEquals(TabBadges(false, false, false), TabBadges.of(session, null, true))
        assertEquals(TabBadges(false, false, true), TabBadges.of(SabSessionState.Disconnected, null, true))
    }

    @Test
    fun noSessionAndNoRideMeansNoDots() {
        assertEquals(TabBadges(linked = false, recording = false), TabBadges.of(connected = false, live = null))
    }

    @Test
    fun aSessionLightsTheBikeTab() {
        assertEquals(TabBadges(linked = true, recording = false), TabBadges.of(connected = true, live = null))
    }

    @Test
    fun onlyARideActuallyRecordingLightsTheRidesTab() {
        val waiting = LiveRide("s", 0L, 0.0, LiveRideStatus.WAITING_FOR_FIX)

        assertEquals(false, TabBadges.of(true, waiting).recording)
        assertEquals(false, TabBadges.of(true, waiting.copy(status = LiveRideStatus.LOCATION_NEEDS_APP)).recording)
        assertEquals(true, TabBadges.of(true, waiting.copy(status = LiveRideStatus.RECORDING)).recording)
    }
}
