package com.opensab.domain.safety

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EmergencySmsFormatterTest {

    @Test
    fun formatsOsmCoordinateLinkAndVehicleName() {
        val sms = EmergencySmsFormatter.format(
            latitude = 42.232812,
            longitude = -8.722604,
            vehicleName = "Honda Forza 750",
        )
        assertEquals(
            "SOS OpenSAB: possible motorcycle crash detected (Honda Forza 750). Location: https://www.openstreetmap.org/?mlat=42.23281&mlon=-8.72260",
            sms,
        )
    }

    @Test
    fun formatsGracefullyWhenGpsIsUnavailable() {
        val sms = EmergencySmsFormatter.format(latitude = null, longitude = null, vehicleName = null)
        assertTrue(sms.startsWith("SOS OpenSAB:"))
        assertTrue(sms.contains("GPS location unavailable"))
    }
}
