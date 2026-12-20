package com.opensab.app.ui.rides.map

import com.opensab.domain.settings.RideMapLayer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MapBackdropsTest {

    private val route = SceneBounds(42.50, -8.80, 42.52, -8.78)
    private val abroad = SceneBounds(41.12, -8.66, 41.18, -8.58)

    @Test
    fun withTheStreetMapOnARideIsDrawnOverStreets() {
        assertEquals(MapBackdrop.Streets, MapBackdrops.choose(route, streetMap = true, layer = RideMapLayer.STREETS))
    }

    @Test
    fun withTheStreetMapOffTheRideIsItsOwnTrace() {
        assertEquals(MapBackdrop.OwnTrace, MapBackdrops.choose(route, streetMap = false, layer = RideMapLayer.STREETS))
    }

    @Test
    fun aSceneWithNoBoundsDrawsItsOwnTrace() {
        assertEquals(MapBackdrop.OwnTrace, MapBackdrops.choose(null, streetMap = true, layer = RideMapLayer.STREETS))
    }

    @Test
    fun withSatelliteChosenTheRideIsDrawnOverTheImagery() {
        assertEquals(MapBackdrop.Satellite(SatelliteImagery.PNOA), MapBackdrops.choose(route, streetMap = true, layer = RideMapLayer.SATELLITE))
        assertEquals(MapBackdrop.Satellite(SatelliteImagery.EOX), MapBackdrops.choose(abroad, streetMap = true, layer = RideMapLayer.SATELLITE))
    }

    /** The street map setting is the one switch for every map that goes to the network. */
    @Test
    fun withTheStreetMapOffSatelliteIsNotFetchedEither() {
        assertEquals(MapBackdrop.OwnTrace, MapBackdrops.choose(route, streetMap = false, layer = RideMapLayer.SATELLITE))
    }

    @Test
    fun eachLayerCreditsItsSourcesAndTheOwnTraceNeedsNone() {
        assertTrue(MapCredits.of(MapBackdrop.Streets).contains("OpenStreetMap"))
        assertTrue(MapCredits.of(MapBackdrop.Satellite(SatelliteImagery.EOX)).contains("EOX"))
        assertTrue(MapCredits.of(MapBackdrop.Satellite(SatelliteImagery.EOX)).contains("Copernicus"))
        assertTrue(MapCredits.of(MapBackdrop.Satellite(SatelliteImagery.EOX)).contains("OpenStreetMap"))
        assertTrue(MapCredits.of(MapBackdrop.Satellite(SatelliteImagery.PNOA)).contains("PNOA"))
        assertTrue(MapCredits.of(MapBackdrop.Satellite(SatelliteImagery.PNOA)).contains("Instituto Geográfico Nacional"))
        assertTrue(MapCredits.of(MapBackdrop.Satellite(SatelliteImagery.PNOA)).contains("OpenStreetMap"))
        assertEquals("", MapCredits.of(MapBackdrop.OwnTrace))
    }
}
