package com.opensab.domain.ride.metrics

import com.opensab.domain.ride.Fix
import com.opensab.domain.ride.MotionDetector

object Speeds {

    /** The Doppler speed of each fix, or the one implied by the previous fix; a first fix without Doppler has none. */
    fun perFix(fixes: List<Fix>): List<Double> = fixes.mapIndexedNotNull { index, fix ->
        fix.speedMps ?: fixes.getOrNull(index - 1)?.let { MotionDetector.impliedSpeed(it, fix) }
    }

    /**
     * The highest of the moving medians of three consecutive values: an isolated spike is not a
     * maximum. With fewer than three values, the lowest, for the same reason.
     */
    fun robustMax(values: List<Double>): Double? =
        if (values.size < 3) values.minOrNull() else values.windowed(3) { it.sorted()[1] }.max()

    /** Null over no time at all. */
    fun average(meters: Double, millis: Long): Double? = if (millis <= 0) null else meters / (millis / 1_000.0)
}
