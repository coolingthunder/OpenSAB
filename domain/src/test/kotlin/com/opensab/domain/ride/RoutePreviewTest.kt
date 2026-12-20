package com.opensab.domain.ride

import com.opensab.domain.geo.GeoMath
import com.opensab.domain.geo.LatLon
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RoutePreviewTest {

    @Test
    fun encodesThePublishedPolylineExample() {
        val points = listOf(LatLon(38.5, -120.2), LatLon(40.7, -120.95), LatLon(43.252, -126.453))

        assertEquals("_p~iF~ps|U_ulLnnqC_mqNvxq`@", RoutePreview.encode(points))
    }

    @Test
    fun decodesWhatItEncodes() {
        val points = listOf(LatLon(42.5, -8.8), LatLon(42.50001, -8.79), LatLon(42.509, -8.79))

        assertEquals(points, RoutePreview.decode(RoutePreview.encode(points)))
    }

    @Test
    fun aStraightLineSimplifiesToItsEnds() {
        val origin = LatLon(42.5, -8.8)
        val line = (0..99).map { east(origin, it * 10.0) }

        assertEquals(listOf(line.first(), line.last()), RoutePreview.simplify(line))
    }

    @Test
    fun aWindingRouteKeepsAtMostSixtyFourPointsAndBothEnds() {
        val origin = LatLon(42.5, -8.8)
        val winding = (0..499).map { GeoMath.offsetMeters(origin, northMeters = if (it % 2 == 0) 0.0 else 30.0 + it, eastMeters = it * 20.0) }

        val simplified = RoutePreview.simplify(winding)

        assertTrue(simplified.size <= 64)
        assertEquals(winding.first(), simplified.first())
        assertEquals(winding.last(), simplified.last())
    }
}
