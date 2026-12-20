package com.opensab.app.ui.rides.map

import com.opensab.domain.settings.RideMapLayer

/** What sits under the route: nothing, the provider's street map, or the satellite imagery. */
sealed interface MapBackdrop {
    data object OwnTrace : MapBackdrop
    data object Streets : MapBackdrop
    data class Satellite(val imagery: SatelliteImagery = SatelliteImagery.EOX) : MapBackdrop
}

object MapBackdrops {

    /**
     * The layer the rider chose, when the scene has somewhere to show and the street map setting,
     * the one switch for every map that goes to the network, is on; else the own trace.
     */
    fun choose(bounds: SceneBounds?, streetMap: Boolean, layer: RideMapLayer): MapBackdrop = when {
        bounds == null || !streetMap -> MapBackdrop.OwnTrace
        layer == RideMapLayer.SATELLITE -> MapBackdrop.Satellite(SatelliteMap.imageryFor(bounds))
        else -> MapBackdrop.Streets
    }
}
