package com.opensab.domain.ride.metrics

import com.opensab.domain.geo.GeoMath
import com.opensab.domain.ride.Fix
import com.opensab.domain.ride.MotionDetector
import kotlin.math.abs
import kotlin.math.atan

/**
 * The lean the physics asks for to take that turn at that speed, `atan(v·ω/g)`, from the receiver's
 * speed and the rate of change of its bearing. An estimate, not a measurement: the phone's inertial
 * sensors are not used because nobody knows how it is mounted. Positive leans right.
 *
 * A turn that would need more than [MAX_DEGREES] is a bearing glitch, not a lean: it gives no
 * estimate, rather than one pinned to the ceiling. A maximum is the moving median of
 * [MAX_WINDOW]: held for most of a few seconds, so two glitches in a row do not make it.
 */
object Lean {

    const val MIN_SPEED_MPS = 5.0
    const val MAX_DEGREES = 55.0
    const val MAX_WINDOW = 5
    private const val GRAVITY = 9.80665

    fun estimate(speedMps: Double, fromBearing: Double, toBearing: Double, intervalMillis: Long): Double? {
        if (speedMps < MIN_SPEED_MPS || intervalMillis <= 0) return null
        val omega = Math.toRadians(GeoMath.angularDelta(fromBearing, toBearing)) / (intervalMillis / 1_000.0)
        return Math.toDegrees(atan(speedMps * omega / GRAVITY)).takeIf { abs(it) <= MAX_DEGREES }
    }

    /** One place per consecutive pair of fixes, null where there is no estimate. */
    fun aligned(fixes: List<Fix>): List<Double?> = fixes.zipWithNext { a, b ->
        val from = a.bearingDegrees ?: return@zipWithNext null
        val to = b.bearingDegrees ?: return@zipWithNext null
        val implied = MotionDetector.impliedSpeed(a, b)
        val speed = ((a.speedMps ?: implied) + (b.speedMps ?: implied)) / 2
        estimate(speed, from, to, b.timeMillis - a.timeMillis)
    }

    /** The estimates alone, in order. */
    fun series(fixes: List<Fix>): List<Double> = aligned(fixes).filterNotNull()

    fun maxRight(series: List<Double>): Double? = movingMedians(series).filter { it > 0 }.maxOrNull()

    fun maxLeft(series: List<Double>): Double? = movingMedians(series).filter { it < 0 }.minOrNull()?.let { -it }

    private fun movingMedians(series: List<Double>): List<Double> =
        if (series.size < MAX_WINDOW) series else series.windowed(MAX_WINDOW) { it.sorted()[MAX_WINDOW / 2] }
}
