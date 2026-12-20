package com.opensab.app.ui.rides

import com.opensab.app.ui.rides.map.RideMapScene
import com.opensab.app.ui.rides.map.SceneMarker
import com.opensab.app.ui.rides.map.SceneMarkerKind
import com.opensab.app.ui.rides.map.SceneSegment
import com.opensab.domain.geo.LatLon
import com.opensab.domain.ride.RoutePreview
import com.opensab.domain.ride.store.RideDocument
import kotlin.math.cos
import kotlin.math.hypot

/**
 * Pure hit-testing and highlight-scene builder for the "All my rides" interactive map.
 */
object AllRidesMapPicker {

    data class Entry(val ride: RideDocument, val points: List<LatLon>)

    fun decode(rides: List<RideDocument>): List<Entry> = rides.mapNotNull { ride ->
        val pts = ride.summary?.preview?.takeIf(String::isNotEmpty)?.let(RoutePreview::decode)?.takeIf { it.size >= 2 }
        pts?.let { Entry(ride, it) }
    }

    /** Returns the ride whose preview line passes closest to [tap] within [maxMeters], or null. */
    fun pick(tap: LatLon, entries: List<Entry>, maxMeters: Double): RideDocument? {
        var best: RideDocument? = null
        var bestMeters = maxMeters
        for (entry in entries) {
            for ((a, b) in entry.points.zipWithNext()) {
                val d = metersToSegment(tap, a, b)
                if (d < bestMeters) {
                    bestMeters = d
                    best = entry.ride
                }
            }
        }
        return best
    }

    /** Distance from [p] to the segment [a]-[b], on a local flat projection around [p]. */
    private fun metersToSegment(p: LatLon, a: LatLon, b: LatLon): Double {
        val metersPerDegree = Math.toRadians(1.0) * EARTH_RADIUS_METERS
        val cosLat = cos(Math.toRadians(p.latitude))
        val ax = (a.longitude - p.longitude) * cosLat * metersPerDegree
        val ay = (a.latitude - p.latitude) * metersPerDegree
        val bx = (b.longitude - p.longitude) * cosLat * metersPerDegree
        val by = (b.latitude - p.latitude) * metersPerDegree
        val dx = bx - ax
        val dy = by - ay
        val lengthSquared = dx * dx + dy * dy
        val t = if (lengthSquared == 0.0) 0.0 else (-(ax * dx + ay * dy) / lengthSquared).coerceIn(0.0, 1.0)
        return hypot(ax + t * dx, ay + t * dy)
    }

    /** Builds a scene where [selectedId] (if any) is promoted to a bright highlighted route segment. */
    fun sceneWithSelection(base: RideMapScene, entries: List<Entry>, selectedId: String?): RideMapScene {
        val chosen = selectedId?.let { id -> entries.firstOrNull { it.ride.id == id } } ?: return base
        val highlighted = SceneSegment(chosen.points, List(chosen.points.size) { HIGHLIGHT_RAMP })
        val markers = listOf(
            SceneMarker(SceneMarkerKind.START, chosen.points.first()),
            SceneMarker(SceneMarkerKind.END, chosen.points.last()),
        )
        return base.copy(segments = listOf(highlighted), markers = markers)
    }

    private const val HIGHLIGHT_RAMP = 0.72f
    private const val EARTH_RADIUS_METERS = 6_371_008.8
}
