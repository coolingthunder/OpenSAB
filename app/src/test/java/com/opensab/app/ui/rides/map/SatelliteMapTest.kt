package com.opensab.app.ui.rides.map

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SatelliteMapTest {

    @Test
    fun ridesWhollyInsideSpainUsePnoaOrthoimagery() {
        val spanishRides = listOf(
            "Vigo" to SceneBounds(42.20, -8.77, 42.24, -8.71),
            "Lugo (Muralla y Miño)" to SceneBounds(42.84, -7.61, 43.01, -7.55),
            "Madrid" to SceneBounds(40.35, -3.75, 40.50, -3.60),
            "Mallorca" to SceneBounds(39.50, 2.60, 39.75, 2.95),
            "Tenerife" to SceneBounds(28.10, -16.70, 28.50, -16.20),
            "Ceuta" to SceneBounds(35.88, -5.35, 35.90, -5.30),
            "Melilla" to SceneBounds(35.28, -2.96, 35.30, -2.93),
        )
        for ((name, bounds) in spanishRides) {
            assertTrue("$name should be inside Spain", SpainCoverage.contains(bounds))
            assertEquals("$name should pick PNOA", SatelliteImagery.PNOA, SatelliteMap.imageryFor(bounds))
        }
    }

    @Test
    fun foreignAndCrossBorderRidesFallBackToEox() {
        val outsideOrBorder = listOf(
            "Porto" to SceneBounds(41.12, -8.66, 41.18, -8.58),
            "Valença" to SceneBounds(42.00, -8.66, 42.03, -8.62),
            "Tui to Valença (cross-border)" to SceneBounds(42.01, -8.66, 42.06, -8.63),
            "Vigo to Porto (cross-border)" to SceneBounds(41.15, -8.72, 42.24, -8.60),
            "Andorra" to SceneBounds(42.49, 1.48, 42.54, 1.56),
            "Biarritz" to SceneBounds(43.45, -1.59, 43.50, -1.53),
            "Paris" to SceneBounds(48.83, 2.30, 48.88, 2.40),
            "Tangier" to SceneBounds(35.74, -5.85, 35.79, -5.78),
        )
        for ((name, bounds) in outsideOrBorder) {
            assertFalse("$name should not be inside Spain", SpainCoverage.contains(bounds))
            assertEquals("$name should pick EOX", SatelliteImagery.EOX, SatelliteMap.imageryFor(bounds))
        }
    }

    @Test
    fun bothSatelliteProvidersUseHiDpiTileSizeAndMatchingMaxZoom() {
        assertEquals(128, SatelliteImagery.EOX.tileSize)
        assertEquals(14, SatelliteImagery.EOX.maxZoom)
        assertEquals(128, SatelliteImagery.PNOA.tileSize)
        assertEquals(19, SatelliteImagery.PNOA.maxZoom)
        assertTrue(SatelliteImagery.PNOA.tilesUrl.contains("image/jpeg"))
        assertTrue(SatelliteImagery.PNOA.tilesUrl.contains("GoogleMapsCompatible"))
    }
}
