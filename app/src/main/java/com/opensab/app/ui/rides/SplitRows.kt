package com.opensab.app.ui.rides

import com.opensab.domain.ride.RideSummary

/** One kilometre of the splits table: its average speed, its time, its climb and whether a stop began in it. */
data class SplitRow(
    val index: Int,
    val distanceMeters: Double,
    val speedMps: Double?,
    val durationMillis: Long,
    val climbMeters: Double?,
    val stopped: Boolean,
)

object SplitRows {

    fun of(summary: RideSummary): List<SplitRow> {
        var from = summary.startMillis
        return summary.splits.map { split ->
            val stopped = split.endMillis > 0 && summary.stops.any { it.startMillis >= from && it.startMillis < split.endMillis }
            if (split.endMillis > 0) from = split.endMillis
            SplitRow(
                index = split.index,
                distanceMeters = split.distanceMeters,
                speedMps = split.durationMillis.takeIf { it > 0 }?.let { split.distanceMeters / (it / 1_000.0) },
                durationMillis = split.durationMillis,
                climbMeters = split.elevationDeltaMeters,
                stopped = stopped,
            )
        }
    }
}
