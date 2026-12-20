package com.opensab.domain.ride.metrics

import com.opensab.domain.geo.LatLon
import com.opensab.domain.ride.east
import com.opensab.domain.ride.fixAt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LeanAndCurvesTest {

    private val origin = LatLon(42.5, -8.8)

    @Test
    fun goldenTenDegreesPerSecondAtTwentyMetresPerSecondLeansNineteenAndAHalfRight() {
        assertEquals(19.59, Lean.estimate(20.0, 80.0, 90.0, 1_000)!!, 0.01)
    }

    @Test
    fun goldenTheTurnAcrossNorthIsTenDegreesNotThreeHundredAndForty() {
        assertEquals(19.59, Lean.estimate(20.0, 355.0, 5.0, 1_000)!!, 0.01)
    }

    @Test
    fun goldenALeftTurnLeansNegative() {
        assertEquals(-19.59, Lean.estimate(20.0, 90.0, 80.0, 1_000)!!, 0.01)
    }

    @Test
    fun goldenBelowFiveMetresPerSecondThereIsNoEstimate() {
        assertNull(Lean.estimate(4.0, 80.0, 90.0, 1_000))
    }

    @Test
    fun aTurnSharperThanAStreetBikeCanLeanIsNoiseNotAnEstimate() {
        assertNull(Lean.estimate(40.0, 0.0, 90.0, 1_000))
        assertEquals(54.0, Lean.estimate(20.0, 0.0, 39.5, 1_000)!!, 1.0)
    }

    @Test
    fun theAlignedSeriesKeepsOnePlacePerPairOfFixesSoASlowStretchDoesNotShiftTheRest() {
        val fixes = listOf(
            fixAt(0, origin, speed = 20.0, bearing = 80.0),
            fixAt(1, east(origin, 20.0), speed = 2.0, bearing = 90.0),
            fixAt(2, east(origin, 22.0), speed = 2.0, bearing = 100.0),
            fixAt(3, east(origin, 42.0), speed = 20.0, bearing = 110.0),
        )

        val aligned = Lean.aligned(fixes)

        assertEquals(3, aligned.size)
        assertNull(aligned[1])
        // The pair either side of the slow one averages 11 m/s turning 10 degrees a second.
        assertEquals(11.08, aligned[2]!!, 0.01)
    }

    @Test
    fun twoSpikesInARowDoNotMakeTheMaximum() {
        assertEquals(12.0, Lean.maxRight(listOf(10.0, 12.0, 50.0, 52.0, 11.0, 10.0, 12.0))!!, 1e-9)
    }

    @Test
    fun aSeriesNeedsBothBearings() {
        val fixes = listOf(
            fixAt(0, origin, speed = 20.0, bearing = 80.0),
            fixAt(1, east(origin, 20.0), speed = 20.0, bearing = null),
            fixAt(2, east(origin, 40.0), speed = 20.0, bearing = 90.0),
        )

        assertEquals(emptyList<Double>(), Lean.series(fixes))
    }

    @Test
    fun maximaPerSideComeFromTheMovingMedian() {
        val series = listOf(5.0, 20.0, 21.0, 40.0, 22.0, -10.0, -30.0, -31.0, -29.0)

        assertEquals(21.0, Lean.maxRight(series)!!, 1e-9)
        assertEquals(29.0, Lean.maxLeft(series)!!, 1e-9)
    }

    private fun turning(degrees: List<Double>, speed: Double = 10.0) =
        degrees.mapIndexed { i, bearing -> fixAt(i.toLong(), east(origin, i * 10.0), speed = speed, bearing = bearing) }

    private fun ramp(start: Double, stepDegrees: Double, steps: Int) = (0..steps).map { start + it * stepDegrees }

    @Test
    fun aThirtyDegreeTurnAtThreeDegreesPerSecondIsACurve() {
        val stats = Curves.of(turning(ramp(0.0, 3.0, 10)))

        assertEquals(0, stats.left)
        assertEquals(1, stats.right)
        assertEquals(300.0, stats.curvinessDegreesPerKm, 0.01)
    }

    @Test
    fun aTwentyFiveDegreeTurnIsNotACurve() {
        assertEquals(0, Curves.of(turning(ramp(0.0, 5.0, 5))).right)
    }

    @Test
    fun aLeftCurveIsCountedLeft() {
        assertEquals(1, Curves.of(turning(ramp(90.0, -4.0, 10))).left)
    }

    @Test
    fun ninetyDegreesOverOneKilometreIsNinetyDegreesPerKilometre() {
        val bearings = List(10) { 0.0 } + ramp(3.0, 3.0, 29) + List(61) { 90.0 }

        assertEquals(90.0, Curves.of(turning(bearings)).curvinessDegreesPerKm, 0.01)
    }
}
