package com.opensab.app.ui.rides

import com.opensab.app.ui.rides.map.RideColoring
import com.opensab.app.ui.rides.map.SceneAnnotationKind
import com.opensab.app.ui.rides.map.maplibre.MapStyleFactory
import com.opensab.domain.geo.LatLon
import com.opensab.domain.ride.metrics.Stop
import com.opensab.domain.ride.metrics.StopKind
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.double
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Test

class RideMapAnnotationsTest {

    private val highlights = listOf(
        RideHighlight(HighlightKind.MAX_SPEED, 1_000.0, LatLon(42.5, -8.8), 28.0),
        RideHighlight(HighlightKind.MAX_ALTITUDE, 2_000.0, LatLon(42.6, -8.7), 612.0),
        RideHighlight(HighlightKind.MAX_LEAN_LEFT, 3_000.0, LatLon(42.7, -8.6), 38.0),
        RideHighlight(HighlightKind.MAX_LEAN_RIGHT, 4_000.0, LatLon(42.8, -8.5), 42.0),
    )
    private val stops = listOf(
        Stop(StopKind.STOPPED, 42.55, -8.75, startMillis = 0L, durationMillis = 240_000L),
    )

    @Test
    fun speedColoringShowsOnlyMaxSpeedPeakAndStops() {
        val annotations = RideMapAnnotations.build(highlights, RideColoring.SPEED, stops, { it.kind.name }, { "4 min" })

        assertEquals(listOf(SceneAnnotationKind.PEAK, SceneAnnotationKind.STOP), annotations.map { it.kind })
        assertEquals("MAX_SPEED", annotations.first().label)
        assertEquals("4 min", annotations.last().label)
    }

    @Test
    fun altitudeColoringShowsOnlyMaxAltitudePeak() {
        val annotations = RideMapAnnotations.build(highlights, RideColoring.ALTITUDE, emptyList(), { "${it.value.toInt()} m" }, { "" })

        assertEquals(1, annotations.size)
        assertEquals("612 m", annotations.single().label)
        assertEquals(LatLon(42.6, -8.7), annotations.single().position)
    }

    @Test
    fun leanColoringShowsBothLeftAndRightPeaks() {
        val annotations = RideMapAnnotations.build(highlights, RideColoring.LEAN, emptyList(), { "${it.value.toInt()}°" }, { "" })

        assertEquals(listOf("38°", "42°"), annotations.map { it.label })
    }

    @Test
    fun stopsUnderOneMinuteGetNoBadge() {
        val shortStop = Stop(StopKind.STOPPED, 42.55, -8.75, startMillis = 0L, durationMillis = 45_000L)
        val annotations = RideMapAnnotations.build(emptyList(), RideColoring.SPEED, listOf(shortStop), { "" }, { "0 min" })

        assertEquals(emptyList<SceneAnnotationKind>(), annotations.map { it.kind })
    }

    @Test
    fun annotationsGeoJsonCarriesIconIdAndCoordinates() {
        val annotations = RideMapAnnotations.build(highlights, RideColoring.SPEED, emptyList(), { "101 km/h" }, { "" })
        val root = Json.parseToJsonElement(MapStyleFactory.annotationsGeoJson(annotations)).jsonObject
        val feature = root["features"]!!.jsonArray.single().jsonObject
        val props = feature["properties"]!!.jsonObject
        val coords = feature["geometry"]!!.jsonObject["coordinates"]!!.jsonArray

        assertEquals("peak-max_speed", props["id"]!!.jsonPrimitive.content)
        assertEquals("ann-peak-max_speed", props["icon"]!!.jsonPrimitive.content)
        assertEquals(42.5, props["lat"]!!.jsonPrimitive.double, 1e-9)
        assertEquals(-8.8, props["lon"]!!.jsonPrimitive.double, 1e-9)
        assertEquals(-8.8, coords[0].jsonPrimitive.double, 1e-9)
        assertEquals(42.5, coords[1].jsonPrimitive.double, 1e-9)
    }
}
