package com.opensab.domain.ride.export

import com.opensab.domain.geo.GeoMath
import com.opensab.domain.geo.LatLon
import com.opensab.domain.ride.Fix
import com.opensab.domain.settings.PrivateZone

/**
 * A track that has been through [PrivacyTrimmer]. Its constructor is internal so a writer cannot be
 * handed raw fixes: every export passes the trim, even at 0 m with no zones.
 */
class ExportableTrack internal constructor(val segments: List<List<Fix>>) {
    val fixes: List<Fix> get() = segments.flatten()
}

object PrivacyTrimmer {

    /**
     * Drops the fixes closer than [trimMeters] in a straight line to the first or the last fix of
     * their segment, and those inside any [zones]. Every run of dropped fixes splits the segment, so
     * no line is drawn across a hidden circle; a piece left empty is dropped.
     */
    fun trim(segments: List<List<Fix>>, trimMeters: Int, zones: List<PrivateZone>): ExportableTrack {
        val trim = trimMeters.coerceAtLeast(0).toDouble()
        val out = mutableListOf<List<Fix>>()
        for (segment in segments) {
            if (segment.isEmpty()) continue
            val first = segment.first().position
            val last = segment.last().position
            var piece = mutableListOf<Fix>()
            for (fix in segment) {
                val nearEnd = trim > 0 &&
                    (GeoMath.haversineMeters(first, fix.position) < trim || GeoMath.haversineMeters(last, fix.position) < trim)
                val inZone = zones.any { zone ->
                    GeoMath.haversineMeters(LatLon(zone.latitude, zone.longitude), fix.position) <= zone.radiusMeters
                }
                if (inZone || nearEnd) {
                    if (piece.isNotEmpty()) out += piece
                    piece = mutableListOf()
                } else {
                    piece += fix
                }
            }
            if (piece.isNotEmpty()) out += piece
        }
        return ExportableTrack(out)
    }
}
