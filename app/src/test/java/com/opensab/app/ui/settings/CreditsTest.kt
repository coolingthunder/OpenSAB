package com.opensab.app.ui.settings

import com.opensab.app.ui.rides.map.MapBackdrop
import com.opensab.app.ui.rides.map.MapCredits
import com.opensab.app.ui.rides.map.SatelliteImagery
import org.junit.Assert.assertTrue
import org.junit.Test

class CreditsTest {

    /** What a map shows folded behind its (i) is always listed whole in Settings too. */
    @Test
    fun everyCreditAMapCarriesIsInTheSettingsList() {
        val listed = Credits.groups.flatMap { it.credits }.joinToString("\n") { "${it.name} ${it.notice}" }
        val expected = listOf(
            MapBackdrop.Streets to listOf("OpenFreeMap", "OpenMapTiles", "OpenStreetMap"),
            MapBackdrop.Satellite(SatelliteImagery.EOX) to listOf("OpenFreeMap", "OpenMapTiles", "OpenStreetMap", "EOX", "Copernicus"),
            MapBackdrop.Satellite(SatelliteImagery.PNOA) to listOf("OpenFreeMap", "OpenMapTiles", "OpenStreetMap", "PNOA", "Instituto Geográfico Nacional"),
        )
        for ((backdrop, holders) in expected) {
            for (holder in holders) {
                assertTrue("$holder missing for $backdrop", MapCredits.of(backdrop).contains(holder) && listed.contains(holder))
            }
        }
    }

    @Test
    fun theWeatherMapAndAiEnginesAreCredited() {
        val names = Credits.groups.flatMap { it.credits }.map { it.name }
        assertTrue(names.any { it.contains("Open-Meteo") })
        assertTrue(names.any { it.contains("MapLibre") })
        assertTrue(names.any { it.contains("LiteRT-LM") })
        assertTrue(names.any { it.contains("Qwen 2.5") })
    }
}
