package com.opensab.app.ui.rides.map.maplibre

/**
 * When a released full-screen map goes back to [MapLibreRideMapEngine]'s one-slot pool. A parked
 * map keeps its Activity as context, so it is parked only while that Activity is staying.
 */
internal object MapPool {

    data class Release(val poolable: Boolean, val slotFree: Boolean, val styleReady: Boolean, val activityAlive: Boolean)

    fun shouldPark(release: Release): Boolean =
        release.poolable && release.slotFree && release.styleReady && release.activityAlive

    fun activityAlive(finishing: Boolean, destroyed: Boolean, changingConfigurations: Boolean): Boolean =
        !finishing && !destroyed && !changingConfigurations
}
