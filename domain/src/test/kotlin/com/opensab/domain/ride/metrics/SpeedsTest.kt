package com.opensab.domain.ride.metrics

import com.opensab.domain.geo.LatLon
import com.opensab.domain.ride.east
import com.opensab.domain.ride.fixAt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SpeedsTest {

    @Test
    fun goldenRobustMaxIgnoresAnIsolatedSpike() {
        assertEquals(23.0, Speeds.robustMax(listOf(20.0, 21.0, 60.0, 22.0, 23.0))!!, 1e-9)
    }

    @Test
    fun goldenReferenceRideAverage() {
        assertEquals(14.668, Speeds.average(2_640.266, 180_000)!!, 0.001)
    }

    @Test
    fun anAverageOverNoTimeIsUnknown() {
        assertNull(Speeds.average(100.0, 0))
    }

    @Test
    fun robustMaxOfFewerThanThreeIsTheLowest() {
        assertEquals(20.0, Speeds.robustMax(listOf(30.0, 20.0))!!, 1e-9)
        assertNull(Speeds.robustMax(emptyList()))
    }

    @Test
    fun usesTheImpliedSpeedWhenTheDopplerIsMissing() {
        val origin = LatLon(42.5, -8.8)
        val fixes = listOf(
            fixAt(0, origin),
            fixAt(1, east(origin, 20.0)),
            fixAt(2, east(origin, 40.0), speed = 18.0),
        )

        val speeds = Speeds.perFix(fixes)

        assertEquals(2, speeds.size)
        assertEquals(20.0, speeds[0], 1e-6)
        assertEquals(18.0, speeds[1], 1e-9)
    }
}
