package com.opensab.app.ui.rides.map

import kotlin.math.abs

data class ChartPoint(val x: Double, val y: Double)

/** Largest-Triangle-Three-Buckets: a chart of thousands of fixes drawn with a few hundred points, peaks kept. */
object Lttb {

    fun downsample(points: List<ChartPoint>, threshold: Int): List<ChartPoint> {
        if (threshold >= points.size || threshold < 3) return points
        val sampled = ArrayList<ChartPoint>(threshold)
        val every = (points.size - 2).toDouble() / (threshold - 2)
        var a = 0
        sampled += points[0]
        for (i in 0 until threshold - 2) {
            val nextStart = ((i + 1) * every).toInt() + 1
            val nextEnd = minOf(((i + 2) * every).toInt() + 1, points.size)
            var avgX = 0.0
            var avgY = 0.0
            val nextCount = (nextEnd - nextStart).coerceAtLeast(1)
            for (j in nextStart until nextEnd) {
                avgX += points[j].x
                avgY += points[j].y
            }
            avgX /= nextCount
            avgY /= nextCount

            val start = (i * every).toInt() + 1
            val end = ((i + 1) * every).toInt() + 1
            var maxArea = -1.0
            var chosen = start
            for (j in start until end) {
                val area = abs(
                    (points[a].x - avgX) * (points[j].y - points[a].y) -
                        (points[a].x - points[j].x) * (avgY - points[a].y)
                )
                if (area > maxArea) {
                    maxArea = area
                    chosen = j
                }
            }
            sampled += points[chosen]
            a = chosen
        }
        sampled += points.last()
        return sampled
    }

    /** The index in the ascending [xs] nearest to [x]: a finger on the chart picks a fix. */
    fun indexAt(xs: List<Double>, x: Double): Int {
        if (xs.isEmpty()) return 0
        var low = 0
        var high = xs.lastIndex
        while (low < high) {
            val mid = (low + high) / 2
            if (xs[mid] < x) low = mid + 1 else high = mid
        }
        return if (low > 0 && abs(xs[low - 1] - x) <= abs(xs[low] - x)) low - 1 else low
    }
}
