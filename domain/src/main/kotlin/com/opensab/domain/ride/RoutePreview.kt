package com.opensab.domain.ride

import com.opensab.domain.geo.GeoMath
import com.opensab.domain.geo.LatLon
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToLong

/**
 * The small drawing of a ride for the list: Douglas-Peucker down to [MAX_POINTS], stored as an
 * encoded polyline at 1e-5 precision so the list never has to open a track.
 */
object RoutePreview {

    const val MAX_POINTS = 64
    private const val PRECISION = 1e5

    fun simplify(points: List<LatLon>, maxPoints: Int = MAX_POINTS): List<LatLon> {
        if (points.size <= 2) return points
        var tolerance = 1.0
        var result = douglasPeucker(points, tolerance)
        while (result.size > maxPoints) {
            tolerance *= 2
            result = douglasPeucker(points, tolerance)
        }
        return result
    }

    fun encode(points: List<LatLon>): String = buildString {
        var lastLat = 0L
        var lastLon = 0L
        for (point in points) {
            val lat = (point.latitude * PRECISION).roundToLong()
            val lon = (point.longitude * PRECISION).roundToLong()
            appendValue(lat - lastLat)
            appendValue(lon - lastLon)
            lastLat = lat
            lastLon = lon
        }
    }

    fun decode(encoded: String): List<LatLon> {
        val points = mutableListOf<LatLon>()
        var index = 0
        var lat = 0L
        var lon = 0L

        fun next(): Long {
            var shift = 0
            var result = 0L
            while (true) {
                val chunk = encoded[index++].code - 63
                result = result or ((chunk and 0x1f).toLong() shl shift)
                shift += 5
                if (chunk < 0x20) break
            }
            return if (result and 1L != 0L) (result shr 1).inv() else result shr 1
        }

        while (index < encoded.length) {
            lat += next()
            lon += next()
            points += LatLon(lat / PRECISION, lon / PRECISION)
        }
        return points
    }

    private fun StringBuilder.appendValue(value: Long) {
        var v = if (value < 0) (value shl 1).inv() else value shl 1
        while (v >= 0x20) {
            append(((0x20 or (v and 0x1f).toInt()) + 63).toChar())
            v = v shr 5
        }
        append((v.toInt() + 63).toChar())
    }

    private fun douglasPeucker(points: List<LatLon>, toleranceMeters: Double): List<LatLon> {
        val keep = BooleanArray(points.size).apply {
            this[0] = true
            this[lastIndex] = true
        }
        val stack = ArrayDeque<Pair<Int, Int>>().apply { add(0 to points.lastIndex) }
        val lat0 = Math.toRadians(points.first().latitude)
        while (stack.isNotEmpty()) {
            val (first, last) = stack.removeLast()
            var farthest = -1
            var farthestDistance = toleranceMeters
            for (i in first + 1 until last) {
                val d = distanceToSegment(points[i], points[first], points[last], lat0)
                if (d > farthestDistance) {
                    farthest = i
                    farthestDistance = d
                }
            }
            if (farthest >= 0) {
                keep[farthest] = true
                stack.add(first to farthest)
                stack.add(farthest to last)
            }
        }
        return points.filterIndexed { i, _ -> keep[i] }
    }

    /** Planar distance in metres on a local equirectangular projection, good at the scale of one ride. */
    private fun distanceToSegment(p: LatLon, a: LatLon, b: LatLon, lat0: Double): Double {
        fun x(q: LatLon) = Math.toRadians(q.longitude) * cos(lat0) * GeoMath.EARTH_RADIUS_METERS
        fun y(q: LatLon) = Math.toRadians(q.latitude) * GeoMath.EARTH_RADIUS_METERS
        val dx = x(b) - x(a)
        val dy = y(b) - y(a)
        val lengthSquared = dx * dx + dy * dy
        val t = if (lengthSquared == 0.0) 0.0 else (((x(p) - x(a)) * dx + (y(p) - y(a)) * dy) / lengthSquared).coerceIn(0.0, 1.0)
        return hypot(x(p) - (x(a) + t * dx), y(p) - (y(a) + t * dy))
    }
}
