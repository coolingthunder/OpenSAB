package com.opensab.app.ui.rides.map

import com.opensab.domain.geo.GeoMath
import com.opensab.domain.geo.LatLon

/** One sample along a ride's replay timeline. */
data class ReplaySample(
    val position: LatLon,
    val index: Int,
    val bearingDegrees: Double,
    val elapsedMillis: Long,
)

/** Playback speed multiplier over the replay timeline (1× = the ride's own pace). */
enum class ReplaySpeed(val factor: Int, val label: String) {
    X1(1, "1×"),
    X5(5, "5×"),
    X20(20, "20×"),
    X60(60, "60×");

    fun next(): ReplaySpeed = entries[(ordinal + 1) % entries.size]
}

/**
 * Interpolated timeline over recorded GPS fixes, in the ride's own time except that no step between
 * two consecutive fixes lasts more than [MAX_STEP_MILLIS]: a stop or the gap between two segments
 * is a short pause, not minutes of a still dot.
 */
class ReplayTimeline private constructor(
    private val points: List<LatLon>,
    private val elapsed: LongArray,
    private val bearings: DoubleArray,
) {
    val durationMillis: Long get() = elapsed.last()

    fun sample(elapsedMillis: Long): ReplaySample {
        val clamped = elapsedMillis.coerceIn(0L, durationMillis)
        var lo = 0
        var hi = elapsed.lastIndex
        while (lo + 1 < hi) {
            val mid = (lo + hi) ushr 1
            if (elapsed[mid] <= clamped) lo = mid else hi = mid
        }
        val t0 = elapsed[lo]
        val t1 = elapsed[hi]
        val fraction = if (t1 > t0) ((clamped - t0).toDouble() / (t1 - t0).toDouble()).coerceIn(0.0, 1.0) else 1.0
        val p0 = points[lo]
        val p1 = points[hi]
        val pos = LatLon(
            latitude = p0.latitude + (p1.latitude - p0.latitude) * fraction,
            longitude = p0.longitude + (p1.longitude - p0.longitude) * fraction,
        )
        val nearestIndex = if (fraction >= 0.5) hi else lo
        return ReplaySample(pos, nearestIndex, bearings[nearestIndex], clamped)
    }

    companion object {
        /** The longest a step between two consecutive fixes lasts in the replay. */
        const val MAX_STEP_MILLIS = 3_000L
        private const val FALLBACK_SPEED_MPS = 15.0
        private const val BEARING_LOOKAHEAD_METERS = 15.0

        fun build(points: List<LatLon>, timesMillis: List<Long>): ReplayTimeline? {
            if (points.size < 2) return null
            val hasTimes = timesMillis.size == points.size
            val elapsed = LongArray(points.size)
            for (i in 1 until points.size) {
                val step = if (hasTimes) {
                    timesMillis[i] - timesMillis[i - 1]
                } else {
                    (GeoMath.haversineMeters(points[i - 1], points[i]) / FALLBACK_SPEED_MPS * 1000.0).toLong()
                }
                elapsed[i] = elapsed[i - 1] + step.coerceIn(0L, MAX_STEP_MILLIS)
            }
            if (elapsed.last() <= 0L) return null

            val bearings = DoubleArray(points.size)
            var lastBearing = 0.0
            for (i in points.indices) {
                var ahead = i + 1
                while (ahead < points.size && GeoMath.haversineMeters(points[i], points[ahead]) < BEARING_LOOKAHEAD_METERS) {
                    ahead++
                }
                if (ahead < points.size) {
                    lastBearing = GeoMath.bearingDegrees(points[i], points[ahead])
                }
                bearings[i] = lastBearing
            }
            return ReplayTimeline(points, elapsed, bearings)
        }

        /** Shortest-arc angular interpolation in [0, 360). */
        fun lerpBearing(current: Double, target: Double, alpha: Double): Double {
            val delta = ((target - current + 540.0) % 360.0) - 180.0
            return ((current + delta * alpha) % 360.0 + 360.0) % 360.0
        }
    }
}

/**
 * The replay's playhead. A frame advances it by its own duration times the speed unless the replay
 * is paused or the rider holds the scrubber; only playing through the end finishes the replay, so a
 * scrub to the end leaves it there under the finger.
 */
class ReplayClock(private val durationMillis: Long) {

    var elapsedMillis: Double = 0.0
        private set

    val fraction: Float get() = if (durationMillis <= 0L) 1f else (elapsedMillis / durationMillis).toFloat()

    fun seek(fraction: Float) {
        elapsedMillis = fraction.coerceIn(0f, 1f).toDouble() * durationMillis
    }

    /** Returns true when this frame played the replay to its end. */
    fun advance(dtMillis: Double, factor: Int, held: Boolean): Boolean {
        if (held || elapsedMillis >= durationMillis) return false
        elapsedMillis = (elapsedMillis + dtMillis.coerceIn(0.0, MAX_FRAME_MILLIS) * factor).coerceAtMost(durationMillis.toDouble())
        return elapsedMillis >= durationMillis
    }

    private companion object {
        const val MAX_FRAME_MILLIS = 100.0
    }
}

/** How close the replay's chase camera flies: over imagery, never far past its sharpest tiles. */
object ReplayCamera {
    private const val STREETS_ZOOM = 15.8
    private const val IMAGERY_OVERZOOM = 0.5

    fun zoom(imagery: SatelliteImagery?): Double =
        if (imagery != null) minOf(STREETS_ZOOM, imagery.maxZoom + IMAGERY_OVERZOOM) else STREETS_ZOOM
}
