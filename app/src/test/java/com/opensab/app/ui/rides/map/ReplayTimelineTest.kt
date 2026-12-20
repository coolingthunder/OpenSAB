package com.opensab.app.ui.rides.map

import com.opensab.domain.geo.LatLon
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReplayTimelineTest {

    /** A straight line north, one fix a second, about 1 m apart. */
    private fun north(count: Int, startMillis: Long = 0L): Pair<List<LatLon>, List<Long>> =
        (0 until count).map { LatLon(42.0 + it * 0.00001, -8.8) } to (0 until count).map { startMillis + it * 1_000L }

    @Test
    fun timelineInterpolatesContinuouslyInRealTime() {
        val points = listOf(LatLon(42.0, -8.8), LatLon(42.01, -8.8))
        val timeline = ReplayTimeline.build(points, listOf(1_000L, 3_000L))!!

        assertEquals(2_000L, timeline.durationMillis)
        val mid = timeline.sample(1_000L)
        assertEquals(42.005, mid.position.latitude, 1e-6)
        assertEquals(-8.8, mid.position.longitude, 1e-6)
    }

    @Test
    fun stepsUnderTheCapKeepTheirRealTime() {
        val (points, times) = north(10)

        assertEquals(9_000L, ReplayTimeline.build(points, times)!!.durationMillis)
    }

    @Test
    fun aLongStopBetweenTwoFixesReplaysInAtMostThreeSeconds() {
        val points = listOf(LatLon(42.0, -8.8), LatLon(42.0, -8.8), LatLon(42.001, -8.8))
        val times = listOf(0L, 45 * 60_000L, 45 * 60_000L + 1_000L)

        assertEquals(ReplayTimeline.MAX_STEP_MILLIS + 1_000L, ReplayTimeline.build(points, times)!!.durationMillis)
    }

    @Test
    fun theGapBetweenTwoSegmentsIsCompressedToTheCap() {
        val (first, firstTimes) = north(5)
        val (second, secondTimes) = north(5, startMillis = 2 * 3_600_000L)

        val timeline = ReplayTimeline.build(first + second, firstTimes + secondTimes)!!

        assertEquals(4_000L + ReplayTimeline.MAX_STEP_MILLIS + 4_000L, timeline.durationMillis)
    }

    @Test
    fun withoutTimesTheTimelineMovesAtFifteenMetresASecond() {
        // About 30 m apart: two seconds at 15 m/s.
        val points = listOf(LatLon(42.0, -8.8), LatLon(42.00027, -8.8))

        assertEquals(2_000.0, ReplayTimeline.build(points, emptyList())!!.durationMillis.toDouble(), 50.0)
    }

    @Test
    fun withoutTimesALongJumpIsCappedToo() {
        val points = listOf(LatLon(42.0, -8.8), LatLon(42.5, -8.8))

        assertEquals(ReplayTimeline.MAX_STEP_MILLIS, ReplayTimeline.build(points, emptyList())!!.durationMillis)
    }

    @Test
    fun aRouteOfOnePointHasNothingToReplay() {
        assertNull(ReplayTimeline.build(listOf(LatLon(42.0, -8.8)), listOf(0L)))
    }

    @Test
    fun timesThatRunBackwardsNeverMoveTheReplayBack() {
        val points = listOf(LatLon(42.0, -8.8), LatLon(42.001, -8.8), LatLon(42.002, -8.8))
        val timeline = ReplayTimeline.build(points, listOf(0L, 2_000L, 1_000L))!!

        assertEquals(2_000L, timeline.durationMillis)
        assertEquals(42.002, timeline.sample(timeline.durationMillis).position.latitude, 1e-9)
    }

    @Test
    fun samplesBeyondEitherEndClampToTheFirstAndLastFix() {
        val (points, times) = north(4)
        val timeline = ReplayTimeline.build(points, times)!!

        assertEquals(points.first(), timeline.sample(-5_000L).position)
        assertEquals(points.last(), timeline.sample(60_000L).position)
        assertEquals(points.lastIndex, timeline.sample(60_000L).index)
    }

    @Test
    fun theSampleIndexIsTheNearestFix() {
        val (points, times) = north(3)
        val timeline = ReplayTimeline.build(points, times)!!

        assertEquals(0, timeline.sample(400L).index)
        assertEquals(1, timeline.sample(600L).index)
    }

    @Test
    fun theBearingFollowsTheRoadAndHoldsAtTheFinish() {
        val east = (0..10).map { LatLon(42.0, -8.8 + it * 0.01) }
        val timeline = ReplayTimeline.build(east, (0..10).map { it * 1_000L })!!

        assertEquals(90.0, timeline.sample(0L).bearingDegrees, 1.5)
        assertEquals(90.0, timeline.sample(timeline.durationMillis).bearingDegrees, 1.5)
    }

    @Test
    fun bearingLerpTakesShortestArcAcrossNorth() {
        assertEquals(0.0, ReplayTimeline.lerpBearing(350.0, 10.0, 0.5), 1e-6)
    }

    @Test
    fun replaySpeedCyclesThroughEveryFactor() {
        assertEquals(ReplaySpeed.X5, ReplaySpeed.X1.next())
        assertEquals(ReplaySpeed.X20, ReplaySpeed.X5.next())
        assertEquals(ReplaySpeed.X60, ReplaySpeed.X20.next())
        assertEquals(ReplaySpeed.X1, ReplaySpeed.X60.next())
    }

    @Test
    fun playingAdvancesByTheFrameTimeTimesTheSpeed() {
        val clock = ReplayClock(durationMillis = 10_000L)

        clock.advance(dtMillis = 16.0, factor = 20, held = false)

        assertEquals(320.0, clock.elapsedMillis, 1e-9)
        assertEquals(0.032f, clock.fraction, 1e-6f)
    }

    @Test
    fun aPausedOrHeldReplayDoesNotAdvance() {
        val clock = ReplayClock(durationMillis = 10_000L)

        assertFalse(clock.advance(dtMillis = 16.0, factor = 1, held = true))

        assertEquals(0.0, clock.elapsedMillis, 1e-9)
    }

    @Test
    fun aStalledFrameNeverJumpsMoreThanAHundredMilliseconds() {
        val clock = ReplayClock(durationMillis = 10_000L)

        clock.advance(dtMillis = 5_000.0, factor = 1, held = false)

        assertEquals(100.0, clock.elapsedMillis, 1e-9)
    }

    @Test
    fun scrubbingToTheEndDoesNotFinishTheReplay() {
        val clock = ReplayClock(durationMillis = 10_000L)

        clock.seek(1f)

        assertEquals(10_000.0, clock.elapsedMillis, 1e-9)
        assertFalse(clock.advance(dtMillis = 16.0, factor = 60, held = false))
    }

    @Test
    fun playingThroughTheEndFinishesTheReplay() {
        val clock = ReplayClock(durationMillis = 1_000L)
        clock.seek(0.99f)

        assertTrue(clock.advance(dtMillis = 16.0, factor = 5, held = false))
        assertEquals(1_000.0, clock.elapsedMillis, 1e-9)
    }

    @Test
    fun overStreetsTheReplayCameraGoesCloseIn() {
        assertEquals(15.8, ReplayCamera.zoom(imagery = null), 1e-9)
    }

    @Test
    fun overImageryTheReplayCameraStaysWithinHalfALevelOfTheSharpestTiles() {
        assertEquals(SatelliteImagery.EOX.maxZoom + 0.5, ReplayCamera.zoom(imagery = SatelliteImagery.EOX), 1e-9)
        assertEquals(15.8, ReplayCamera.zoom(imagery = SatelliteImagery.PNOA), 1e-9)
    }
}
