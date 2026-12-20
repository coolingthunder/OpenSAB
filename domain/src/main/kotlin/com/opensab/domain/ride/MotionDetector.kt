package com.opensab.domain.ride

import com.opensab.domain.geo.GeoMath

enum class MotionState { MOVING, STOPPED }

/**
 * Moving or stopped, with hysteresis so a traffic light does not flip the sampling: moving from
 * [START_MOVING_MPS], stopped after [STOP_AFTER_MILLIS] below [STOPPED_BELOW_MPS]. The speed is the
 * Doppler one when the fix has it, implied from the previous fix when it does not.
 *
 * Owned by whoever feeds it, one per segment.
 */
class MotionDetector {

    var state: MotionState = MotionState.STOPPED
        private set

    /** When the current stop began; null while moving or before the first fix. */
    var stoppedSinceMillis: Long? = null
        private set

    private var previous: Fix? = null
    private var slowSinceMillis: Long? = null

    fun update(fix: Fix): MotionState {
        val speed = fix.speedMps ?: previous?.let { impliedSpeed(it, fix) } ?: 0.0
        when (state) {
            MotionState.STOPPED -> if (speed >= START_MOVING_MPS) {
                state = MotionState.MOVING
                stoppedSinceMillis = null
                slowSinceMillis = null
            } else if (stoppedSinceMillis == null) {
                stoppedSinceMillis = fix.timeMillis
            }
            MotionState.MOVING -> if (speed < STOPPED_BELOW_MPS) {
                val slowSince = slowSinceMillis ?: fix.timeMillis.also { slowSinceMillis = it }
                if (fix.timeMillis - slowSince >= STOP_AFTER_MILLIS) {
                    state = MotionState.STOPPED
                    stoppedSinceMillis = slowSince
                    slowSinceMillis = null
                }
            } else {
                slowSinceMillis = null
            }
        }
        previous = fix
        return state
    }

    fun stoppedForMillis(nowMillis: Long): Long = stoppedSinceMillis?.let { nowMillis - it } ?: 0L

    companion object {
        const val START_MOVING_MPS = 2.5
        const val STOPPED_BELOW_MPS = 1.0
        const val STOP_AFTER_MILLIS = 10_000L

        fun impliedSpeed(from: Fix, to: Fix): Double {
            val seconds = (to.timeMillis - from.timeMillis) / 1_000.0
            return if (seconds <= 0.0) 0.0 else GeoMath.haversineMeters(from.position, to.position) / seconds
        }
    }
}
