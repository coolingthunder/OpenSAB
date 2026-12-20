package com.opensab.domain.ride

import com.opensab.domain.ride.metrics.StopKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.assertNull
import org.junit.Test

class RideSummarizerTest {

    @Test
    fun summariesThatCountedStationaryDriftAreRebuilt() {
        assertTrue(RideSummarizer.VERSION >= 5)
    }

    @Test
    fun goldenReferenceRideSummary() {
        val summary = RideSummarizer.summarize(listOf(referenceRide))!!

        assertEquals(RideSummarizer.VERSION, summary.summaryVersion)
        assertEquals(T0, summary.startMillis)
        assertEquals(T0 + 180_000, summary.endMillis)
        assertEquals(2_640.266, summary.distanceMeters, 0.01)
        assertEquals(180_000L, summary.durationMillis)
        assertEquals(180_000L, summary.movingMillis)
        assertEquals(14.668, summary.averageMovingSpeedMps!!, 0.001)
        assertEquals(14.668, summary.averageSpeedMps!!, 0.001)
        assertEquals(3, summary.splits.size)
    }

    @Test
    fun thePreviewDrawsTheRideFromStartToEnd() {
        val preview = RoutePreview.decode(RideSummarizer.summarize(listOf(referenceRide))!!.preview)

        assertEquals(42.5, preview.first().latitude, 1e-5)
        assertEquals(-8.8, preview.last().longitude, 1e-5)
    }

    @Test
    fun twoSegmentsAreOneRideWithTheIgnitionOffBetweenThem() {
        val first = referenceRide.take(2)
        val second = referenceRide.drop(2).map { it.copy(timeMillis = it.timeMillis + 600_000) }

        val summary = RideSummarizer.summarize(listOf(first, second))!!

        assertEquals(1_639.512, summary.distanceMeters, 0.01)
        assertEquals(120_000L, summary.durationMillis)
        assertEquals(T0 + 780_000, summary.endMillis)
        assertEquals(listOf(StopKind.IGNITION_OFF), summary.stops.map { it.kind })
        assertEquals(660_000L, summary.stops.single().durationMillis)
    }

    @Test
    fun aRideWithoutFixesHasNoSummary() {
        assertNull(RideSummarizer.summarize(listOf(emptyList(), emptyList())))
    }

    @Test
    fun summariesWrittenBeforeTheClimbWasSmoothedByTimeAreRebuilt() {
        // Version 1 counted barometer swings at speed as climb (145 m on 5 km of flat coast).
        assertTrue(RideSummarizer.VERSION >= 2)
    }

    @Test
    fun summariesWhoseLeanWasPinnedToTheCeilingAreRebuilt() {
        // Version 2 clamped bearing glitches to 60 degrees and took them as the maximum lean.
        assertTrue(RideSummarizer.VERSION >= 3)
    }

    @Test
    fun summariesWhoseSplitsDoNotKnowWhenTheyEndedAreRebuilt() {
        // Version 3 splits had no end time, so the table could not mark the kilometre with a stop.
        assertTrue(RideSummarizer.VERSION >= 4)
    }
}
