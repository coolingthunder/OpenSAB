package com.opensab.domain.ride

import com.opensab.domain.geo.GeoMath
import com.opensab.domain.geo.LatLon
import org.junit.Assert.assertEquals
import org.junit.Test

class MergeRuleTest {

    private val p = LatLon(42.5, -8.8)
    private val tenOClock = T0
    private val fifteenMinutes = 15 * 60_000L
    private val previous = PreviousSegment("ride", "F8:55", endMillis = tenOClock, endPosition = p)

    private fun minutes(m: Long) = tenOClock + m * 60_000
    private fun north(meters: Double) = GeoMath.offsetMeters(p, northMeters = meters, eastMeters = 0.0)

    private fun decide(startMillis: Long, firstFix: LatLon?, window: Long = fifteenMinutes, vehicle: String = "F8:55", before: PreviousSegment? = previous) =
        MergeRule.joins(before, vehicle, startMillis, window, firstFix)

    @Test
    fun goldenTwelveMinutesAndThreeHundredMetresIsTheSameRide() {
        assertEquals(true, decide(minutes(12), north(300.0)))
    }

    @Test
    fun goldenTwentyMinutesIsANewRide() {
        assertEquals(false, decide(minutes(20), north(300.0)))
    }

    @Test
    fun goldenFiveKilometresAwayIsANewRide() {
        assertEquals(false, decide(minutes(5), north(5_000.0)))
    }

    @Test
    fun goldenWithoutAFixItDecidesByTimeAlone() {
        assertEquals(true, decide(minutes(5), firstFix = null))
    }

    @Test
    fun anotherMotorcycleIsANewRide() {
        assertEquals(false, decide(minutes(1), north(10.0), vehicle = "AA:BB"))
    }

    @Test
    fun aZeroWindowNeverJoins() {
        assertEquals(false, decide(minutes(0), north(10.0), window = 0))
    }

    @Test
    fun withoutAPreviousSegmentItIsANewRide() {
        assertEquals(false, decide(minutes(1), north(10.0), before = null))
    }
}
