package com.opensab.app.ui.rides

import com.opensab.app.ui.rides.map.RideColoring
import com.opensab.app.ui.rides.map.SceneAnnotation
import com.opensab.app.ui.rides.map.SceneAnnotationKind
import com.opensab.domain.geo.LatLon
import com.opensab.domain.ride.metrics.Stop

/**
 * Picks which point-anchored map annotations belong on the detail map for the active metric:
 * the standout peak(s) matching [coloring], plus stop duration badges. Pure JVM, no Android imports.
 */
object RideMapAnnotations {

    fun build(
        highlights: List<RideHighlight>,
        coloring: RideColoring,
        stops: List<Stop>,
        formatPeak: (RideHighlight) -> String,
        formatStop: (Long) -> String,
    ): List<SceneAnnotation> = buildList {
        highlights
            .filter { matchesColoring(it.kind, coloring) }
            .forEach { highlight ->
                add(
                    SceneAnnotation(
                        id = "peak-${highlight.kind.name.lowercase()}",
                        kind = SceneAnnotationKind.PEAK,
                        position = highlight.position,
                        label = formatPeak(highlight),
                    ),
                )
            }
        stops.forEachIndexed { index, stop ->
            if (stop.durationMillis < MIN_STOP_BADGE_MILLIS) return@forEachIndexed
            val label = formatStop(stop.durationMillis)
            if (label.isNotBlank()) {
                add(
                    SceneAnnotation(
                        id = "stop-$index",
                        kind = SceneAnnotationKind.STOP,
                        position = LatLon(stop.latitude, stop.longitude),
                        label = label,
                    ),
                )
            }
        }
    }

    private const val MIN_STOP_BADGE_MILLIS = 60_000L

    private fun matchesColoring(kind: HighlightKind, coloring: RideColoring): Boolean = when (coloring) {
        RideColoring.SPEED -> kind == HighlightKind.MAX_SPEED
        RideColoring.ALTITUDE -> kind == HighlightKind.MAX_ALTITUDE
        RideColoring.LEAN -> kind == HighlightKind.MAX_LEAN_LEFT || kind == HighlightKind.MAX_LEAN_RIGHT
    }
}
