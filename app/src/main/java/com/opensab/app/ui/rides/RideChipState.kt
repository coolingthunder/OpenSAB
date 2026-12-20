package com.opensab.app.ui.rides

import com.opensab.domain.ride.LiveRide
import com.opensab.domain.ride.store.RideDocument
import com.opensab.domain.settings.RideDistanceUnit
import java.util.Locale

/** What the chip on the live screen shows during a session. */
sealed interface RideChipState {
    data class Live(val ride: LiveRide) : RideChipState
    /** The session is up and the recorder has not opened its segment yet. */
    data object Starting : RideChipState
    data object NeedsPrecise : RideChipState
    data object Off : RideChipState

    companion object {
        fun of(live: LiveRide?, enabled: Boolean, preciseGranted: Boolean): RideChipState = when {
            !enabled -> Off
            !preciseGranted -> NeedsPrecise
            live != null -> Live(live)
            else -> Starting
        }
    }
}

/** The saved-ride notice: "84.2 km · 1 h 32 min". */
object RideSavedText {
    fun of(ride: RideDocument, unit: RideDistanceUnit, locale: Locale): String? {
        val summary = ride.summary ?: return null
        return RideFormat.distance(summary.distanceMeters, unit, locale) + " · " + RideFormat.duration(summary.durationMillis)
    }
}
