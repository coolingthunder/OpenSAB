package com.opensab.app.source.ride

import com.opensab.domain.ride.GnssRequest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GnssRequestMappingTest {

    private val location = LocationFields(
        timeMillis = 1_781_429_400_000L,
        latitude = 42.5,
        longitude = -8.8,
        altitude = 62.0,
        mslAltitude = 12.34,
        speed = 13.89f,
        bearing = 90.5f,
        accuracy = 4.2f,
        verticalAccuracy = null,
        satellites = 9,
    )

    @Test
    fun everyRequestIsHighAccuracyWithItsIntervalDistanceAndBatch() {
        val platform = GnssRequestMapping.platformRequest(GnssRequest(3_000, 10.0, 10_000))

        assertEquals(PlatformLocationRequest(intervalMillis = 3_000, minUpdateDistanceMeters = 10f, maxUpdateDelayMillis = 10_000), platform)
    }

    @Test
    fun theSeaLevelAltitudeWinsWhenThePlatformHasIt() {
        val fix = GnssRequestMapping.fixOf(location)

        assertEquals(12.34, fix.altitudeMeters!!, 1e-6)
        assertTrue(fix.altitudeIsMsl)
    }

    @Test
    fun withoutItTheEllipsoidAltitudeIsKeptAndMarked() {
        val fix = GnssRequestMapping.fixOf(location.copy(mslAltitude = null))

        assertEquals(62.0, fix.altitudeMeters!!, 1e-6)
        assertFalse(fix.altitudeIsMsl)
    }

    @Test
    fun aLocationWithoutSpeedHasNoDoppler() {
        assertNull(GnssRequestMapping.fixOf(location.copy(speed = null)).speedMps)
    }

    @Test
    fun theReportedFieldsCarryOver() {
        val fix = GnssRequestMapping.fixOf(location)

        assertEquals(13.89, fix.speedMps!!, 1e-5)
        assertEquals(90.5, fix.bearingDegrees!!, 1e-5)
        assertEquals(4.2, fix.horizontalAccuracyMeters!!, 1e-5)
        assertNull(fix.verticalAccuracyMeters)
        assertEquals(9, fix.satellites)
    }
}
