package com.opensab.domain.geo

import org.junit.Assert.assertEquals
import org.junit.Test

class GeoMathTest {

    @Test
    fun haversineMatchesTheThreeLegsOfTheReferenceRide() {
        val a = LatLon(42.5, -8.8)
        val b = LatLon(42.5, -8.79)
        val c = LatLon(42.509, -8.79)
        val d = LatLon(42.509, -8.8)

        assertEquals(819.815, GeoMath.haversineMeters(a, b), 0.01)
        assertEquals(1_000.754, GeoMath.haversineMeters(b, c), 0.01)
        assertEquals(819.697, GeoMath.haversineMeters(c, d), 0.01)
    }

    @Test
    fun sameCoordinatesAreZeroMetresApart() {
        val madrid = LatLon(40.4168, -3.7038)

        assertEquals(0.0, GeoMath.haversineMeters(madrid, madrid), 0.001)
    }

    @Test
    fun madridToToledoIsAboutSixtySevenKilometres() {
        val distance = GeoMath.haversineMeters(LatLon(40.4168, -3.7038), LatLon(39.8581, -4.0226))

        assertEquals(67_500.0, distance, 1_000.0)
    }

    @Test
    fun angularDeltaWrapsAroundNorth() {
        assertEquals(10.0, GeoMath.angularDelta(355.0, 5.0), 1e-9)
        assertEquals(-10.0, GeoMath.angularDelta(5.0, 355.0), 1e-9)
        assertEquals(-10.0, GeoMath.angularDelta(90.0, 80.0), 1e-9)
    }

    @Test
    fun angularDeltaOfHalfATurnIsPositive() {
        assertEquals(180.0, GeoMath.angularDelta(0.0, 180.0), 1e-9)
        assertEquals(180.0, GeoMath.angularDelta(180.0, 0.0), 1e-9)
    }

    @Test
    fun bearingDueEastIsNinetyDegrees() {
        assertEquals(90.0, GeoMath.bearingDegrees(LatLon(0.0, 0.0), LatLon(0.0, 0.01)), 1e-6)
    }

    @Test
    fun bearingDueSouthIsOneHundredEightyDegrees() {
        assertEquals(180.0, GeoMath.bearingDegrees(LatLon(42.5, -8.8), LatLon(42.4, -8.8)), 1e-6)
    }

    @Test
    fun offsetMetersLandsAtTheRequestedDistance() {
        val origin = LatLon(42.0, -8.0)

        val east = GeoMath.offsetMeters(origin, northMeters = 0.0, eastMeters = 1_200.0)
        val north = GeoMath.offsetMeters(origin, northMeters = 500.0, eastMeters = 0.0)

        assertEquals(1_200.0, GeoMath.haversineMeters(origin, east), 0.01)
        assertEquals(500.0, GeoMath.haversineMeters(origin, north), 0.01)
    }
}
