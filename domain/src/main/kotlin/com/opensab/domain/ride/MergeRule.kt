package com.opensab.domain.ride

import com.opensab.domain.geo.GeoMath
import com.opensab.domain.geo.LatLon

/** The last closed segment on the phone, which a new one may continue. */
data class PreviousSegment(
    val rideId: String,
    val vehicleAddress: String?,
    val endMillis: Long,
    val endPosition: LatLon?,
)

/**
 * A new segment continues the previous ride when it starts within the merge window after it ended,
 * on the same motorcycle, and its first fix is within [MAX_DISTANCE_METERS] of where it ended. With
 * no fix yet, time alone decides. A fuel stop or a dropped link does not split a ride in two.
 */
object MergeRule {

    const val MAX_DISTANCE_METERS = 1_000.0

    fun joins(
        previous: PreviousSegment?,
        vehicleAddress: String?,
        startMillis: Long,
        mergeWindowMillis: Long,
        firstFix: LatLon?,
    ): Boolean {
        if (previous == null || mergeWindowMillis <= 0) return false
        if (previous.vehicleAddress != vehicleAddress) return false
        if (startMillis - previous.endMillis > mergeWindowMillis) return false
        val end = previous.endPosition
        if (firstFix != null && end != null && GeoMath.haversineMeters(end, firstFix) > MAX_DISTANCE_METERS) return false
        return true
    }
}
