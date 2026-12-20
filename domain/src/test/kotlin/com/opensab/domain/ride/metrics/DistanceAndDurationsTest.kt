package com.opensab.domain.ride.metrics

import com.opensab.domain.geo.LatLon
import com.opensab.domain.ride.east
import com.opensab.domain.ride.fixAt
import com.opensab.domain.ride.referenceRide
import org.junit.Assert.assertEquals
import org.junit.Test

class DistanceAndDurationsTest {

    @Test
    fun parkedPixel7JitterAddsNeitherDistanceNorSplits() {
        val origin = LatLon(42.5, -8.8)
        for (total in listOf(24.0, 23.0, 36.0)) {
            val parked = (0L..6L).map { fixAt(it, east(origin, (it % 2) * total / 6), speed = 0.0) }
            val withoutSpeed = parked.map { it.copy(speedMps = null) }

            assertEquals(total, Distance.meters(withoutSpeed), 0.01)
            assertEquals(0.0, Distance.meters(parked), 0.0)
            assertEquals(emptyList<Split>(), Splits.of(listOf(parked)))
        }
    }

    @Test
    fun countsSlowManeuversMissingSpeedAndLargeGapsBetweenStops() {
        val origin = LatLon(42.5, -8.8)
        val start = fixAt(0, origin, speed = 0.0)
        val end = fixAt(8, east(origin, 4.0))

        assertEquals(4.0, Distance.meters(listOf(start, end)), 0.01)
        assertEquals(4.0, Distance.meters(listOf(start, end.copy(speedMps = 0.5))), 0.01)
        assertEquals(200.0, Distance.meters(listOf(start, fixAt(60, east(origin, 200.0), speed = 0.0))), 0.01)
    }

    @Test
    fun goldenReferenceRideDistance() {
        assertEquals(2_640.266, Distance.meters(referenceRide), 0.01)
    }

    @Test
    fun goldenReferenceRideDurations() {
        assertEquals(Durations(totalMillis = 180_000, movingMillis = 180_000), Durations.of(referenceRide))
    }

    @Test
    fun twoSegmentsDoNotAddTheStraightLineBetweenThem() {
        val first = referenceRide.take(2)
        val second = referenceRide.drop(2)

        val expected = Distance.meters(first) + Distance.meters(second)

        assertEquals(expected, Distance.rideMeters(listOf(first, second)), 1e-9)
        assertEquals(1_639.512, expected, 0.01)
    }

    @Test
    fun aFortyFiveSecondGapAtWalkingPaceIsNotMoving() {
        val origin = LatLon(42.5, -8.8)
        val riding = (0L..10L).map { fixAt(it, east(origin, it * 10.0), speed = 10.0) }
        val crawl = fixAt(55, east(origin, 145.0))

        val durations = Durations.of(riding + crawl)

        assertEquals(55_000L, durations.totalMillis)
        assertEquals(10_000L, durations.movingMillis)
    }

    @Test
    fun aSingleFixHasNoDuration() {
        assertEquals(Durations(0, 0), Durations.of(referenceRide.take(1)))
    }
}
