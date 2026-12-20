package com.opensab.domain.ride.metrics

import com.opensab.domain.geo.GeoMath
import com.opensab.domain.ride.Fix

object Distance {

    private const val STATIONARY_BELOW_MPS = 0.5
    private const val MAX_JITTER_METERS = 10.0

    private fun Fix.isStationary(): Boolean =
        speedMps != null && speedMps >= 0.0 && speedMps < STATIONARY_BELOW_MPS

    internal fun legMeters(a: Fix, b: Fix): Double {
        val meters = GeoMath.haversineMeters(a.position, b.position)
        return if (meters <= MAX_JITTER_METERS && a.isStationary() && b.isStationary()) 0.0 else meters
    }

    /** Great-circle length of one segment, fix to fix. A gap inside it counts as the straight line. */
    fun meters(fixes: List<Fix>): Double =
        fixes.zipWithNext(::legMeters).sum()

    /** What the motorcycle moved with the ignition off between segments was not ridden: nothing is added. */
    fun rideMeters(segments: List<List<Fix>>): Double = segments.sumOf(::meters)
}
