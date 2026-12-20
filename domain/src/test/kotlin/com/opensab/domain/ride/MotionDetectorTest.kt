package com.opensab.domain.ride

import com.opensab.domain.geo.LatLon
import org.junit.Assert.assertEquals
import org.junit.Test

class MotionDetectorTest {

    private val origin = LatLon(42.5, -8.8)

    private fun MotionDetector.feed(seconds: Long, speed: Double?, eastMeters: Double = 0.0): MotionState =
        update(fixAt(seconds, east(origin, eastMeters), speed = speed))

    @Test
    fun startsStopped() {
        assertEquals(MotionState.STOPPED, MotionDetector().feed(0, speed = 0.0))
    }

    @Test
    fun startsMovingAtTwoAndAHalfMetresPerSecond() {
        val detector = MotionDetector()

        assertEquals(MotionState.STOPPED, detector.feed(0, speed = 2.4))
        assertEquals(MotionState.MOVING, detector.feed(1, speed = 2.5))
    }

    @Test
    fun nineSecondsBelowOneMetrePerSecondIsStillMoving() {
        val detector = MotionDetector().apply { feed(0, speed = 10.0) }

        (1L..9L).forEach { detector.feed(it, speed = 0.5) }

        assertEquals(MotionState.MOVING, detector.feed(10, speed = 0.5))
    }

    @Test
    fun tenSecondsBelowOneMetrePerSecondIsStopped() {
        val detector = MotionDetector().apply { feed(0, speed = 10.0) }

        (1L..10L).forEach { detector.feed(it, speed = 0.5) }

        assertEquals(MotionState.STOPPED, detector.feed(11, speed = 0.5))
        assertEquals(T0 + 1_000, detector.stoppedSinceMillis)
    }

    @Test
    fun aSpeedBetweenTheThresholdsKeepsMovingAndResetsTheStopClock() {
        val detector = MotionDetector().apply { feed(0, speed = 10.0) }

        (1L..8L).forEach { detector.feed(it, speed = 0.5) }
        detector.feed(9, speed = 1.5)
        (10L..18L).forEach { detector.feed(it, speed = 0.5) }

        assertEquals(MotionState.MOVING, detector.feed(19, speed = 0.5))
    }

    @Test
    fun usesTheImpliedSpeedWhenTheFixHasNoDoppler() {
        val detector = MotionDetector().apply { feed(0, speed = null, eastMeters = 0.0) }

        assertEquals(MotionState.MOVING, detector.feed(1, speed = null, eastMeters = 20.0))
    }

    @Test
    fun stoppedSinceIsTheFirstFixWhileItNeverMoved() {
        val detector = MotionDetector().apply { feed(0, speed = 0.0) }

        detector.feed(30, speed = 0.0)

        assertEquals(T0, detector.stoppedSinceMillis)
    }
}
