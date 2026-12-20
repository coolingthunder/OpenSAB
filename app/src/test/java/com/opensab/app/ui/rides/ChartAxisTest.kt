package com.opensab.app.ui.rides

import com.opensab.app.ui.rides.map.ChartPoint
import org.junit.Assert.assertEquals
import org.junit.Test

class ChartAxisTest {

    @Test
    fun speedTicksAreRoundAndCoverTheTopSpeed() {
        assertEquals(listOf(0.0, 25.0, 50.0, 75.0, 100.0, 125.0), ChartAxis.ticks(0.0, 106.0))
    }

    @Test
    fun altitudeTicksReachBelowSeaLevelWhenTheSeriesDoes() {
        assertEquals(listOf(-5.0, 0.0, 5.0, 10.0, 15.0), ChartAxis.ticks(-3.0, 14.0))
    }

    @Test
    fun distanceTicksStepByWholeKilometres() {
        assertEquals(listOf(0.0, 1.0, 2.0, 3.0, 4.0, 5.0, 6.0), ChartAxis.ticks(0.0, 5.2, maxIntervals = 6))
    }

    @Test
    fun aFlatSeriesStillGetsTwoTicks() {
        assertEquals(listOf(10.0, 11.0), ChartAxis.ticks(10.0, 10.0))
    }

    @Test
    fun theValueUnderTheFingerIsInterpolatedBetweenPointsAndHeldAtTheEnds() {
        val points = listOf(ChartPoint(0.0, 10.0), ChartPoint(100.0, 30.0), ChartPoint(200.0, 20.0))

        assertEquals(20.0, ChartAxis.valueAt(points, 50.0), 1e-9)
        assertEquals(25.0, ChartAxis.valueAt(points, 150.0), 1e-9)
        assertEquals(10.0, ChartAxis.valueAt(points, -5.0), 1e-9)
        assertEquals(20.0, ChartAxis.valueAt(points, 999.0), 1e-9)
    }
}
