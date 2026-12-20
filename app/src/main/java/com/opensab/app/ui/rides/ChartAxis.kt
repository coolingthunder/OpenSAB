package com.opensab.app.ui.rides

import com.opensab.app.ui.rides.map.ChartPoint
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow

/** Round axis ticks for the ride charts, in the units the rider reads. Pure. */
object ChartAxis {

    private val STEPS = doubleArrayOf(1.0, 2.0, 2.5, 5.0, 10.0)

    /**
     * Evenly spaced round values from at or below [min] to at or above [max], at most [maxIntervals]
     * apart: the smallest step of 1, 2, 2.5 or 5 times a power of ten that fits.
     */
    fun ticks(min: Double, max: Double, maxIntervals: Int = 5): List<Double> {
        if (max <= min) return listOf(floor(min), floor(min) + 1)
        val span = max - min
        val raw = span / maxIntervals
        val magnitude = 10.0.pow(floor(log10(raw)))
        val step = STEPS.map { it * magnitude }.first { it >= raw - 1e-9 }
        val low = floor(min / step) * step
        val high = ceil(max / step) * step
        val count = ((high - low) / step).let { kotlin.math.round(it).toInt() }
        return (0..count).map { low + it * step + 0.0 }
    }

    /** The series' value at [x], straight between its two neighbours; held flat past either end. */
    fun valueAt(points: List<ChartPoint>, x: Double): Double {
        if (x <= points.first().x) return points.first().y
        if (x >= points.last().x) return points.last().y
        val after = points.indexOfFirst { it.x >= x }
        val a = points[after - 1]
        val b = points[after]
        val t = if (b.x > a.x) (x - a.x) / (b.x - a.x) else 0.0
        return a.y + (b.y - a.y) * t
    }
}
