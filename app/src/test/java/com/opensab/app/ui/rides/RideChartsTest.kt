package com.opensab.app.ui.rides

import com.opensab.domain.ride.Fix
import com.opensab.domain.ride.metrics.Distance
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RideChartsTest {

    private val t0 = 1_781_429_400_000L

    private fun line(from: Int, count: Int) = (from until from + count).map {
        Fix(t0 + it * 1_000L, 42.5, -8.8 + it * 0.0001, altitudeMeters = if (it % 7 == 0) null else 10.0 + it % 50, speedMps = 10.0 + it % 9)
    }

    private val segments = listOf(line(0, 2_000), line(2_100, 1_500))

    @Test
    fun theDistanceAxisRunsAcrossSegmentsWithoutCountingTheGap() {
        val charts = RideCharts.of(segments)

        assertEquals(3_500, charts.distances.size)
        assertEquals(0.0, charts.distances.first(), 0.0)
        assertEquals(Distance.rideMeters(segments), charts.distances.last(), 1e-6)
        assertTrue(charts.distances.zipWithNext().all { (a, b) -> b >= a })
    }

    @Test
    fun eachChartKeepsAtMostThreeHundredPointsAndItsEnds() {
        val charts = RideCharts.of(segments)

        assertTrue(charts.speed.size <= 300)
        assertEquals(0.0, charts.speed.first().x, 0.0)
        assertEquals(charts.distances.last(), charts.speed.last().x, 1e-6)
        assertTrue(charts.altitude.size <= 300)
    }

    @Test
    fun aRideWithoutAltitudeHasNoAltitudeChart() {
        val flat = listOf(line(0, 10).map { it.copy(altitudeMeters = null) })

        assertEquals(emptyList<Any>(), RideCharts.of(flat).altitude)
    }

    @Test
    fun aSingleAltitudeSpikeIsNotDrawn() {
        val fixes = line(0, 30).mapIndexed { i, fix -> fix.copy(altitudeMeters = if (i == 15) 60.0 else 10.0) }

        val charts = RideCharts.of(listOf(fixes))

        assertEquals(10.0, charts.altitude.maxOf { it.y }, 1e-9)
    }

    @Test
    fun aSpikeOfSeveralSecondsIsFlattenedLikeTheClimbIs() {
        val fixes = line(0, 60).mapIndexed { i, fix -> fix.copy(altitudeMeters = if (i in 30..34) 40.0 else 10.0) }

        val charts = RideCharts.of(listOf(fixes))

        assertTrue(charts.altitude.maxOf { it.y } < 20.0)
    }

    @Test
    fun withPressureTheChartFollowsTheBarometerLikeTheClimb() {
        val fixes = line(0, 60).map { it.copy(altitudeMeters = 500.0, pressureHpa = 1_013.25) }

        val charts = RideCharts.of(listOf(fixes))

        assertEquals(0.0, charts.altitude.maxOf { it.y }, 0.5)
    }

    @Test
    fun theBarometerIsAnchoredOnceForTheWholeRideSoSegmentsDoNotStep() {
        // Same pressure throughout; the receiver reads 100 m in the first segment and 110 m in the second.
        fun segment(from: Int, gnss: Double) = line(from, 90).map {
            it.copy(altitudeMeters = gnss, altitudeIsMsl = true, verticalAccuracyMeters = 3.0, pressureHpa = 1_013.25)
        }

        val altitudes = RideCharts.of(listOf(segment(0, 100.0), segment(700, 110.0))).altitude.map { it.y }

        assertEquals(0.0, altitudes.max() - altitudes.min(), 0.5)
    }

    /** A circle at 15 m/s turning 10° a second asks for ~15° of lean, on either hand alike. */
    @Test
    fun theLeanChartFollowsTheTurnsAndIsFlatOnAStraight() {
        val circle = (0 until 60).map {
            Fix(t0 + it * 1_000L, 42.5 + it * 0.0001, -8.8, speedMps = 15.0, bearingDegrees = (it * 10.0) % 360)
        }
        val straight = (0 until 60).map {
            Fix(t0 + it * 1_000L, 42.5, -8.8 + it * 0.0002, speedMps = 15.0, bearingDegrees = 90.0)
        }

        assertEquals(15.0, RideCharts.of(listOf(circle)).lean.drop(2).map { it.y }.average(), 1.0)
        assertTrue(RideCharts.of(listOf(straight)).lean.all { it.y == 0.0 })
    }
}
