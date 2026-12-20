package com.opensab.domain.ride

import com.opensab.domain.geo.GeoMath
import com.opensab.domain.geo.LatLon
import org.junit.Assert.assertEquals
import org.junit.Test

class FixFilterTest {

    private val origin = LatLon(42.5, -8.8)
    private val a = fixAt(0, origin, accuracy = 5.0)
    private val b = fixAt(1, east(origin, 5.0), accuracy = 40.0)
    private val c = fixAt(2, GeoMath.offsetMeters(origin, northMeters = 2_000.0, eastMeters = 0.0), accuracy = 5.0)
    private val d = fixAt(2, east(origin, 10.0), accuracy = 5.0)

    @Test
    fun rejectsPixel7Eca0SpikeAndKeepsThePreviousAnchor() {
        val filter = FixFilter()
        filter.accept(fixAt(0, origin, speed = 4.29, altitude = 100.0))
        val spike = fixAt(1, east(origin, 41.7), speed = 3.54, altitude = 129.0)

        assertEquals(FixVerdict.REJECTED_JUMP, filter.accept(spike))
        assertEquals(FixVerdict.ACCEPTED, filter.accept(fixAt(2, east(origin, 8.0), speed = 4.0)))
    }

    @Test
    fun rejectsExcessiveSpeedWithoutDoppler() {
        val filter = FixFilter().apply { accept(a) }
        assertEquals(FixVerdict.REJECTED_JUMP, filter.accept(fixAt(1, east(origin, 90.0))))
    }

    @Test
    fun acceptsHighwaySpeedMissingDopplerAndTunnelGaps() {
        val filter = FixFilter().apply { accept(a.copy(speedMps = 72.0)) }
        assertEquals(FixVerdict.ACCEPTED, filter.accept(fixAt(1, east(origin, 75.0), speed = 75.0)))
        assertEquals(FixVerdict.ACCEPTED, filter.accept(fixAt(2, east(origin, 120.0))))
        assertEquals(FixVerdict.ACCEPTED, filter.accept(fixAt(3, east(origin, 160.0), speed = 5.0)))
        assertEquals(FixVerdict.ACCEPTED, filter.accept(fixAt(63, east(origin, 1960.0), speed = 5.0)))
    }

    @Test
    fun acceptsTheFirstFix() {
        assertEquals(FixVerdict.ACCEPTED, FixFilter().accept(a))
    }

    @Test
    fun rejectsPoorAccuracy() {
        val filter = FixFilter().apply { accept(a) }

        assertEquals(FixVerdict.REJECTED_ACCURACY, filter.accept(b))
    }

    @Test
    fun rejectsTeleport() {
        val filter = FixFilter().apply { accept(a); accept(b) }

        assertEquals(FixVerdict.REJECTED_JUMP, filter.accept(c))
    }

    @Test
    fun acceptsAfterRejection() {
        val filter = FixFilter().apply { accept(a); accept(b); accept(c) }

        assertEquals(FixVerdict.ACCEPTED, filter.accept(d))
    }

    @Test
    fun rejectsNonIncreasingTime() {
        val filter = FixFilter().apply { accept(a); accept(b); accept(c); accept(d) }

        assertEquals(FixVerdict.REJECTED_TIME, filter.accept(d.copy()))
    }

    @Test
    fun aFixWithoutAccuracyIsJudgedOnTimeAndJumpOnly() {
        val filter = FixFilter().apply { accept(a) }

        assertEquals(FixVerdict.ACCEPTED, filter.accept(d.copy(horizontalAccuracyMeters = null)))
    }
}
