package com.opensab.domain.ride

import org.junit.Assert.assertEquals
import org.junit.Test

class SamplingPolicyTest {

    private val tenMinutes = 600_000L

    private fun decide(
        mode: RideGnssMode,
        charging: Boolean = false,
        battery: Int = 40,
        motion: MotionState = MotionState.MOVING,
        stoppedFor: Long = 0,
        screenOn: Boolean = true,
    ) = SamplingPolicy.decide(SamplingInput(mode, charging, battery, motion, stoppedFor, screenOn))

    private fun request(interval: Long, distance: Double = 0.0, delay: Long = 0) =
        SamplingDecision.Request(GnssRequest(interval, distance, delay))

    @Test
    fun goldenChargingAlwaysAsksEverySecond() {
        assertEquals(request(1_000), decide(RideGnssMode.BALANCED, charging = true, motion = MotionState.STOPPED, stoppedFor = tenMinutes))
    }

    @Test
    fun goldenBalancedStoppedForTenMinutesAsksEveryTenSeconds() {
        assertEquals(request(10_000), decide(RideGnssMode.BALANCED, motion = MotionState.STOPPED, stoppedFor = tenMinutes))
    }

    @Test
    fun goldenLowBatteryTurnsPreciseIntoSaver() {
        assertEquals(request(3_000, distance = 10.0), decide(RideGnssMode.PRECISE, battery = 12))
    }

    @Test
    fun goldenCriticalBatteryClosesTheSegment() {
        assertEquals(SamplingDecision.CloseLowBattery, decide(RideGnssMode.SAVER, battery = 4))
    }

    @Test
    fun chargingWinsOverCriticalBattery() {
        assertEquals(request(1_000), decide(RideGnssMode.SAVER, charging = true, battery = 4))
    }

    @Test
    fun preciseAsksEverySecondEvenStopped() {
        assertEquals(request(1_000), decide(RideGnssMode.PRECISE, motion = MotionState.STOPPED, stoppedFor = tenMinutes))
    }

    @Test
    fun balancedStoppedUnderThreeMinutesStillAsksEverySecond() {
        assertEquals(request(1_000), decide(RideGnssMode.BALANCED, motion = MotionState.STOPPED, stoppedFor = 179_999))
    }

    @Test
    fun saverMovingAsksEveryThreeSecondsOrTenMetres() {
        assertEquals(request(3_000, distance = 10.0), decide(RideGnssMode.SAVER))
    }

    @Test
    fun saverStoppedForThreeMinutesAsksEveryThirtySeconds() {
        assertEquals(request(30_000), decide(RideGnssMode.SAVER, motion = MotionState.STOPPED, stoppedFor = 180_000))
    }

    @Test
    fun screenOffBatchesTenSeconds() {
        assertEquals(request(1_000, delay = 10_000), decide(RideGnssMode.BALANCED, screenOn = false))
    }
}
