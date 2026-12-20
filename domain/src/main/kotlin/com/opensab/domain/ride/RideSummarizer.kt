package com.opensab.domain.ride

import com.opensab.domain.ride.metrics.CurveStats
import com.opensab.domain.ride.metrics.Curves
import com.opensab.domain.ride.metrics.Distance
import com.opensab.domain.ride.metrics.Durations
import com.opensab.domain.ride.metrics.Elevation
import com.opensab.domain.ride.metrics.Lean
import com.opensab.domain.ride.metrics.Speeds
import com.opensab.domain.ride.metrics.Splits
import com.opensab.domain.ride.metrics.Stops

/** Builds a [RideSummary] from the fixes of each segment, in order. Pure. */
object RideSummarizer {

    /** Bump when any metric changes: older summaries are then rebuilt from their tracks. */
    const val VERSION = 5

    fun summarize(segments: List<List<Fix>>, events: List<RideEvent> = emptyList()): RideSummary? {
        val ridden = segments.filter { it.isNotEmpty() }
        if (ridden.isEmpty()) return null
        val all = ridden.flatten()

        val distance = Distance.rideMeters(ridden)
        val durations = ridden.map(Durations::of)
        val total = durations.sumOf { it.totalMillis }
        val moving = durations.sumOf { it.movingMillis }
        val curves = ridden.map(Curves::of)
        val lean = ridden.flatMap(Lean::series)
        val curved = ridden.zip(curves).sumOf { (fixes, stats) -> stats.curvinessDegreesPerKm * Distance.meters(fixes) / 1_000.0 }

        return RideSummary(
            summaryVersion = VERSION,
            startMillis = all.first().timeMillis,
            endMillis = all.last().timeMillis,
            distanceMeters = distance,
            durationMillis = total,
            movingMillis = moving,
            averageMovingSpeedMps = Speeds.average(distance, moving),
            averageSpeedMps = Speeds.average(distance, total),
            maxSpeedMps = Speeds.robustMax(ridden.flatMap(Speeds::perFix)),
            elevation = Elevation.of(all),
            stops = (ridden.flatMap(Stops::detect) + Stops.betweenSegments(ridden)).sortedBy { it.startMillis },
            curves = CurveStats(
                left = curves.sumOf { it.left },
                right = curves.sumOf { it.right },
                curvinessDegreesPerKm = if (distance > 0) curved / (distance / 1_000.0) else 0.0,
            ),
            maxLeanRightDegrees = Lean.maxRight(lean),
            maxLeanLeftDegrees = Lean.maxLeft(lean),
            splits = Splits.of(ridden),
            preview = RoutePreview.encode(RoutePreview.simplify(all.map { it.position })),
            weather = RideWeather.of(events),
        )
    }
}
