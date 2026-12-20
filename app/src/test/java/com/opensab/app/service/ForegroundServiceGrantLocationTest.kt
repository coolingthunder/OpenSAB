package com.opensab.app.service

import android.content.pm.ServiceInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ForegroundServiceGrantLocationTest {

    private val location = ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
    private val device = ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE

    @Test
    fun withoutAServiceThereIsNoLocation() {
        assertFalse(ForegroundServiceGrant(sdkInt = 34).locationGranted.value)
    }

    @Test
    fun onAndroid14ThePublishedBitIsProof() {
        val grant = ForegroundServiceGrant(sdkInt = 34)

        grant.publish(device or location, startedVisible = false)

        assertTrue(grant.locationGranted.value)
    }

    @Test
    fun onAndroid11To13TheBitCountsOnlyIfTakenVisible() {
        val grant = ForegroundServiceGrant(sdkInt = 31)

        grant.publish(device or location, startedVisible = false)
        assertFalse(grant.locationGranted.value)

        grant.publish(device or location, startedVisible = true)
        assertTrue(grant.locationGranted.value)
    }

    @Test
    fun aSilentlyDeniedLocationAsksForPromotion() {
        val grant = ForegroundServiceGrant(sdkInt = 31)

        grant.publish(device or location, startedVisible = false)

        assertTrue(grant.needsPromotion(wanted = device or location))
    }

    @Test
    fun leavingTheForegroundTakesTheLocationAway() {
        val grant = ForegroundServiceGrant(sdkInt = 34)
        grant.publish(device or location, startedVisible = true)

        grant.clear()

        assertEquals(false, grant.locationGranted.value)
    }
}
