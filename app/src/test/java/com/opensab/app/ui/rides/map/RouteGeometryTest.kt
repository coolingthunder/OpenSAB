package com.opensab.app.ui.rides.map

import com.opensab.domain.geo.LatLon
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class RouteGeometryTest {

    /** The four fixes of golden vector G1. */
    private val route = listOf(
        LatLon(42.5000, -8.8000),
        LatLon(42.5090, -8.8000),
        LatLon(42.5090, -8.7878),
        LatLon(42.5180, -8.7878),
    )

    @Test
    fun fittingTheRouteCentresItInsideItsMargin() {
        val projection = RouteGeometry.fit(route, width = 1_000f, height = 600f, margin = 40f)
        val points = route.map(projection::project)

        val minX = points.minOf { it.x }
        val maxX = points.maxOf { it.x }
        val minY = points.minOf { it.y }
        val maxY = points.maxOf { it.y }
        assertEquals(500f, (minX + maxX) / 2, 0.5f)
        assertEquals(300f, (minY + maxY) / 2, 0.5f)
        assertTrue(minX >= 40f - 0.5f && maxX <= 960f + 0.5f)
        assertTrue(minY >= 40f - 0.5f && maxY <= 560f + 0.5f)
        assertTrue("one side fills the frame", abs((maxY - minY) - 520f) < 0.5f || abs((maxX - minX) - 920f) < 0.5f)
    }

    @Test
    fun northIsUp() {
        val projection = RouteGeometry.fit(route, 1_000f, 600f, 40f)

        assertTrue(projection.project(route[3]).y < projection.project(route[0]).y)
        assertTrue(projection.project(route[2]).x > projection.project(route[1]).x)
    }

    @Test
    fun theRampEndsAtTheExtremes() {
        assertEquals(1f, RouteGeometry.rampFraction(30.0, min = 0.0, max = 30.0), 0f)
        assertEquals(0f, RouteGeometry.rampFraction(0.0, 0.0, 30.0), 0f)
        assertEquals(0.5f, RouteGeometry.rampFraction(15.0, 0.0, 30.0), 1e-6f)
        assertEquals(0f, RouteGeometry.rampFraction(5.0, 5.0, 5.0), 0f)
    }

    @Test
    fun aTapOnAFixPixelReturnsThatFix() {
        val projection = RouteGeometry.fit(route, 1_000f, 600f, 40f)
        val points = route.map(projection::project)

        assertEquals(2, RouteGeometry.nearestIndex(points, points[2], maxDistance = 24f))
        assertNull(RouteGeometry.nearestIndex(points, ScreenPoint(-500f, -500f), maxDistance = 24f))
    }

    @Test
    fun aSinglePointStillFits() {
        val projection = RouteGeometry.fit(route.take(1), 1_000f, 600f, 40f)

        assertEquals(ScreenPoint(500f, 300f), projection.project(route[0]))
    }

    @Test
    fun unprojectingAProjectedPointGivesItBack() {
        val route = listOf(LatLon(42.40, -8.90), LatLon(42.55, -8.70))
        val projection = RouteGeometry.fit(route, width = 1080f, height = 1600f, margin = 48f)
        val point = LatLon(42.47, -8.81)

        val back = projection.unproject(projection.project(point))

        // Screen points are floats: about 10 cm of slack.
        assertEquals(point.latitude, back.latitude, 1e-6)
        assertEquals(point.longitude, back.longitude, 1e-6)
    }

    @Test
    fun aViewAtRestLeavesTheTouchWhereItIs() {
        val view = CanvasView(panX = 0f, panY = 0f, top = 0f, zoom = 1f, pivotX = 540f, pivotY = 800f)

        assertEquals(ScreenPoint(300f, 400f), view.toDrawing(300f, 400f))
    }

    @Test
    fun aZoomedAndPannedViewMapsTheTouchBackOntoTheDrawing() {
        // Drawn: pivot + (p - pivot) * zoom + (pan.x, pan.y + top).
        val view = CanvasView(panX = 30f, panY = -20f, top = 100f, zoom = 2f, pivotX = 540f, pivotY = 800f)
        val drawing = ScreenPoint(600f, 900f)
        val screenX = 540f + (drawing.x - 540f) * 2f + 30f
        val screenY = 800f + (drawing.y - 800f) * 2f + (-20f + 100f)

        val back = view.toDrawing(screenX, screenY)

        assertEquals(drawing.x, back.x, 1e-3f)
        assertEquals(drawing.y, back.y, 1e-3f)
    }

    @Test
    fun aDrawingPointLandsOnScreenWhereATouchThereWouldFindItAgain() {
        val view = CanvasView(panX = 30f, panY = -20f, top = 100f, zoom = 2f, pivotX = 540f, pivotY = 800f)
        val drawing = ScreenPoint(600f, 900f)

        val back = view.toDrawing(view.toScreen(drawing).x, view.toScreen(drawing).y)

        assertEquals(drawing.x, back.x, 1e-3f)
        assertEquals(drawing.y, back.y, 1e-3f)
    }
}
